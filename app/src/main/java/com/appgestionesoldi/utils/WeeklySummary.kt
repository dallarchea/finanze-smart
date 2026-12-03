package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

data class WeeklyReport(
    val from: LocalDate,
    val to: LocalDate,
    val spent: Double,
    /** Spesa di una settimana tipica (mediana delle 8 precedenti), se c'è abbastanza storico. */
    val typicalWeek: Double?,
    val topCategories: List<Pair<String, Double>>,
) {
    val title: String
        get() = when {
            typicalWeek == null || typicalWeek <= 0 -> "Settimana: spesi ${euro(spent)}"
            spent > typicalWeek * 1.15 -> "Settimana sopra la media: ${euro(spent)}"
            spent < typicalWeek * 0.85 -> "Settimana sotto la media: ${euro(spent)}"
            else -> "Settimana nella media: ${euro(spent)}"
        }

    fun lines(dailyAllowance: Double?, daysLeft: Int?): List<String> = buildList {
        if (typicalWeek != null && typicalWeek > 0) {
            val delta = ((spent - typicalWeek) / typicalWeek * 100).roundToInt()
            add("Una tua settimana tipica: ${euro(typicalWeek)} (${if (delta >= 0) "+" else "−"}${abs(delta)}%)")
        }
        if (topCategories.isNotEmpty()) {
            add("Soprattutto: " + topCategories.joinToString(", ") { "${it.first} ${euro(it.second)}" })
        }
        if (dailyAllowance != null && daysLeft != null) {
            add(
                if (dailyAllowance > 0) "Fino allo stipendio: ${euro(dailyAllowance)} al giorno per $daysLeft ${if (daysLeft == 1) "giorno" else "giorni"}"
                else "Le uscite attese superano quello che resta fino allo stipendio"
            )
        }
    }
}

object WeeklySummary {
    /** Gli ultimi 7 giorni (ieri compreso, oggi escluso) confrontati con le 8 settimane precedenti. */
    fun build(transactions: List<Transaction>, today: LocalDate = LocalDate.now()): WeeklyReport? {
        val expenses = transactions.filter { it.amount < 0 && it.parsedDate != null && !Categories.isExcluded(it.category) }
        fun week(endExclusive: LocalDate) = expenses.filter { !it.parsedDate!!.isBefore(endExclusive.minusDays(7)) && it.parsedDate.isBefore(endExclusive) }

        val current = week(today)
        if (current.isEmpty()) return null
        val previous = (1..8).map { w -> week(today.minusDays(7L * w)).sumOf { -it.amount } }
        // la mediana non si fa trascinare da una settimana con una spesa eccezionale
        val withData = previous.filter { it > 0 }
        val typical = if (withData.size >= 4) withData.sorted()[withData.size / 2] else null

        return WeeklyReport(
            from = today.minusDays(7),
            to = today.minusDays(1),
            spent = current.sumOf { -it.amount },
            typicalWeek = typical,
            topCategories = current.groupBy { it.category }
                .map { (c, list) -> c to list.sumOf { -it.amount } }
                .sortedByDescending { it.second }
                .take(2),
        )
    }
}
