package com.appgestionesoldi.utils

import com.appgestionesoldi.data.database.SavingsGoal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GoalPlannerTest {
    private val today = LocalDate.of(2026, 12, 3)

    private fun goal(target: Double, saved: Double = 0.0, due: LocalDate? = null, planned: Boolean = false, created: LocalDate = today, yearly: Boolean = false) =
        SavingsGoal(
            name = "Test", type = if (planned) SavingsGoal.TYPE_PLANNED else SavingsGoal.TYPE_GOAL,
            target = target, saved = saved, dueDate = due, repeatsYearly = yearly, createdAt = created
        )

    @Test
    fun `quota mensile fino alla scadenza`() {
        val p = GoalPlanner.plan(goal(1200.0, saved = 200.0, due = LocalDate.of(2027, 7, 3)), today)
        assertEquals(1000.0, p.remaining, 0.01)
        assertEquals(7, p.monthsLeft)
        assertEquals(1000.0 / 7, p.monthlyQuota!!, 0.01)
        assertEquals(GoalStatus.ON_TRACK, p.status)
    }

    @Test
    fun `stati dell'accantonamento`() {
        assertEquals(GoalStatus.DONE, GoalPlanner.plan(goal(500.0, saved = 500.0, due = today.plusMonths(2)), today).status)
        assertEquals(GoalStatus.NO_DEADLINE, GoalPlanner.plan(goal(9000.0), today).status)
        assertNull(GoalPlanner.plan(goal(9000.0), today).monthlyQuota)
        assertEquals(GoalStatus.OVERDUE, GoalPlanner.plan(goal(500.0, due = today.minusDays(3)), today).status)
        assertEquals(GoalStatus.DUE_SOON, GoalPlanner.plan(goal(600.0, due = today.plusDays(20), planned = true), today).status)
        // creato 6 mesi fa su un anno, dovrebbe essere a metà: con 100 € su 1200 è in ritardo
        val behind = goal(1200.0, saved = 100.0, due = today.plusMonths(6), created = today.minusMonths(6))
        assertEquals(GoalStatus.BEHIND, GoalPlanner.plan(behind, today).status)
    }

    @Test
    fun `riepilogo confronta le quote con il margine reale`() {
        val plans = listOf(
            GoalPlanner.plan(goal(1200.0, due = today.plusMonths(12)), today),
            GoalPlanner.plan(goal(600.0, due = today.plusMonths(6), planned = true), today),
        )
        val tight = GoalPlanner.summary(plans, averageMargin = 98.0)
        assertEquals(200.0, tight.totalMonthly, 1.0)
        assertTrue(tight.gap > 100)
        val ok = GoalPlanner.summary(plans, averageMargin = 500.0)
        assertEquals(0.0, ok.gap, 0.001)
    }

    @Test
    fun `spesa annuale riparte dopo il pagamento`() {
        val insurance = goal(600.0, saved = 650.0, due = LocalDate.of(2026, 11, 30), planned = true, yearly = true)
        val next = GoalPlanner.afterPayment(insurance, today)!!
        assertEquals(LocalDate.of(2027, 11, 30), next.dueDate)
        assertEquals(50.0, next.saved, 0.001)
        assertNull(GoalPlanner.afterPayment(insurance.copy(repeatsYearly = false), today))
    }

    @Test
    fun `avvisi di budget una sola volta per soglia`() {
        val budgets = mapOf("Ristoranti" to 150.0, "Spesa" to 300.0, "Shopping" to 100.0)
        val spent = mapOf("Ristoranti" to 125.0, "Spesa" to 320.0, "Shopping" to 40.0)
        val first = GoalPlanner.budgetAlerts(spent, budgets, emptyMap())
        assertEquals(setOf("Ristoranti" to 80, "Spesa" to 100), first.map { it.category to it.level }.toSet())
        val again = GoalPlanner.budgetAlerts(spent, budgets, mapOf("Ristoranti" to 80, "Spesa" to 100))
        assertTrue(again.isEmpty())
        val worse = GoalPlanner.budgetAlerts(spent + ("Ristoranti" to 160.0), budgets, mapOf("Ristoranti" to 80, "Spesa" to 100))
        assertEquals(listOf("Ristoranti" to 100), worse.map { it.category to it.level })
    }
}
