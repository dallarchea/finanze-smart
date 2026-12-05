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
        val extra = if (intent.action == ACTION_UNDO_AUTO) EXTRA_TRANSACTION_ID else EXTRA_ID
        val id = intent.getIntExtra(extra, -1).takeIf { it >= 0 } ?: return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_CONFIRM -> PaymentInbox.confirm(context.applicationContext, id)
                    ACTION_DISMISS -> PaymentInbox.dismiss(context.applicationContext, id)
                    ACTION_UNDO_AUTO -> PaymentInbox.undoAuto(context.applicationContext, id)
                }
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_CONFIRM = "com.appgestionesoldi.payments.CONFIRM"
        const val ACTION_DISMISS = "com.appgestionesoldi.payments.DISMISS"
        const val ACTION_UNDO_AUTO = "com.appgestionesoldi.payments.UNDO_AUTO"
        const val EXTRA_ID = "pending_id"
        const val EXTRA_TRANSACTION_ID = "transaction_id"
    }
}
