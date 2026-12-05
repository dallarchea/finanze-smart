package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max

enum class PaceVerdict { FASTER, IN_LINE, SLOWER }

/** Spesa ordinaria del ciclo attuale fino a oggi, confrontata con quanto di solito si è speso entro lo stesso giorno. */
data class CyclePace(
    val dayOfCycle: Int,
    val spentSoFar: Double,
    val usualSoFar: Double,
    val verdict: PaceVerdict,
) {
    val difference: Double get() = spentSoFar - usualSoFar
}

object CyclePaceCalculator {
    private const val MIN_CLOSED_CYCLES = 3

    fun compute(
        transactions: List<Transaction>,
        cycle: FinanceCycle,
        today: LocalDate = LocalDate.now(),
        cyclesBack: Int = 6,
        /** Soglia delle spese straordinarie; se manca si ricava dai cicli chiusi usati qui (nell'app è quella del report). */
        oneOffThreshold: Double? = null,
        /** Spesa mensile media per categoria; se manca si ricava dai cicli chiusi usati qui (nell'app è quella del report). */
        categoryMonthlyAvg: Map<String, Double>? = null,
    ): CyclePace? {
        val dated = transactions.filter { it.parsedDate != null }
        val dayOfCycle = ChronoUnit.DAYS.between(cycle.getPeriodStart(0, today), today).toInt() + 1

        // Cicli chiusi (dal più recente) che hanno movimenti
        val closed = (1..cyclesBack).mapNotNull { back ->
            val start = cycle.getPeriodStart(-back, today)
            val end = cycle.getPeriodEnd(-back, today)
            val list = dated.filter { !it.parsedDate!!.isBefore(start) && !it.parsedDate.isAfter(end) }
            if (list.isEmpty()) null else start to list.filter(::isExpense)
        }
        if (closed.size < MIN_CLOSED_CYCLES) return null

        val avgExpenses = closed.map { (_, expenses) -> expenses.sumOf { -it.amount } }.average()
        val threshold = oneOffThreshold ?: FinancialAnalysis.oneOffThreshold(avgExpenses)
        val averages = categoryMonthlyAvg
            ?: closed.flatMap { it.second }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { -it.amount } / closed.size }
        fun ordinary(list: List<Transaction>) = list.filter {
            !FinancialAnalysis.isOneOff(-it.amount, threshold, averages[it.category] ?: 0.0)
        }

        val usual = closed.map { (start, expenses) ->
            val limit = start.plusDays((dayOfCycle - 1).toLong())
            ordinary(expenses).filter { !it.parsedDate!!.isAfter(limit) }.sumOf { -it.amount }
        }.average()

        val currentStart = cycle.getPeriodStart(0, today)
        val spent = ordinary(
            dated.filter { !it.parsedDate!!.isBefore(currentStart) && !it.parsedDate.isAfter(today) }.filter(::isExpense),
        ).sumOf { -it.amount }

        val margin = max(50.0, usual * 0.10)
        val diff = spent - usual
        val verdict = when {
            diff > margin -> PaceVerdict.FASTER
            diff < -margin -> PaceVerdict.SLOWER
            else -> PaceVerdict.IN_LINE
        }
        return CyclePace(dayOfCycle, spent, usual, verdict)
    }

    private fun isExpense(t: Transaction) = t.amount < 0 && !Categories.isExcluded(t.category)
}
