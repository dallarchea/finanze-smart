package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Assegna un movimento al conto giusto e riconosce i giroconti fra i conti dell'utente. */
object AccountMatcher {
    private const val MIN_NUMBER_DIGITS = 6
    private const val MAX_DAYS = 5L
    private const val AMOUNT_TOLERANCE = 0.005

    // Ultime 4 cifre dopo mascheratura (•, *, due o più "." / "x") oppure dopo "carta".
    private val CARD_REGEX = Regex(
        """(?<![\d.,])(?:[•*]+|[.x]{2,})\s*(\d{4})(?!\d)|carta\s*[•*.x]*\s*(\d{4})(?!\d)""",
        RegexOption.IGNORE_CASE,
    )

    fun cardDigitsIn(text: String): String? {
        val m = CARD_REGEX.find(text) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { null }
    }

    /** Il conto della carta riconosciuta nel testo, o null se la carta manca o non è registrata. */
    fun cardAccountFor(text: String, accounts: List<Account>): Int? =
        cardAccountForDigits(cardDigitsIn(text), accounts)

    fun cardAccountForDigits(card: String?, accounts: List<Account>): Int? =
        card?.let { c -> accounts.firstOrNull { c in it.cardList }?.id }

    fun accountForNotification(text: String, accounts: List<Account>): Int =
        cardAccountFor(text, accounts) ?: Account.MAIN_ID

    /**
     * Un pagamento in attesa è il gemello di una nuova notifica? Senza carta riconosciuta: sì, in qualunque conto.
     * Con carta riconosciuta: solo se è nello stesso conto, oppure non aveva carta riconosciuta (è finito nel
     * principale per ripiego).
     */
    fun canMergePending(newCardAccount: Int?, candidateAccountId: Int, candidateCardDigits: String?): Boolean =
        newCardAccount == null || candidateAccountId == newCardAccount || candidateCardDigits == null

    fun accountForCell(cell: String?, accounts: List<Account>, fallback: Int): Int {
        if (cell.isNullOrBlank()) return fallback
        accounts.firstOrNull { numberAppearsIn(it.number, cell) }?.let { return it.id }
        val card = cardDigitsIn(cell)
        if (card != null) accounts.firstOrNull { card in it.cardList }?.let { return it.id }
        return fallback
    }

    fun isInterest(description: String): Boolean {
        val d = description.lowercase()
        return "interessi" in d || "competenze" in d
    }

    /** Il movimento di segno opposto e stesso importo in un altro conto, entro 5 giorni (il più vicino). */
    fun transferCounterpartTransaction(t: Transaction, own: Account, others: List<Transaction>): Transaction? {
        if (abs(t.amount) <= AMOUNT_TOLERANCE) return null
        val date = t.parsedDate ?: return null
        fun dist(o: Transaction) = abs(ChronoUnit.DAYS.between(date, o.parsedDate!!))
        return others
            .filter { o ->
                o.accountId != own.id && o.parsedDate != null &&
                    abs(o.amount + t.amount) <= AMOUNT_TOLERANCE && dist(o) <= MAX_DAYS
            }
            .minByOrNull { dist(it) }
    }

    /** L'altro tuo conto coinvolto nel giroconto [t] (numero nella descrizione o movimento speculare), o null. */
    fun transferCounterpartAccount(
        t: Transaction,
        own: Account,
        accounts: List<Account>,
        others: List<Transaction>,
    ): Account? {
        if (abs(t.amount) <= AMOUNT_TOLERANCE) return null
        accounts.firstOrNull { a -> a.id != own.id && numberAppearsIn(a.number, t.description) }?.let { return it }
        val match = transferCounterpartTransaction(t, own, others) ?: return null
        return accounts.firstOrNull { it.id == match.accountId }
            ?: Account(id = match.accountId, number = "", alias = "", type = Account.TYPE_MAIN)
    }

    /** Categoria di giroconto per [t], o null se non è uno spostamento fra tuoi conti. */
    fun transferCategory(
        t: Transaction,
        own: Account,
        accounts: List<Account>,
        others: List<Transaction>,
    ): String? {
        val counterpartAccount = transferCounterpartAccount(t, own, accounts, others) ?: return null
        if (own.isSavings) return Categories.TRANSFERS
        if (own.type == Account.TYPE_MAIN && t.amount < 0 && counterpartAccount.isSavings) {
            return Categories.SAVINGS
        }
        return Categories.TRANSFERS
    }

    /**
     * Il numero del conto compare scritto per intero nel testo: stessi caratteri (lettere e cifre),
     * al massimo con un separatore (spazio . / -) fra due caratteri consecutivi, non dentro un'altra sequenza.
     */
    fun numberAppearsIn(number: String, text: String): Boolean {
        val chars = number.filter { it.isLetterOrDigit() }
        if (chars.count { it in '0'..'9' } < MIN_NUMBER_DIGITS) return false
        val body = chars.map { Regex.escape(it.toString()) }.joinToString("""[\s./-]?""")
        val re = Regex("""(?<![A-Za-z0-9])$body(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
        return re.containsMatchIn(text)
    }
}
