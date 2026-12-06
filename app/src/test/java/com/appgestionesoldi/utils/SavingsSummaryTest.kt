package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SavingsSummaryTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val acc = Account(2, "", "Accumulo", Account.TYPE_SAVINGS, annualRatePercent = 3.0,
        startBalance = 1000.0, startBalanceDate = LocalDate.of(2026, 11, 30))

    private fun t(amount: Double, cat: String, d: LocalDate) =
        Transaction(date = "", amount = amount, description = "x", category = cat, parsedDate = d, accountId = 2)

    @Test
    fun `saldo dai movimenti dopo la data iniziale`() {
        val list = listOf(
            t(-200.0, Categories.OTHER, LocalDate.of(2026, 11, 30)),   // stesso giorno: escluso
            t(50.0, Categories.TRANSFERS, LocalDate.of(2026, 12, 1)),
            t(0.02, Categories.INTEREST, LocalDate.of(2026, 12, 3)),
            t(-4.0, Categories.OTHER, LocalDate.of(2026, 12, 4)),
        )
        val s = SavingsSummaries.compute(acc, list, today)
        assertEquals(1046.02, s.balance, 0.001)
        assertEquals(50.0, s.depositedThisMonth, 0.001)
        assertEquals(4.0, s.cardSpentThisMonth, 0.001)
        assertEquals(0.02, s.interestThisYear, 0.001)
    }

    @Test
    fun `previsione a 12 mesi al 3 per cento annuo`() {
        val s = SavingsSummaries.compute(acc, emptyList(), today)
        assertEquals(1000.0 * Math.pow(1 + 0.03 / 12, 12.0), s.forecast12, 0.01)   // ≈ 1030,42
    }

    @Test
    fun `senza data iniziale contano tutti i movimenti`() {
        val s = SavingsSummaries.compute(acc.copy(startBalance = 0.0, startBalanceDate = null),
            listOf(t(10.0, Categories.TRANSFERS, LocalDate.of(2025, 1, 1))), today)
        assertEquals(10.0, s.balance, 0.001)
    }
}
