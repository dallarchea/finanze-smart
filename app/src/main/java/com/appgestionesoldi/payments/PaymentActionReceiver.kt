package com.appgestionesoldi.payments

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Pulsanti "Registra" / "Ignora" della notifica. */
class PaymentActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, -1).takeIf { it >= 0 } ?: return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_CONFIRM -> PaymentInbox.confirm(context.applicationContext, id)
                    ACTION_DISMISS -> PaymentInbox.dismiss(context.applicationContext, id)
                }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_CONFIRM = "com.appgestionesoldi.payments.CONFIRM"
        const val ACTION_DISMISS = "com.appgestionesoldi.payments.DISMISS"
        const val EXTRA_ID = "pending_id"
    }
}
