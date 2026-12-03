package com.appgestionesoldi.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class FinanceCycle(
    val salaryDay: Int,
    val monthlyBudget: Double = 0.0
) {
    /** Giorno di accredito effettivo nel mese dato (es. 31 → 28/29 a febbraio). */
    private fun dayIn(month: YearMonth): LocalDate =
        month.atDay(salaryDay.coerceIn(1, month.lengthOfMonth()))

    fun getPeriodStart(offsetMonths: Int = 0, today: LocalDate = LocalDate.now()): LocalDate {
        val thisMonth = YearMonth.from(today)
        val currentStart = if (!today.isBefore(dayIn(thisMonth))) dayIn(thisMonth) else dayIn(thisMonth.minusMonths(1))
        return dayIn(YearMonth.from(currentStart).plusMonths(offsetMonths.toLong()))
    }

    fun getPeriodEnd(offsetMonths: Int = 0, today: LocalDate = LocalDate.now()): LocalDate =
        getPeriodStart(offsetMonths + 1, today).minusDays(1)

    fun currentPeriodLabel(offsetMonths: Int = 0): String {
        val start = getPeriodStart(offsetMonths)
        val end = getPeriodEnd(offsetMonths)
        val formatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
        return "${start.format(formatter)} – ${end.format(formatter)}"
    }
}
