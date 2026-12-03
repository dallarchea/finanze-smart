package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PriceChangesTest {
    private val today = LocalDate.of(2026, 12, 3)

    private fun tx(monthsAgo: Int, amount: Double, desc: String, cat: String = "Abbonamenti", day: Int = 5) =
        today.minusMonths(monthsAgo.toLong()).withDayOfMonth(day).let {
            Transaction(date = it.toString(), amount = -amount, description = desc, category = cat, parsedDate = it)
        }

    @Test
    fun `abbonamento aumentato di recente`() {
        val netflix = (12 downTo 2).map { tx(it, 12.99, "NETFLIX.COM") } + listOf(tx(1, 13.99, "NETFLIX.COM"), tx(0, 13.99, "NETFLIX.COM", day = 2))
        val changes = PriceChanges.detect(netflix, today)
        assertEquals(1, changes.size)
        val c = changes[0]
        assertEquals("Netflix", c.name)
        assertEquals(12.99, c.oldAmount, 0.001)
        assertEquals(13.99, c.newAmount, 0.001)
        assertEquals(12.0, c.yearlyImpact, 0.01)
        assertEquals(today.minusMonths(1).withDayOfMonth(5), c.since)
    }

    @Test
    fun `ignora bollette variabili, aumenti vecchi e spese frequenti`() {
        // bolletta che cambia ogni mese
        val bill = (8 downTo 0).map { tx(it, 60.0 + it * 3, "Enel energia", "Bollette") }
        // aumento di 6 mesi fa: già noto
        val gym = (12 downTo 7).map { tx(it, 40.0, "Palestra Fit") } + (6 downTo 0).map { tx(it, 45.0, "Palestra Fit") }
        // bar: più volte al mese
        val bar = (6 downTo 0).flatMap { listOf(tx(it, 1.2, "Bar Centrale", "Ristoranti", 3), tx(it, 1.5, "Bar Centrale", "Ristoranti", 20)) }
        // calo di prezzo: non è un aumento
        val spotify = (10 downTo 2).map { tx(it, 11.99, "Spotify") } + listOf(tx(1, 9.99, "Spotify"), tx(0, 9.99, "Spotify"))
        assertTrue(PriceChanges.detect(bill + gym + bar + spotify, today).isEmpty())
    }
}
