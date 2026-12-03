package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeeklySummaryTest {
    private val monday = LocalDate.of(2026, 12, 7)

    private fun tx(date: LocalDate, amount: Double, cat: String) =
        Transaction(date = date.toString(), amount = amount, description = cat, category = cat, parsedDate = date)

    /** 8 settimane da 200 € (una con un acquisto eccezionale da 2.000 €) e l'ultima da 300 €. */
    private fun data(): List<Transaction> =
        (1..8).flatMap { w ->
            val day = monday.minusDays(7L * w + 3)
            listOf(tx(day, -150.0, "Spesa"), tx(day, -50.0, "Ristoranti")) + if (w == 3) listOf(tx(day, -2000.0, "Casa")) else emptyList()
        } + listOf(
            tx(monday.minusDays(2), -180.0, "Spesa"),
            tx(monday.minusDays(1), -120.0, "Ristoranti"),
            tx(monday.minusDays(1), -500.0, "Risparmi"), // giroconto: non è una spesa
            tx(monday, -40.0, "Spesa"), // oggi: entra nella settimana prossima
        )

    @Test
    fun `settimana confrontata con la mediana delle precedenti`() {
        val r = WeeklySummary.build(data(), monday)!!
        assertEquals(300.0, r.spent, 0.01)
        assertEquals(200.0, r.typicalWeek!!, 0.01) // la settimana da 2.200 € non sposta la mediana
        assertTrue(r.title.startsWith("Settimana sopra la media"))
        assertEquals(listOf("Spesa", "Ristoranti"), r.topCategories.map { it.first })
        val lines = r.lines(dailyAllowance = 25.0, daysLeft = 3)
        assertTrue(lines[0].contains("+50%"))
        assertTrue(lines.last().contains("al giorno per 3 giorni"))
    }

    @Test
    fun `senza spese nella settimana non c'è riepilogo`() {
        assertNull(WeeklySummary.build(listOf(tx(monday.minusDays(20), -10.0, "Spesa")), monday))
    }

    @Test
    fun `poco storico niente confronto`() {
        val r = WeeklySummary.build(listOf(tx(monday.minusDays(1), -30.0, "Spesa")), monday)!!
        assertNull(r.typicalWeek)
        assertEquals("Settimana: spesi ${FinancialAnalysis.euro(30.0)}", r.title)
    }
}
