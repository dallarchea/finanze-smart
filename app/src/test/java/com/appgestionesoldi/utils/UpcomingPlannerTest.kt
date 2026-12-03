package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.database.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UpcomingPlannerTest {
    private val cycle = FinanceCycle(salaryDay = 10)
    private val today = LocalDate.of(2026, 12, 3) // ciclo 10 nov – 9 dic

    private fun tx(date: LocalDate, amount: Double, desc: String, cat: String = "Bollette") =
        Transaction(date = date.toString(), amount = amount, description = desc, category = cat, parsedDate = date)

    /** Affitto il 15, Netflix il 20 e luce il 5 di ogni ciclo, per 6 cicli. */
    private fun history(): List<Transaction> = (1..6).flatMap { back ->
        val start = cycle.getPeriodStart(-back, today)
        listOf(
            tx(start.plusDays(5), -700.0, "Affitto appartamento", "Affitto"),
            tx(start.plusDays(10), -12.99, "NETFLIX.COM", "Abbonamenti"),
            tx(start.plusDays(25), -60.0 - back, "Enel energia"),
            tx(start, 1800.0, "Stipendio", "Entrate"),
        )
    }

    @Test
    fun `ricorrenti non ancora pagate nel ciclo`() {
        val start = cycle.getPeriodStart(0, today)
        val current = listOf(
            tx(start, 1800.0, "Stipendio", "Entrate"),
            tx(start.plusDays(5), -700.0, "Affitto appartamento", "Affitto"),
            tx(start.plusDays(10), -12.99, "NETFLIX.COM", "Abbonamenti"),
            tx(start.plusDays(12), -300.0, "Esselunga", "Spesa"),
        )
        val f = UpcomingPlanner.forecast(history() + current, cycle, today = today)
        // affitto e Netflix già pagati: resta solo la luce, attesa il 5 dicembre
        assertEquals(listOf("Enel Energia"), f.items.map { it.name })
        assertEquals(LocalDate.of(2026, 12, 5), f.items[0].expectedDate)
        assertEquals(1800.0, f.income, 0.01)
        assertEquals(1012.99, f.spent, 0.01)
        assertEquals(1800 - 1012.99 - f.items[0].amount, f.freeToSpend, 0.01)
        assertEquals(7, f.daysLeft) // 3–9 dicembre
    }

    @Test
    fun `pagamento in ritardo e spese previste`() {
        val start = cycle.getPeriodStart(0, today)
        val goals = listOf(
            SavingsGoal(name = "Regali", type = SavingsGoal.TYPE_PLANNED, target = 300.0, saved = 200.0, dueDate = LocalDate.of(2026, 12, 8)),
            SavingsGoal(name = "Bollo", type = SavingsGoal.TYPE_PLANNED, target = 250.0, dueDate = LocalDate.of(2027, 3, 1)),
        )
        val f = UpcomingPlanner.forecast(history() + tx(start, 1800.0, "Stipendio", "Entrate"), cycle, goals, today)
        val rent = f.items.first { it.name.startsWith("Affitto") }
        assertTrue(rent.isLate)
        assertEquals(today, rent.expectedDate)
        val gift = f.items.single { it.isPlanned }
        assertEquals("Regali", gift.name)
        assertEquals(100.0, gift.amount, 0.01)
    }

    @Test
    fun `senza storico non inventa nulla`() {
        val f = UpcomingPlanner.forecast(listOf(tx(today, -5.0, "Bar")), cycle, today = today)
        assertTrue(f.items.isEmpty())
        assertEquals(5.0, f.spent, 0.01)
    }
}
