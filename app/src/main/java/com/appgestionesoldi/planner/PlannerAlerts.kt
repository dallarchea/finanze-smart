package com.appgestionesoldi.planner

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.appgestionesoldi.Account
import com.appgestionesoldi.MainActivity
import com.appgestionesoldi.R
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.SettingsRepository
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.payments.PaymentInbox
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import com.appgestionesoldi.utils.GoalPlanner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.appgestionesoldi.utils.UpcomingPlanner
import com.appgestionesoldi.utils.WeeklySummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/**
 * Avvisi del pianificatore: budget di categoria all'80% e al 100% (una volta per soglia e per ciclo)
 * e spese previste in arrivo (a 30 e a 7 giorni dalla scadenza).
 */
object PlannerAlerts {
    private const val BUDGET_CHANNEL = "avvisi_budget"
    private const val DUE_CHANNEL = "spese_previste"
    private const val WEEKLY_CHANNEL = "riepilogo_settimanale"
    private const val WEEKLY_NOTIFICATION_ID = 7002
    private const val PRICE_CHANNEL = "aumenti_prezzo"
    private const val PRICE_NOTIFICATION_ID = 7003
    private const val PREFS = "planner_alerts"
    private const val BUDGET_NOTIFICATION_ID = 7001
    private val mutex = Mutex()

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<PlannerWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("planner", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    suspend fun checkAll(context: Context) {
        checkBudgets(context)
        checkDueDates(context)
        checkWeekly(context)
        checkPriceChanges(context)
    }

    /** Avvisa degli aumenti di prezzo dei pagamenti ricorrenti, una volta per ciascun nuovo prezzo. */
    suspend fun checkPriceChanges(context: Context, today: LocalDate = LocalDate.now()) = mutex.withLock {
        val app = context.applicationContext
        val transactions = AppDatabase.getDatabase(app).transactionDao().getAllForAccount(Account.MAIN_ID)
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val known = prefs.getStringSet("prices", emptySet())!!
        val fresh = com.appgestionesoldi.utils.PriceChanges.detect(transactions, today).filter { it.key !in known }
        if (fresh.isEmpty()) return@withLock
        prefs.edit().putStringSet("prices", known + fresh.map { it.key }).apply()
        val title = if (fresh.size == 1) "${fresh[0].name} è aumentato" else "${fresh.size} pagamenti sono aumentati"
        val lines = fresh.map { "${it.name}: ${com.appgestionesoldi.ui.formatEuro(it.oldAmount)} → ${com.appgestionesoldi.ui.formatEuro(it.newAmount)} (+${euro(it.yearlyImpact)} l'anno)" }
        notify(app, PRICE_CHANNEL, "Aumenti di prezzo", "Quando un abbonamento o un pagamento ricorrente costa di più",
            PRICE_NOTIFICATION_ID, title, lines)
    }

    /** Riepilogo della settimana: al primo controllo dopo le 9 di lunedì, una volta per settimana. */
    suspend fun checkWeekly(context: Context, now: LocalDateTime = LocalDateTime.now()) = mutex.withLock {
        val app = context.applicationContext
        val monday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (now.isBefore(monday.atTime(9, 0))) return@withLock
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("weekly", null) == monday.toString()) return@withLock

        val db = AppDatabase.getDatabase(app)
        val cycle = FinanceCycle(salaryDay = SettingsRepository(app).settings.first().salaryDay)
        val today = now.toLocalDate()
        val from = minOf(today.minusWeeks(9), cycle.getPeriodStart(-6, today))
        val transactions = db.transactionDao().getFrom(Account.MAIN_ID, from)
        val report = WeeklySummary.build(transactions, today)
        prefs.edit().putString("weekly", monday.toString()).apply()
        if (report == null) return@withLock

        val forecast = UpcomingPlanner.forecast(transactions, cycle, db.savingsGoalDao().getAll(), today).takeIf { it.income > 0 }
        notify(app, WEEKLY_CHANNEL, "Riepilogo settimanale", "Ogni lunedì: quanto hai speso nella settimana e come va il ciclo",
            WEEKLY_NOTIFICATION_ID, report.title, report.lines(forecast?.dailyAllowance, forecast?.daysLeft))
    }

    /** Controlla le soglie di budget nel ciclo in corso e avvisa solo per quelle nuove. */
    suspend fun checkBudgets(context: Context) = mutex.withLock {
        val app = context.applicationContext
        val db = AppDatabase.getDatabase(app)
        val budgets = db.categoryDao().getAllOnce().filter { it.budget > 0 }.associate { it.name to it.budget }
        if (budgets.isEmpty()) return@withLock
        val cycle = FinanceCycle(salaryDay = SettingsRepository(app).settings.first().salaryDay)
        val start = cycle.getPeriodStart(0)
        val spent = db.transactionDao().getAllForAccount(Account.MAIN_ID)
            .filter { t -> t.parsedDate?.let { !it.isBefore(start) && !it.isAfter(cycle.getPeriodEnd(0)) } == true }
            .groupBy { it.category }
            .mapValues { (_, list) -> (-list.sumOf { it.amount }).coerceAtLeast(0.0) }

        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notified = budgets.keys.associateWith { prefs.getInt("budget|$start|$it", 0) }
        val alerts = GoalPlanner.budgetAlerts(spent, budgets, notified).sortedWith(compareByDescending<com.appgestionesoldi.utils.BudgetAlert> { it.level }.thenByDescending { it.spent / it.budget })
        if (alerts.isEmpty()) return@withLock
        prefs.edit().apply { alerts.forEach { putInt("budget|$start|${it.category}", it.level) } }.apply()

        val over = alerts.filter { it.level == 100 }
        val title = when {
            alerts.size == 1 && over.size == 1 -> "Budget ${alerts[0].category} superato"
            alerts.size == 1 -> "Budget ${alerts[0].category} quasi esaurito"
            over.isNotEmpty() -> "${over.size} budget superati"
            else -> "${alerts.size} budget quasi esauriti"
        }
        val lines = alerts.map {
            val left = it.budget - it.spent
            if (it.level == 100) "${it.category}: ${euro(it.spent)} su ${euro(it.budget)} (+${euro(-left)})"
            else "${it.category}: ${euro(it.spent)} su ${euro(it.budget)}, restano ${euro(left)}"
        }
        notify(app, BUDGET_CHANNEL, "Avvisi sui budget", "Quando una categoria arriva all'80% o supera il budget del mese",
            BUDGET_NOTIFICATION_ID, title, lines)
    }

    /** Spese previste che si avvicinano: un avviso a 30 giorni e uno a 7, se non sono ancora coperte. */
    suspend fun checkDueDates(context: Context, today: LocalDate = LocalDate.now()) = mutex.withLock {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        AppDatabase.getDatabase(app).savingsGoalDao().getAll()
            .filter { it.isPlannedExpense && it.dueDate != null }
            .forEach { goal ->
                val plan = GoalPlanner.plan(goal, today)
                val days = plan.daysLeft ?: return@forEach
                val level = when {
                    days < 0 -> return@forEach
                    days <= 7 -> 7
                    days <= GoalPlanner.DUE_SOON_DAYS -> 30
                    else -> return@forEach
                }
                val key = "due|${goal.id}|${goal.dueDate}"
                val previous = prefs.getInt(key, Int.MAX_VALUE)
                if (level >= previous) return@forEach
                prefs.edit().putInt(key, level).apply()
                val text = if (plan.remaining > 0.005) "Mancano ${euro(plan.remaining)} da accantonare" else "Hai già messo da parte tutto: ${euro(goal.target)}"
                notify(app, DUE_CHANNEL, "Spese previste", "Ricorda le spese in arrivo (assicurazione, bollo, regali…)",
                    8000 + goal.id, "${goal.name} tra $days ${if (days == 1L) "giorno" else "giorni"}", listOf(text))
            }
    }

    private fun notify(context: Context, channel: String, channelName: String, channelDescription: String, id: Int, title: String, lines: List<String>) {
        if (!PaymentInbox.canPostNotifications(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(channel) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT).apply { description = channelDescription }
                )
            }
        }
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_payment)
            .setColor(0xFF16A34A.toInt())
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(if (lines.size > 1) style else NotificationCompat.BigTextStyle().bigText(lines.first()))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }
}

class PlannerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        PlannerAlerts.checkAll(applicationContext)
        return Result.success()
    }
}
