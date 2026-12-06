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

    private fun tx(
        id: Int, account: Int, amount: Double, day: LocalDate, cat: String, desc: String = "Bonifico",
        source: String = Transaction.SOURCE_IMPORT, card: Boolean = false,
    ) = Transaction(
        id = id, date = "", amount = amount, description = desc, category = cat, parsedDate = day, accountId = account,
        source = source, isCardPayment = card,
    )

    private val today = LocalDate.of(2026, 12, 5)
    // categoria automatica: positivi Entrate, negativi Altre Uscite
    private val auto = { t: Transaction -> if (t.amount > 0) Categories.INCOME else Categories.OTHER }
    private fun plan(accounts: List<Account>, all: List<Transaction>, vararg ids: Int) =
        TransferLinker.relinkPlan(accounts, all, ids.toSet(), auto).associate { it.id to it.category }
    private fun planUpdated(accounts: List<Account>, all: List<Transaction>, newIds: Set<Int>, updatedIds: Set<Int>) =
        TransferLinker.relinkPlan(accounts, all, newIds, auto, updatedIds).associate { it.id to it.category }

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

    @Test
    fun `pagamento con carta dopo un giroconto gia collegato resta spesa`() {
        val all = listOf(
            tx(1, 1, -50.0, today.minusDays(3), Categories.SAVINGS),
            tx(2, 2, 50.0, today.minusDays(3), Categories.TRANSFERS),
            tx(3, 1, -50.0, today.minusDays(1), Categories.OTHER, "Pagamento carta"),
        )
        assertTrue(plan(listOf(main, savings(null)), all, 3).isEmpty())
    }

    @Test
    fun `pagamento dalle notifiche dopo un giroconto gia collegato resta spesa`() {
        val all = listOf(
            tx(1, 1, -50.0, today.minusDays(3), Categories.SAVINGS),
            tx(2, 2, 50.0, today.minusDays(3), Categories.TRANSFERS),
            tx(3, 1, -50.0, today.minusDays(1), Categories.OTHER, "Bar", Transaction.SOURCE_WALLET, card = true),
        )
        assertTrue(plan(listOf(main, savings(null)), all, 3).isEmpty())
    }

    @Test
    fun `pagamento con carta non si collega mai`() {
        val all = listOf(
            tx(1, 1, -50.0, today.minusDays(1), Categories.OTHER, "Bar", Transaction.SOURCE_WALLET, card = true),
            tx(2, 2, 50.0, today.minusDays(1), Categories.INCOME),
        )
        assertTrue(plan(listOf(main, savings(null)), all, 1).isEmpty())
        assertEquals(emptyMap<Int, String>(), plan(listOf(main, savings(null)), all, 2))
    }

    @Test
    fun `giroconto notificato dall app della banca diventa risparmio`() {
        val all = listOf(
            tx(1, 1, -50.0, today.minusDays(1), Categories.OTHER, "Bonifico", Transaction.SOURCE_WALLET),
            tx(2, 2, 50.0, today.minusDays(1), Categories.INCOME),
        )
        assertEquals(
            mapOf(1 to Categories.SAVINGS, 2 to Categories.TRANSFERS),
            plan(listOf(main, savings(null)), all, 1)
        )
    }

    @Test
    fun `pagamento con carta del risparmio e entrata nel principale restano come sono`() {
        val all = listOf(
            tx(1, 2, -30.0, today.minusDays(2), Categories.OTHER, "Bar", Transaction.SOURCE_WALLET, card = true),
            tx(2, 1, 30.0, today.minusDays(1), Categories.INCOME, "Bonifico da Marco"),
        )
        assertTrue(plan(listOf(main, savings(null)), all, 2).isEmpty())
        assertTrue(plan(listOf(main, savings(null)), all, 1).isEmpty())
    }

    @Test
    fun `due uscite uguali e un solo versamento si collegano uno a uno`() {
        val all = listOf(
            tx(1, 1, -50.0, today.minusDays(2), Categories.OTHER),
            tx(2, 2, 50.0, today.minusDays(2), Categories.INCOME),
            tx(3, 1, -50.0, today.minusDays(1), Categories.OTHER, "Pagamento carta"),
        )
        assertEquals(
            mapOf(1 to Categories.SAVINGS, 2 to Categories.TRANSFERS),
            plan(listOf(main, savings(null)), all, 1, 2, 3)
        )
    }

    @Test
    fun `provvisorio confermato con categoria scelta a mano non cambia`() {
        val all = listOf(
            tx(1, 2, -100.0, today.minusDays(2), Categories.OTHER),
            tx(2, 1, 100.0, today.minusDays(2), Categories.OTHER),
        )
        assertEquals(
            mapOf(1 to Categories.TRANSFERS),
            planUpdated(listOf(main, savings(null)), all, setOf(1, 2), updatedIds = setOf(2))
        )
    }
}
