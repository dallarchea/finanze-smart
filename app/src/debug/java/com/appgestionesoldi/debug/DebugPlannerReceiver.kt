package com.appgestionesoldi.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.appgestionesoldi.planner.PlannerAlerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Solo nella build debug: esegue subito i controlli del pianificatore (budget, scadenze, riepilogo settimanale).
 * adb shell am broadcast -n com.appgestionesoldi/.debug.DebugPlannerReceiver [--ez resetWeekly true]
 */
class DebugPlannerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getBooleanExtra("resetWeekly", false)) {
            context.getSharedPreferences("planner_alerts", Context.MODE_PRIVATE).edit().remove("weekly").apply()
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { PlannerAlerts.checkAll(context) } finally { pending.finish() }
        }
    }
}
