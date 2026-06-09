package com.appgestionesoldi.data

import java.time.LocalDate

data class FinanceCycle(
    val salaryDay: Int,
    val monthlyBudget: Double
) {
    fun currentPeriodLabel(): String {
        val today = LocalDate.now()
        val start = if (today.dayOfMonth >= salaryDay) {
            LocalDate.of(today.year, today.month, salaryDay)
        } else {
            val previousMonth = today.monthValue - 1
            val year = if (previousMonth == 0) today.year - 1 else today.year
            val month = if (previousMonth == 0) 12 else previousMonth
            LocalDate.of(year, month, salaryDay)
        }

        val end = start.plusMonths(1).minusDays(1)
        return "${start.dayOfMonth}/${start.monthValue} - ${end.dayOfMonth}/${end.monthValue}"
    }
}
