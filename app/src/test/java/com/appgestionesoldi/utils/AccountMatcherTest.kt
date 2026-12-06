package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AccountMatcherTest {
    private val main = Account(1, "1000/00001234", "Conto principale", Account.TYPE_MAIN)
    private val acc = Account(2, "IT00X0000000000000000099999", "Accumulo", Account.TYPE_SAVINGS, cards = "4321", annualRatePercent = 3.0)
    private fun tx(id: Int, account: Int, amount: Double, desc: String, day: Int) =
        Transaction(id = id, date = "", amount = amount, description = desc, category = Categories.INCOME,
            parsedDate = LocalDate.of(2026, 11, day), accountId = account)

    @Test fun `cifre della carta nelle notifiche`() {
        assertEquals("1234", AccountMatcher.cardDigitsIn("4,50 € con Visa •••• 1234"))
        assertEquals("0582", AccountMatcher.cardDigitsIn("Pagamento di 35,50 € presso BAR con carta *0582"))
        assertEquals("1234", AccountMatcher.cardDigitsIn("**** 1234"))
        assertEquals("1234", AccountMatcher.cardDigitsIn("carta ...1234"))
        assertNull(AccountMatcher.cardDigitsIn("€12,00"))
        assertNull(AccountMatcher.cardDigitsIn("Pagato 1.2345 € il 2026"))
    }
    @Test fun `notifica con carta sconosciuta o senza carta va nel principale`() {
        assertEquals(2, AccountMatcher.accountForNotification("4,00 € con Visa •••• 4321", listOf(main, acc)))
        assertEquals(1, AccountMatcher.accountForNotification("4,00 € con Visa •••• 9999", listOf(main, acc)))
        assertEquals(1, AccountMatcher.accountForNotification("€4,00", listOf(main, acc)))
    }
    @Test fun `conto della carta riconosciuta`() {
        val both = listOf(main, acc)
        assertEquals(2, AccountMatcher.cardAccountFor("4,00 € con Visa •••• 4321", both))
        assertNull(AccountMatcher.cardAccountFor("4,00 € con Visa •••• 9999", both))
        assertNull(AccountMatcher.cardAccountFor("€4,00", both))
    }
    @Test fun `unione dei pagamenti in attesa`() {
        // carta A contro un principale con la carta del principale: pagamenti diversi
        assertFalse(AccountMatcher.canMergePending(2, 1, "1234"))
        // carta A contro un principale per ripiego (senza carta): gemello
        assertTrue(AccountMatcher.canMergePending(2, 1, null))
        // stessa carta / stesso conto
        assertTrue(AccountMatcher.canMergePending(2, 2, "4321"))
        // carta A contro un altro conto con carta riconosciuta: diversi
        assertFalse(AccountMatcher.canMergePending(2, 3, "5555"))
        // senza carta: qualunque candidato
        assertTrue(AccountMatcher.canMergePending(null, 1, "1234"))
        assertTrue(AccountMatcher.canMergePending(null, 2, null))
    }
    @Test fun `cella conto o carta`() {
        assertEquals(1, AccountMatcher.accountForCell("Conto 1000/00001234", listOf(main, acc), fallback = 2))
        assertEquals(2, AccountMatcher.accountForCell("Carta **** 4321", listOf(main, acc), fallback = 1))
        assertEquals(2, AccountMatcher.accountForCell("altro", listOf(main, acc), fallback = 2))
        assertEquals(2, AccountMatcher.accountForCell(null, listOf(main, acc), fallback = 2))
    }
    @Test fun `versamento verso l accumulo`() {
        val out = tx(10, 1, -50.0, "Bonifico disposto", 17)
        val inn = tx(11, 2, 50.0, "Bonifico ricevuto", 18)
        assertEquals(Categories.SAVINGS, AccountMatcher.transferCategory(out, main, listOf(main, acc), listOf(inn)))
        assertEquals(Categories.TRANSFERS, AccountMatcher.transferCategory(inn, acc, listOf(main, acc), listOf(out)))
    }
    @Test fun `bonifico di un amico non e un giroconto`() {
        val friend = tx(12, 2, 30.0, "Bonifico ricevuto da Mario", 18)
        assertNull(AccountMatcher.transferCategory(friend, acc, listOf(main, acc), listOf(tx(13, 1, -50.0, "Bonifico", 18))))
    }
    @Test fun `controparte oltre 5 giorni non vale`() {
        val inn = tx(11, 2, 50.0, "Bonifico ricevuto", 23)
        assertNull(AccountMatcher.transferCategory(inn, acc, listOf(main, acc), listOf(tx(10, 1, -50.0, "Bonifico", 17))))
    }
    @Test fun `numero dell altro conto nella descrizione`() {
        val inn = tx(11, 2, 20.0, "Bonifico ricevuto MIO 1000/00001234", 18)
        assertEquals(Categories.TRANSFERS, AccountMatcher.transferCategory(inn, acc, listOf(main, acc), emptyList()))
    }
    @Test fun `movimenti dello stesso conto non sono controparte`() {
        val a = tx(20, 1, -50.0, "Bonifico", 17)
        val b = tx(21, 1, 50.0, "Rimborso", 18)
        assertNull(AccountMatcher.transferCategory(a, main, listOf(main, acc), listOf(b)))
    }
    @Test fun `cifre sparse che formano il numero non contano`() {
        val t = tx(30, 2, 20.0, "Pagamento 10/00 del 0000 importo 1234,00", 18)
        assertNull(AccountMatcher.transferCategory(t, acc, listOf(main, acc), emptyList()))
        val u = tx(31, 2, 20.0, "Rif 1000 e 0000 1234 euro", 18)
        assertNull(AccountMatcher.transferCategory(u, acc, listOf(main, acc), emptyList()))
    }
    @Test fun `numero scritto in modi diversi`() {
        for (d in listOf("100000001234", "1000 00001234", "1000/00001234", "1000.0000.1234")) {
            val inn = tx(32, 2, 20.0, "Bonifico MIO $d", 18)
            assertEquals(d, Categories.TRANSFERS, AccountMatcher.transferCategory(inn, acc, listOf(main, acc), emptyList()))
        }
    }
    @Test fun `uscita dal principale verso numero del risparmio e risparmio`() {
        val out = tx(33, 1, -40.0, "Bonifico a IT00X0000000000000000099999", 18)
        assertEquals(Categories.SAVINGS, AccountMatcher.transferCategory(out, main, listOf(main, acc), emptyList()))
    }
    @Test fun `controparte piu vicina e importo zero`() {
        val out = tx(34, 1, -50.0, "Bonifico", 20)
        val far = tx(35, 9, 50.0, "Bonifico", 16) // conto sconosciuto, 4 giorni
        val near = tx(36, 2, 50.0, "Bonifico", 19) // accumulo, 1 giorno
        assertEquals(Categories.SAVINGS, AccountMatcher.transferCategory(out, main, listOf(main, acc), listOf(far, near)))
        assertNull(AccountMatcher.transferCategory(tx(37, 2, 0.0, "x", 20), acc, listOf(main, acc), listOf(tx(38, 1, 0.0, "y", 20))))
        assertNull(AccountMatcher.transferCategory(tx(39, 2, 0.0, "MIO 1000/00001234", 20), acc, listOf(main, acc), emptyList()))
    }
    @Test fun `interessi`() {
        assertTrue(AccountMatcher.isInterest("Liquidazione interessi-commissioni-spese"))
        assertFalse(AccountMatcher.isInterest("Pagamento con carta"))
    }
}
