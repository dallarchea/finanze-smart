package com.appgestionesoldi.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class FinanceCycle(
    val salaryDay: Int,
    val monthlyBudget: Double
) {
    fun getPeriodStart(offsetMonths: Int = 0): LocalDate {
        val today = LocalDate.now().plusMonths(offsetMonths.toLong())
        return if (today.dayOfMonth >= salaryDay) {
            LocalDate.of(today.year, today.month, salaryDay)
        } else {
            val previousMonth = today.minusMonths(1)
            LocalDate.of(previousMonth.year, previousMonth.month, salaryDay)
        }
    }

    fun getPeriodEnd(offsetMonths: Int = 0): LocalDate {
        return getPeriodStart(offsetMonths).plusMonths(1).minusDays(1)
    }

    fun currentPeriodLabel(offsetMonths: Int = 0): String {
        val start = getPeriodStart(offsetMonths)
        val end = getPeriodEnd(offsetMonths)
        val formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        return "${start.format(formatter)} - ${end.format(formatter)}"
    }
}
