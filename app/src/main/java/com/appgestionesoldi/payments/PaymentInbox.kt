package com.appgestionesoldi.payments

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.appgestionesoldi.MainActivity
import com.appgestionesoldi.R
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.PendingPayment
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.utils.Categorizer
import com.appgestionesoldi.utils.DetectedPayment
import com.appgestionesoldi.utils.PaymentDedup
import com.appgestionesoldi.widget.FinanceWidgets
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/**
 * Gestisce i pagamenti rilevati dalle notifiche: li mette "in attesa",
 * chiede conferma all'utente e li registra solo se lui lo vuole.
 */
object PaymentInbox {
    private const val CHANNEL_ID = "pagamenti_rilevati"
    /** Stesso pagamento notificato da wallet e banca: lo consideriamo uno solo. */
    private const val DUPLICATE_WINDOW_MS = 15 * 60 * 1000L

    /**
     * Banca e wallet notificano lo stesso pagamento nello stesso istante: senza questo
     * lucchetto i due controlli dei doppioni girano in parallelo e nessuno vede l'altro.
     */
    private val detectLock = Mutex()

    suspend fun onDetected(context: Context, detected: DetectedPayment, now: Long = System.currentTimeMillis()) =
        detectLock.withLock { handleDetected(context, detected, now) }

    private suspend fun handleDetected(context: Context, detected: DetectedPayment, now: Long) {
        val db = AppDatabase.getDatabase(context)
        val pendingDao = db.pendingPaymentDao()

        val recentPending = pendingDao.createdSince(now - DUPLICATE_WINDOW_MS)
        val samePending = recentPending.firstOrNull { abs(it.amount - detected.amount) < 0.005 }
        if (samePending != null) {
            // La banca tronca il nome ("PLANET PI"), il wallet no ("PLANET PIZZA"): teniamo il più completo.
            val betterName = PaymentDedup.moreComplete(samePending.merchant, detected.merchant)
            if (betterName != null) {
                val updated = samePending.copy(merchant = betterName, suggestedCategory = categorize(db, betterName, detected.amount))
                pendingDao.update(updated)
                PaymentDebugLog.log(context, "  unito a #${updated.id}: nome '${updated.merchant}', categoria=${updated.suggestedCategory}")
                showPrompt(context, updated)
                FinanceWidgets.refresh(context)
            } else {
                PaymentDebugLog.log(context, "  saltato: già in attesa #${samePending.id} con lo stesso importo (ultimi 15 min)")
            }
            return
        }
        val today = LocalDate.now()
        val recentConfirmed = db.transactionDao().getBySourceBetween(Transaction.SOURCE_WALLET, today, today)
        if (recentConfirmed.any { abs(it.amount - detected.amount) < 0.005 && PaymentDedup.sameMerchant(it.description, detected.merchant) }) {
            PaymentDebugLog.log(context, "  saltato: già registrato oggi")
            return
        }

        val category = categorize(db, detected.merchant, detected.amount)
        val pending = PendingPayment(
            amount = detected.amount,
            merchant = detected.merchant,
            suggestedCategory = category,
            sourceApp = detected.sourceApp,
            createdAt = now
        )
        val id = pendingDao.insert(pending).toInt()
        PaymentDebugLog.log(context, "  in attesa #$id categoria=$category, notifica permessa=${canPostNotifications(context)}")
        showPrompt(context, pending.copy(id = id))
        FinanceWidgets.refresh(context)
    }

    private suspend fun categorize(db: AppDatabase, merchant: String, amount: Double) = Categorizer.categorize(
        merchant, amount, null,
        db.categoryRuleDao().getAll(),
        db.categoryDao().getAllOnce().map { it.name }
    )

    suspend fun confirm(context: Context, id: Int, category: String? = null) {
        val db = AppDatabase.getDatabase(context)
        val pending = db.pendingPaymentDao().get(id) ?: return cancelPrompt(context, id)
        val date = java.time.Instant.ofEpochMilli(pending.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        db.transactionDao().insert(
            Transaction(
                date = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                amount = pending.amount,
                description = pending.merchant,
                category = category ?: pending.suggestedCategory,
                parsedDate = date,
                source = Transaction.SOURCE_WALLET
            )
        )
        db.pendingPaymentDao().delete(id)
        PaymentDebugLog.log(context, "  confermato #$id")
        cancelPrompt(context, id)
        FinanceWidgets.refresh(context)
        com.appgestionesoldi.planner.PlannerAlerts.checkBudgets(context)
    }

    suspend fun dismiss(context: Context, id: Int) {
        AppDatabase.getDatabase(context).pendingPaymentDao().delete(id)
        PaymentDebugLog.log(context, "  ignorato #$id")
        cancelPrompt(context, id)
        FinanceWidgets.refresh(context)
    }

    fun canPostNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun showPrompt(context: Context, p: PendingPayment) {
        if (!canPostNotifications(context)) return // resta comunque nella card "Da confermare" dell'app
        ensureChannel(context)

        val open = PendingIntent.getActivity(
            context, p.id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun action(kind: String, requestOffset: Int) = PendingIntent.getBroadcast(
            context, p.id * 2 + requestOffset,
            Intent(context, PaymentActionReceiver::class.java).setAction(kind).putExtra(PaymentActionReceiver.EXTRA_ID, p.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_payment)
            .setColor(0xFF16A34A.toInt())
            .setContentTitle(if (p.amount > 0) "Registrare entrata di ${formatEuro(p.amount)}?" else "Registrare ${formatEuro(p.amount)}?")
            .setContentText("${p.merchant} · ${p.suggestedCategory}")
            .setSubText(p.sourceApp)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(0, "Registra", action(PaymentActionReceiver.ACTION_CONFIRM, 0))
            .addAction(0, "Ignora", action(PaymentActionReceiver.ACTION_DISMISS, 1))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(tag(p.id), p.id, notification)
        } catch (_: SecurityException) {
            // permesso revocato nel frattempo: il pagamento resta nell'app
        }
    }

    private fun cancelPrompt(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(tag(id), id)
    }

    private fun tag(id: Int) = "pending-$id"

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pagamenti rilevati", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Chiede se registrare i pagamenti fatti con wallet o carta"
                }
            )
        }
    }
}
