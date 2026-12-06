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
    // categoria automatica: positivi Entrate, negativi Altre Uscite
    private val auto = { t: Transaction -> if (t.amount > 0) Categories.INCOME else Categories.OTHER }
    private fun plan(accounts: List<Account>, all: List<Transaction>, vararg ids: Int) =
        TransferLinker.relinkPlan(accounts, all, ids.toSet(), auto).associate { it.id to it.category }

    @Test
    fun `versamento nuovo e controparte automatica`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(2), Categories.OTHER),
            tx(2, 2, 100.0, today.minusDays(2), Categories.INCOME),
        )
        assertEquals(
            mapOf(1 to Categories.SAVINGS, 2 to Categories.TRANSFERS),
            plan(listOf(main, savings(today.minusDays(30))), all, 2)
        )
    }

    @Test
    fun `controparte scelta a mano non cambia`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(2), "Spesa"),
            tx(2, 2, 100.0, today.minusDays(2), Categories.INCOME),
        )
        assertEquals(mapOf(2 to Categories.TRANSFERS), plan(listOf(main, savings(null)), all, 2))
    }

    @Test
    fun `movimento non nuovo non si tocca`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(2), Categories.OTHER),
            tx(2, 2, 100.0, today.minusDays(2), Categories.INCOME),
        )
        assertTrue(plan(listOf(main, savings(null)), all).isEmpty())
        assertTrue(plan(listOf(main, savings(null)), all, 99).isEmpty())
    }

    @Test
    fun `storico prima del saldo iniziale resta com e`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(40), Categories.OTHER),
            tx(2, 2, 100.0, today.minusDays(40), Categories.INCOME),
        )
        assertTrue(plan(listOf(main, savings(today.minusDays(30))), all, 1, 2).isEmpty())
    }

    @Test
    fun `interessi del conto di risparmio`() {
        val all = listOf(tx(1, 2, 3.2, today.minusDays(1), Categories.INCOME, "Accredito interessi"))
        assertEquals(mapOf(1 to Categories.INTEREST), plan(listOf(main, savings(null)), all, 1))
    }

    @Test
    fun `versamento gia segnato come giroconto diventa risparmio`() {
        val all = listOf(
            tx(1, 1, -100.0, today.minusDays(2), Categories.TRANSFERS),
            tx(2, 2, 100.0, today.minusDays(2), Categories.INCOME),
        )
        assertEquals(
            mapOf(1 to Categories.SAVINGS, 2 to Categories.TRANSFERS),
            plan(listOf(main, savings(null)), all, 2)
        )
    }
}
