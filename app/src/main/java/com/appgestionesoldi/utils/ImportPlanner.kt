package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

/**
 * Cosa fare sul database per un'importazione: [toInsert] nuovi movimenti, [toUpdate] movimenti esistenti da aggiornare
 * (provvisori confermati, notifiche confermate dalla banca), [toDelete] provvisori da togliere.
 */
data class ImportPlan(
    val toInsert: List<Transaction>,
    val toUpdate: List<Transaction>,
    val toDelete: List<Transaction>,
    val provisionalNew: Int,
    val provisionalConfirmed: Int,
    val provisionalRemoved: Int,
    val walletConfirmed: Int,
    val alreadyPresent: Int,
) {
    fun message(): String {
        val extras = buildList {
            if (provisionalNew > 0) add(if (provisionalNew == 1) "1 provvisorio" else "$provisionalNew provvisori")
            if (provisionalConfirmed > 0) add(if (provisionalConfirmed == 1) "1 provvisorio confermato" else "$provisionalConfirmed provvisori confermati")
            if (provisionalRemoved > 0) add(if (provisionalRemoved == 1) "1 provvisorio tolto" else "$provisionalRemoved provvisori tolti")
        }
        val notes = buildList {
            if (walletConfirmed > 0) add("$walletConfirmed già registrati dalle notifiche")
            else if (alreadyPresent > 0) add("$alreadyPresent già presenti")
        }
        val head = when {
            toInsert.isNotEmpty() -> listOf(if (toInsert.size == 1) "Importato 1 movimento" else "Importati ${toInsert.size} movimenti")
            extras.isEmpty() && walletConfirmed == 0 -> return "Tutti i movimenti erano già stati importati"
            else -> emptyList()
        }
        return (if (head.isNotEmpty()) head + notes + extras else extras + notes).joinToString(" · ")
    }
}

/** Decide, senza toccare il database, cosa fare con le righe di un file rispetto ai movimenti già salvati. */
object ImportPlanner {
    private const val WALLET_DAYS = 4L

    fun plan(existing: List<Transaction>, rows: List<ImportedRow>, categorize: (ImportedRow) -> String): ImportPlan {
        // per le spese divise l'estratto conto riporta il totale, non la tua quota
        val booked = existing.filter { it.source != Transaction.SOURCE_PROVISIONAL }
        val provisional = existing.filter { it.source == Transaction.SOURCE_PROVISIONAL }.toMutableList()
        val bookedCounts = booked
            .groupingBy { key(it.parsedDate, MovementSearch.totalAmount(it), it.description) }.eachCount().toMutableMap()
        val provisionalCounts = provisional
            .groupingBy { key(it.parsedDate, MovementSearch.totalAmount(it), it.description) }.eachCount().toMutableMap()

        // 1. righe già presenti: una contabilizzata si confronta solo con i movimenti veri, una in attesa solo con i provvisori
        var alreadyPresent = 0
        val newBooked = mutableListOf<ImportedRow>()
        val newPending = mutableListOf<ImportedRow>()
        for (r in rows) {
            val k = key(parseDate(r.date), r.amount, r.description)
            val counts = if (r.pending) provisionalCounts else bookedCounts
            val n = counts[k] ?: 0
            if (n > 0) {
                counts[k] = n - 1
                alreadyPresent++
                if (r.pending) {
                    // quel provvisorio è ancora in attesa nel file: non si tocca
                    provisional.indexOfFirst { key(it.parsedDate, MovementSearch.totalAmount(it), it.description) == k }
                        .takeIf { it >= 0 }?.let { provisional.removeAt(it) }
                }
            } else if (r.pending) newPending += r else newBooked += r
        }

        // 2. provvisori contro righe contabilizzate nuove
        val rec = ProvisionalReconciler.reconcile(provisional, newBooked, coverage = rows)
        val walletUnmatched = existing.filter { it.source == Transaction.SOURCE_WALLET && it.parsedDate != null }.toMutableList()
        val toUpdate = mutableListOf<Transaction>()
        val toDelete = rec.removed.toMutableList()
        val toInsert = mutableListOf<Transaction>()
        var walletConfirmed = 0

        for ((p, r) in rec.confirmed) {
            val wallet = findWallet(walletUnmatched, r)
            if (wallet != null) {
                // lo stesso pagamento è arrivato anche da una notifica: resta la notifica confermata, il provvisorio si toglie
                walletUnmatched.remove(wallet)
                toUpdate += confirmWallet(wallet, r)
                toDelete += p
            } else {
                toUpdate += p.copy(
                    date = r.date,
                    parsedDate = parseDate(r.date),
                    description = r.description,
                    // l'importo della banca è il totale: la tua quota è il totale meno la parte degli altri
                    amount = if (r.amount < 0) r.amount + p.sharedAmount else r.amount,
                    source = Transaction.SOURCE_IMPORT,
                )
            }
        }

        // 3. righe contabilizzate rimaste: confermano una notifica oppure entrano
        for (r in rec.remainingRows) {
            val wallet = findWallet(walletUnmatched, r)
            if (wallet != null) {
                walletUnmatched.remove(wallet)
                toUpdate += confirmWallet(wallet, r)
                walletConfirmed++
            } else toInsert += newTransaction(r, categorize, Transaction.SOURCE_IMPORT)
        }

        // 4. righe in attesa nuove: se c'è già la notifica non si aggiungono (e la notifica resta tale), ma ciascuna ne copre una sola
        val walletForPending = walletUnmatched.toMutableList()
        var provisionalNew = 0
        for (r in newPending) {
            val wallet = findWallet(walletForPending, r)
            if (wallet != null) walletForPending.remove(wallet)
            else {
                toInsert += newTransaction(r, categorize, Transaction.SOURCE_PROVISIONAL)
                provisionalNew++
            }
        }

        return ImportPlan(
            toInsert, toUpdate, toDelete,
            provisionalNew = provisionalNew,
            provisionalConfirmed = rec.confirmed.size,
            provisionalRemoved = rec.removed.size,
            walletConfirmed = walletConfirmed,
            alreadyPresent = alreadyPresent,
        )
    }

    private fun newTransaction(r: ImportedRow, categorize: (ImportedRow) -> String, source: String) = Transaction(
        date = r.date, amount = r.amount, description = r.description,
        category = categorize(r), parsedDate = parseDate(r.date), source = source,
    )

    /** Data e descrizione diventano quelle della banca, così reimportando il file la riga si riconosce come già presente. */
    private fun confirmWallet(wallet: Transaction, r: ImportedRow) = wallet.copy(
        date = r.date, parsedDate = parseDate(r.date), description = r.description, source = Transaction.SOURCE_IMPORT,
    )

    /** La banca contabilizza il movimento fino a qualche giorno dopo la notifica. */
    private fun findWallet(wallets: List<Transaction>, r: ImportedRow): Transaction? {
        val d = parseDate(r.date) ?: return null
        return wallets.firstOrNull {
            abs(MovementSearch.totalAmount(it) - r.amount) < 0.005 &&
                !d.isBefore(it.parsedDate) && !d.isAfter(it.parsedDate!!.plusDays(WALLET_DAYS))
        }
    }

    private fun key(date: LocalDate?, amount: Double, description: String) =
        "$date|${"%.2f".format(Locale.ROOT, amount)}|${description.trim().lowercase()}"
}
