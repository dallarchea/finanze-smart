package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Un pagamento ricorrente che è aumentato: abbonamenti, canoni, rate. */
data class PriceChange(
    val name: String,
    val category: String,
    val oldAmount: Double,
    val newAmount: Double,
    /** Primo addebito al nuovo prezzo. */
    val since: LocalDate,
    /** Chiave stabile per avvisare una volta sola. */
    val key: String,
) {
    val increase get() = newAmount - oldAmount
    val percent get() = increase / oldAmount
    /** Quanto costa in più in un anno, con addebito mensile. */
    val yearlyImpact get() = increase * 12
}

object PriceChanges {
    /** Un aumento è "recente" se il primo addebito al nuovo prezzo è degli ultimi 70 giorni. */
    private const val RECENT_DAYS = 70L

    fun detect(transactions: List<Transaction>, today: LocalDate = LocalDate.now()): List<PriceChange> {
        val from = today.minusMonths(13)
        return transactions
            .filter { it.amount < 0 && it.parsedDate != null && !it.parsedDate.isBefore(from) && !Categories.isExcluded(it.category) && it.category != "Contanti" }
            .groupBy { FinancialAnalysis.groupKey(it) }
            .filterKeys { !it.startsWith("#") } // senza un esercente riconoscibile non si può confrontare
            .mapNotNull { (key, list) -> detectIn(key, list.sortedBy { it.parsedDate }, today) }
            .sortedByDescending { it.yearlyImpact }
    }

    private fun same(a: Double, b: Double) = abs(a - b) <= maxOf(0.01, b * 0.01)

    private fun detectIn(key: String, items: List<Transaction>, today: LocalDate): PriceChange? {
        // un addebito al mese: più movimenti nello stesso mese vuol dire spesa variabile (bar, supermercato)
        val months = items.map { YearMonth.from(it.parsedDate) }
        if (months.distinct().size < 4 || months.size > months.distinct().size) return null

        val amounts = items.map { -it.amount }
        val latest = amounts.last()
        // inizio del nuovo prezzo: da lì in poi tutti gli addebiti sono uguali all'ultimo
        var start = amounts.size - 1
        while (start > 0 && same(amounts[start - 1], latest)) start--
        if (start < 3) return null // servono almeno 3 addebiti al vecchio prezzo

        val before = amounts.subList(start - 3, start)
        val old = before.last()
        if (before.any { !same(it, old) }) return null // prima variava già: non è un prezzo fisso
        val increase = latest - old
        if (increase < maxOf(0.5, old * 0.02) || increase > old * 0.5) return null

        val since = items[start].parsedDate!!
        if (ChronoUnit.DAYS.between(since, today) > RECENT_DAYS) return null

        val category = items.last().category
        return PriceChange(
            name = FinancialAnalysis.displayName(items),
            category = category,
            oldAmount = old,
            newAmount = latest,
            since = since,
            key = "$key|${"%.2f".format(java.util.Locale.ROOT, latest)}",
        )
    }
}
