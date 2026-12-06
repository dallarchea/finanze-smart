package com.appgestionesoldi.data

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.utils.Categories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TransferLinkerTest {
    private val main = Account(id = 1, number = "", alias = "", type = Account.TYPE_MAIN)
    private fun savings(start: LocalDate?) =
        Account(id = 2, number = "IT00X0000000000012345678", alias = "", type = Account.TYPE_SAVINGS, startBalanceDate = start)

    private fun tx(id: Int, account: Int, amount: Double, day: LocalDate, cat: String, desc: String = "Bonifico") =
        Transaction(id = id, date = "", amount = amount, description = desc, category = cat, parsedDate = day, accountId = account)

    private val today = LocalDate.of(2026, 12, 5)
    private val since = today.minusDays(60)

    @Test
    fun `versamento verso il risparmio dopo il saldo iniziale`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(2), Categories.OTHER),
            tx(2, 2, 100.0, today.minusDays(2), Categories.INCOME),
        )
        val out = TransferLinker.relinkPlan(listOf(main, savings(today.minusDays(30))), all, since)
        assertEquals(mapOf(1 to Categories.SAVINGS, 2 to Categories.TRANSFERS), out.associate { it.id to it.category })
    }

    @Test
    fun `storico prima del saldo iniziale resta com e`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(40), Categories.OTHER),
            tx(2, 2, 100.0, today.minusDays(40), Categories.INCOME),
        )
        assertTrue(TransferLinker.relinkPlan(listOf(main, savings(today.minusDays(30))), all, since).isEmpty())
    }

    @Test
    fun `interessi del conto di risparmio`() {
        val all = listOf(tx(1, 2, 3.2, today.minusDays(1), Categories.INCOME, "Accredito interessi"))
        val out = TransferLinker.relinkPlan(listOf(main, savings(null)), all, since)
        assertEquals(Categories.INTEREST, out.single().category)
    }
}
