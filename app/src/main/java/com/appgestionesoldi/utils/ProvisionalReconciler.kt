package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import java.time.temporal.ChronoUnit

/**
 * Esito del confronto tra i movimenti provvisori salvati e le righe di un nuovo file.
 * [confirmed]: provvisorio e riga contabilizzata che lo sostituisce; [removed]: provvisori da togliere;
 * [remainingRows]: righe non usate per confermare, da importare come al solito.
 */
data class Reconciliation(
    val confirmed: List<Pair<Transaction, ImportedRow>>,
    val removed: List<Transaction>,
    val remainingRows: List<ImportedRow>,
)

object ProvisionalReconciler {
    /** Giorni entro cui la banca contabilizza un movimento dopo la data del provvisorio. */
    const val BOOKING_DAYS = 5L

    /**
     * [rows]: righe tra cui cercare la conferma. [coverage]: tutte le righe del file, anche quelle già presenti,
     * per sapere fin dove arriva il file (serve a togliere i provvisori annullati).
     */
    fun reconcile(provisional: List<Transaction>, rows: List<ImportedRow>, coverage: List<ImportedRow> = rows): Reconciliation {
        val coverageDates = coverage.filter { !it.pending }.mapNotNull { parseDate(it.date) }
        val dated = rows.mapIndexedNotNull { i, r -> parseDate(r.date)?.let { Triple(i, r, it) } }
        val booked = dated.filter { !it.second.pending }
        val used = mutableSetOf<Int>()
        val confirmed = mutableListOf<Pair<Transaction, ImportedRow>>()
        val removed = mutableListOf<Transaction>()

        val candidates = provisional
            .filter { it.source == Transaction.SOURCE_PROVISIONAL && it.parsedDate != null }
            .sortedBy { it.parsedDate }
        for (p in candidates) {
            val start = p.parsedDate!!
            val total = MovementSearch.totalAmount(p)
            val key = Categorizer.merchantKey(p.description)
            val match = booked
                .filter { (i, r, d) ->
                    i !in used && kotlin.math.abs(r.amount - total) < 0.005 && !d.isBefore(start) && !d.isAfter(start.plusDays(BOOKING_DAYS))
                }
                .minWithOrNull(
                    compareBy<Triple<Int, ImportedRow, java.time.LocalDate>> { ChronoUnit.DAYS.between(start, it.third) }
                        .thenBy { if (Categorizer.merchantKey(it.second.description) == key) 0 else 1 }
                        .thenBy { it.first }
                )
            if (match != null) {
                used += match.first
                confirmed += p to match.second
                continue
            }
            // Il file arriva oltre la finestra di contabilizzazione e il movimento non c'è: preautorizzazione annullata.
            // Se la stessa riga è ancora in attesa nel file, il provvisorio è ancora valido.
            val stillPending = dated.any { (_, r, d) ->
                r.pending && d == start && kotlin.math.abs(r.amount - total) < 0.005 &&
                    r.description.trim().equals(p.description.trim(), ignoreCase = true)
            }
            val fileCovers = coverageDates.any { it.isAfter(start.plusDays(BOOKING_DAYS)) }
            if (fileCovers && !stillPending) removed += p
        }
        return Reconciliation(confirmed, removed, rows.filterIndexed { i, _ -> i !in used })
    }
}
