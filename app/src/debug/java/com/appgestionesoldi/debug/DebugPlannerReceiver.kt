package com.appgestionesoldi.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.planner.PlannerAlerts
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Solo nella build debug: esegue subito i controlli del pianificatore (budget, scadenze, riepilogo settimanale).
 * adb shell am broadcast -n com.appgestionesoldi/.debug.DebugPlannerReceiver [--ez resetWeekly true]
 * [--ez loadDemoData true]: SOSTITUISCE tutti i dati con un anno inventato (screenshot)
 * [--ez seedPriceDemo true | --ez clearPriceDemo true]: abbonamento finto "DEMO STREAMING" che aumenta, per provare gli avvisi
 */
class DebugPlannerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getBooleanExtra("resetWeekly", false)) {
            context.getSharedPreferences("planner_alerts", Context.MODE_PRIVATE).edit().remove("weekly").apply()
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.getDatabase(context).transactionDao()
                val demo = dao.getAll().filter { it.description == DEMO }
                if (intent.getBooleanExtra("loadDemoData", false)) { DemoData.load(context); return@launch }
                if (intent.getBooleanExtra("clearPriceDemo", false)) demo.forEach { dao.delete(it) }
                if (intent.getBooleanExtra("seedPriceDemo", false) && demo.isEmpty()) {
                    val today = LocalDate.now()
                    dao.insertAll((12 downTo 0).map { m ->
                        val d = today.minusMonths(m.toLong()).withDayOfMonth(1)
                        Transaction(date = d.toString(), amount = if (m <= 1) -13.99 else -12.99, description = DEMO, category = "Abbonamenti", parsedDate = d)
                    })
                }
                if (!intent.getBooleanExtra("clearPriceDemo", false)) PlannerAlerts.checkAll(context)
            } finally { pending.finish() }
        }
    }

    private companion object { const val DEMO = "DEMO STREAMING" }
}
