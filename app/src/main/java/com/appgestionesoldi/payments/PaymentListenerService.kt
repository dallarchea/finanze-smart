package com.appgestionesoldi.payments

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.appgestionesoldi.BuildConfig
import com.appgestionesoldi.utils.PaymentNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Riceve le notifiche del telefono (serve l'"Accesso alle notifiche" concesso
 * dall'utente) e considera solo quelle di wallet e app bancarie supportate.
 */
class PaymentListenerService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        if (!PaymentNotificationParser.isSupported(sbn.packageName, allowDebug = BuildConfig.DEBUG)) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()

        val detected = PaymentNotificationParser.parse(sbn.packageName, title, text, allowDebug = BuildConfig.DEBUG)
        PaymentDebugLog.log(
            applicationContext,
            "NOTIFICA ${sbn.packageName} canale=${n.channelId} titolo=\"$title\" testo=\"$text\" -> " +
                (detected?.let { "pagamento ${it.amount} € '${it.merchant}'" } ?: "nessun pagamento riconosciuto")
        )
        if (detected == null) return
        scope.launch { PaymentInbox.onDetected(applicationContext, detected) }
    }

    override fun onListenerConnected() {
        PaymentDebugLog.log(applicationContext, "listener collegato")
    }

    override fun onListenerDisconnected() {
        PaymentDebugLog.log(applicationContext, "listener scollegato")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** True se l'utente ha concesso all'app l'accesso alle notifiche. */
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, PaymentListenerService::class.java)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
