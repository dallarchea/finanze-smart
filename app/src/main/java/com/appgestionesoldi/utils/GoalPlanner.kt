package com.appgestionesoldi.utils

import com.appgestionesoldi.data.database.SavingsGoal
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max

enum class GoalStatus { DONE, ON_TRACK, BEHIND, DUE_SOON, OVERDUE, NO_DEADLINE }

/** Piano di un accantonamento: quanto manca, quanto mettere da parte al mese, come sta andando. */
data class GoalPlan(
    val goal: SavingsGoal,
    val remaining: Double,
    val progress: Float,
    val monthsLeft: Int?,
    val daysLeft: Long?,
    /** Quota da mettere da parte ogni mese per arrivare in tempo. */
    val monthlyQuota: Double?,
    val status: GoalStatus,
    val message: String,
)

/** Somma delle quote mensili confrontata con quanto ti resta davvero a fine mese. */
data class PlanSummary(
    val totalMonthly: Double,
    val averageMargin: Double?,
    /** Quanto manca al margine per coprire tutte le quote (0 se basta). */
    val gap: Double,
    val message: String,
)

data class BudgetSuggestion(val category: String, val average: Double, val suggested: Double, val reason: String)

/** Soglia di budget raggiunta in una categoria: 80 = quasi esaurito, 100 = superato. */
data class BudgetAlert(val category: String, val spent: Double, val budget: Double, val level: Int)

object GoalPlanner {

    /** Una spesa prevista entra in "scadenza vicina" a 30 giorni. */
    const val DUE_SOON_DAYS = 30L

    fun plan(goal: SavingsGoal, today: LocalDate = LocalDate.now()): GoalPlan {
        val remaining = (goal.target - goal.saved).coerceAtLeast(0.0)
        val progress = if (goal.target > 0) (goal.saved / goal.target).toFloat().coerceIn(0f, 1f) else 0f
        val due = goal.dueDate
        val daysLeft = due?.let { ChronoUnit.DAYS.between(today, it) }
        // Mesi che restano, contando anche quello in corso: entro fine marzo da dicembre = 4 versamenti
        val monthsLeft = due?.let { max(1, ceil(ChronoUnit.DAYS.between(today, it) / 30.44).toInt()) }
        val quota = if (remaining > 0 && monthsLeft != null && daysLeft!! >= 0) remaining / monthsLeft else null

        val status = when {
            remaining <= 0.005 -> GoalStatus.DONE
            due == null -> GoalStatus.NO_DEADLINE
            daysLeft!! < 0 -> GoalStatus.OVERDUE
            goal.isPlannedExpense && daysLeft <= DUE_SOON_DAYS -> GoalStatus.DUE_SOON
            isBehind(goal, today) -> GoalStatus.BEHIND
            else -> GoalStatus.ON_TRACK
        }
        val message = when (status) {
            GoalStatus.DONE -> if (goal.isPlannedExpense) "Pronto: hai accantonato tutto" else "Obiettivo raggiunto!"
            GoalStatus.NO_DEADLINE -> "Mancano ${euro(remaining)}. Aggiungi una scadenza per sapere quanto mettere da parte al mese."
            GoalStatus.OVERDUE -> "Scaduto da ${-daysLeft!!} giorni: mancano ancora ${euro(remaining)}"
            GoalStatus.DUE_SOON -> "Scade tra $daysLeft giorni: mancano ${euro(remaining)}"
            GoalStatus.BEHIND -> "In ritardo: metti da parte ${euro(quota ?: remaining)} al mese per recuperare"
            GoalStatus.ON_TRACK -> "In linea: ${euro(quota ?: 0.0)} al mese per $monthsLeft ${if (monthsLeft == 1) "mese" else "mesi"}"
        }
        return GoalPlan(goal, remaining, progress, monthsLeft, daysLeft, quota, status, message)
    }

    /** In ritardo se hai accantonato meno dell'85% di quanto avresti dovuto, a quote costanti dalla creazione. */
    private fun isBehind(goal: SavingsGoal, today: LocalDate): Boolean {
        val due = goal.dueDate ?: return false
        val total = ChronoUnit.DAYS.between(goal.createdAt, due).coerceAtLeast(1)
        val elapsed = ChronoUnit.DAYS.between(goal.createdAt, today).coerceIn(0, total)
        if (elapsed < 30) return false // il primo mese non si giudica
        val expected = goal.target * elapsed / total
        return goal.saved < expected * 0.85
    }

    fun summary(plans: List<GoalPlan>, averageMargin: Double?): PlanSummary {
        val active = plans.filter { it.status != GoalStatus.DONE }
        val total = active.sumOf { it.monthlyQuota ?: 0.0 }
        val gap = if (averageMargin != null) (total - averageMargin.coerceAtLeast(0.0)).coerceAtLeast(0.0) else 0.0
        val message = when {
            active.isEmpty() && plans.isNotEmpty() -> "Tutti i tuoi obiettivi sono completati."
            total <= 0.005 -> "Aggiungi una scadenza agli obiettivi per calcolare quanto accantonare ogni mese."
            averageMargin == null -> "Per rispettare le scadenze metti da parte ${euro(total)} al mese."
            gap > 0.005 -> "Servono ${euro(total)} al mese ma in media ti restano ${euro(averageMargin.coerceAtLeast(0.0))}: " +
                "mancano ${euro(gap)}. Allunga qualche scadenza o segui i consigli in Statistiche."
            else -> "Servono ${euro(total)} al mese e in media ti restano ${euro(averageMargin)}: ce la fai, con ${euro(averageMargin - total)} di margine."
        }
        return PlanSummary(total, averageMargin, gap, message)
    }

    /** Dopo aver pagato una spesa prevista: se si ripete ogni anno riparte con la scadenza dell'anno dopo. */
    fun afterPayment(goal: SavingsGoal, today: LocalDate = LocalDate.now()): SavingsGoal? {
        if (!goal.repeatsYearly || goal.dueDate == null) return null
        var next = goal.dueDate.plusYears(1)
        while (!next.isAfter(today)) next = next.plusYears(1)
        return goal.copy(saved = (goal.saved - goal.target).coerceAtLeast(0.0), dueDate = next, createdAt = today)
    }

    /**
     * Budget proposti dalla media dei cicli chiusi: −10% sulle spese voluttuarie (dove è facile risparmiare),
     * la media arrotondata sulle altre spese variabili. Le spese fisse non hanno bisogno di un budget.
     */
    fun suggestBudgets(report: FinancialReport): List<BudgetSuggestion> =
        report.categories
            .filter { it.average >= 20 && it.name !in FinancialAnalysis.FIXED_CATEGORIES && it.name != Categories.INCOME && !Categories.isExcluded(it.name) }
            .map { c ->
                val discretionary = c.name in FinancialAnalysis.DISCRETIONARY_CATEGORIES
                val value = roundTo5(if (discretionary) c.average * 0.9 else c.average)
                BudgetSuggestion(
                    c.name, c.average, value,
                    if (discretionary) "media ${euro(c.average)}, −10%" else "media ${euro(c.average)}"
                )
            }
            .sortedByDescending { it.average }

    private fun roundTo5(v: Double) = max(5.0, Math.round(v / 5.0) * 5.0)

    /**
     * Soglie raggiunte nel ciclo: restituisce solo quelle nuove rispetto a [alreadyNotified]
     * (categoria → soglia già segnalata), così ogni avviso arriva una volta sola per ciclo.
     */
    fun budgetAlerts(spentByCategory: Map<String, Double>, budgets: Map<String, Double>, alreadyNotified: Map<String, Int>): List<BudgetAlert> =
        budgets.filter { it.value > 0 }.mapNotNull { (category, budget) ->
            val spent = spentByCategory[category] ?: 0.0
            val level = when {
                spent >= budget -> 100
                spent >= budget * 0.8 -> 80
                else -> return@mapNotNull null
            }
            if (level <= (alreadyNotified[category] ?: 0)) null else BudgetAlert(category, spent, budget, level)
        }
}
