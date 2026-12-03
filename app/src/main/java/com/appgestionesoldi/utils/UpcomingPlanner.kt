package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.database.SavingsGoal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Un'uscita attesa prima del prossimo stipendio. */
data class UpcomingItem(
    val name: String,
    val category: String,
    val amount: Double,
    val expectedDate: LocalDate,
    val isPlanned: Boolean,
    /** Doveva già arrivare ma non c'è ancora nei movimenti. */
    val isLate: Boolean,
)

/** Previsione fino al prossimo stipendio: cosa deve ancora uscire e quanto resta da spendere. */
data class UpcomingForecast(
    val cycleEnd: LocalDate,
    val daysLeft: Int,
    val income: Double,
    val spent: Double,
    val items: List<UpcomingItem>,
) {
    val upcomingTotal get() = items.sumOf { it.amount }
    /** Quanto puoi spendere liberamente dopo le uscite già previste. */
    val freeToSpend get() = income - spent - upcomingTotal
    val dailyAllowance get() = if (daysLeft > 0) freeToSpend / daysLeft else freeToSpend
}

object UpcomingPlanner {

    /**
     * Le spese ricorrenti (presenti in almeno 3 degli ultimi 6 cicli con importo stabile) che non sono ancora
     * arrivate nel ciclo in corso, al loro giorno tipico; più le spese previste che scadono entro fine ciclo.
     */
    fun forecast(
        transactions: List<Transaction>,
        cycle: FinanceCycle,
        goals: List<SavingsGoal> = emptyList(),
        today: LocalDate = LocalDate.now(),
    ): UpcomingForecast {
        val start = cycle.getPeriodStart(0, today)
        val end = cycle.getPeriodEnd(0, today)
        val current = transactions.filter { t -> t.parsedDate?.let { !it.isBefore(start) && !it.isAfter(end) } == true }
        val counted = current.filter { !Categories.isExcluded(it.category) }
        val income = counted.filter { it.amount > 0 }.sumOf { it.amount }
        val spent = -counted.filter { it.amount < 0 }.sumOf { it.amount }

        val paidNow = current.filter { it.amount < 0 }.map { FinancialAnalysis.groupKey(it) }.toSet()
        val history = (1..6).map { back ->
            val s = cycle.getPeriodStart(-back, today)
            val e = cycle.getPeriodEnd(-back, today)
            s to transactions.filter { t ->
                t.amount < 0 && !Categories.isExcluded(t.category) && t.category != "Contanti" &&
                    t.parsedDate?.let { !it.isBefore(s) && !it.isAfter(e) } == true
            }
        }.filter { it.second.isNotEmpty() }

        val recurring = if (history.size < 3) emptyList() else history
            .flatMap { (cycleStart, list) -> list.map { Triple(FinancialAnalysis.groupKey(it), cycleStart, it) } }
            .groupBy { it.first }
            .mapNotNull { (key, items) ->
                if (key in paidNow) return@mapNotNull null
                val cycles = items.map { it.second }.distinct().size
                if (cycles < 3 || items.size > cycles * 1.5) return@mapNotNull null
                val amounts = items.map { -it.third.amount }.sorted()
                val median = amounts[amounts.size / 2]
                if (median < 1 || (amounts.last() - amounts.first()) / median > 0.3) return@mapNotNull null
                // ultimo pagamento più recente di 2 cicli fa: probabilmente disdetto
                val lastCycle = items.maxOf { it.second }
                if (lastCycle.isBefore(cycle.getPeriodStart(-2, today))) return@mapNotNull null
                val offsets = items.map { ChronoUnit.DAYS.between(it.second, it.third.parsedDate).toInt() }.sorted()
                val expected = start.plusDays(offsets[offsets.size / 2].toLong()).let { if (it.isAfter(end)) end else it }
                val txs = items.map { it.third }
                UpcomingItem(
                    name = FinancialAnalysis.displayName(txs),
                    category = txs.groupingBy { it.category }.eachCount().maxBy { it.value }.key,
                    amount = median,
                    expectedDate = if (expected.isBefore(today)) today else expected,
                    isPlanned = false,
                    isLate = expected.isBefore(today),
                )
            }

        // Delle spese previste conta solo la parte non ancora accantonata: il resto è già da parte
        val planned = goals.filter { g ->
            g.isPlannedExpense && g.dueDate != null && !g.dueDate.isBefore(today) && !g.dueDate.isAfter(end) && g.target - g.saved > 0.005
        }.map { g -> UpcomingItem(g.name, "Spese previste", g.target - g.saved, g.dueDate!!, isPlanned = true, isLate = false) }

        val daysLeft = (ChronoUnit.DAYS.between(today, end) + 1).toInt().coerceAtLeast(1)
        return UpcomingForecast(end, daysLeft, income, spent, (recurring + planned).sortedBy { it.expectedDate })
    }
}
