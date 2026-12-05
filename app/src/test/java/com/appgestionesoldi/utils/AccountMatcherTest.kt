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
    @Test fun `interessi`() {
        assertTrue(AccountMatcher.isInterest("Liquidazione interessi-commissioni-spese"))
        assertFalse(AccountMatcher.isInterest("Pagamento con carta"))
    }
}
