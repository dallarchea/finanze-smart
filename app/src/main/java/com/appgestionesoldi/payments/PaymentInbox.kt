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
import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.SettingsRepository
import com.appgestionesoldi.data.TransferLinker
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.PendingPayment
import com.appgestionesoldi.data.database.learn
import com.appgestionesoldi.data.database.resolve
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.utils.AccountMatcher
import com.appgestionesoldi.utils.Categorizer
import com.appgestionesoldi.utils.DetectedPayment
import com.appgestionesoldi.utils.MovementSearch
import com.appgestionesoldi.utils.PaymentDedup
import com.appgestionesoldi.utils.PaymentNotificationParser
import com.appgestionesoldi.utils.SpendingHabits
import com.appgestionesoldi.widget.FinanceWidgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Gestisce i pagamenti rilevati dalle notifiche: li mette "in attesa" e chiede conferma,
 * oppure, per gli esercenti abituali, li registra subito con "Annulla" nella notifica.
 */
object PaymentInbox {
    private const val CHANNEL_ID = "pagamenti_rilevati"
    private const val AUTO_CHANNEL_ID = "pagamenti_registrati"
    /** Stesso pagamento notificato da wallet e banca: lo consideriamo uno solo. */
    private const val DUPLICATE_WINDOW_MS = 15 * 60 * 1000L

    /**
     * Banca e wallet notificano lo stesso pagamento nello stesso istante: senza questo
     * lucchetto i due controlli dei doppioni girano in parallelo e nessuno vede l'altro.
     */
    private val detectLock = Mutex()

    suspend fun onDetected(context: Context, detected: DetectedPayment, now: Long = System.currentTimeMillis()) =
        detectLock.withLock { handleDetected(context, detected, now) }

    private suspend fun handleDetected(context: Context, raw: DetectedPayment, now: Long) {
        val db = AppDatabase.getDatabase(context)
        val pendingDao = db.pendingPaymentDao()
        val aliases = db.merchantAliasDao()

        // Nome ricordato: "PLANET PI" della banca diventa "PLANET PIZZA"
        val known = aliases.resolve(raw.merchant)
        if (known != raw.merchant.trim()) PaymentDebugLog.log(context, "  nome ricordato: '${raw.merchant}' → '$known'")
        val detected = raw.copy(merchant = known)

        // Il conto è quello della carta nominata nella notifica, altrimenti il principale
        val accounts = db.accountDao().getAll()
        val cardAccount = AccountMatcher.cardAccountForDigits(detected.cardDigits, accounts)
        val accountId = cardAccount ?: Account.MAIN_ID
        // Banca e wallet possono nominare carte diverse (o nessuna): il doppione si cerca anche fra i conti
        val searchIds = if (cardAccount == null) accounts.map { it.id }.toSet() + Account.MAIN_ID
        else setOf(cardAccount, Account.MAIN_ID)

        val recentPending = pendingDao.createdSince(now - DUPLICATE_WINDOW_MS)
        val samePending = recentPending.firstOrNull {
            abs(it.amount - detected.amount) < 0.005 && AccountMatcher.canMergePending(cardAccount, it.accountId, it.cardDigits)
        }
        if (samePending != null) {
            // La banca tronca il nome, il wallet no: teniamo il più completo e lo ricordiamo
            val betterName = PaymentDedup.moreComplete(samePending.merchant, detected.merchant)
            // il gemello senza carta riconosciuta prende conto e carta della notifica che la nomina
            val adoptCard = cardAccount != null && samePending.cardDigits == null
            val newAccount = if (adoptCard) cardAccount!! else samePending.accountId
            if (betterName != null || adoptCard) {
                val name = betterName ?: samePending.merchant
                if (betterName != null) aliases.learn(samePending.merchant, betterName)
                val updated = samePending.copy(
                    merchant = name,
                    suggestedCategory = if (betterName != null) categorize(db, name, detected.amount) else samePending.suggestedCategory,
                    accountId = newAccount,
                    cardDigits = if (adoptCard) detected.cardDigits else samePending.cardDigits
                )
                pendingDao.update(updated)
                PaymentDebugLog.log(context, "  unito a #${updated.id}: nome '${updated.merchant}', categoria=${updated.suggestedCategory}, conto=${updated.accountId}")
                showPrompt(context, updated, note = null)
                FinanceWidgets.refresh(context)
            } else {
                PaymentDebugLog.log(context, "  saltato: già in attesa #${samePending.id} con lo stesso importo (ultimi 15 min)")
            }
            return
        }

        val today = LocalDate.now()
        val recentConfirmed = searchIds.flatMap { db.transactionDao().getBySourceBetween(it, Transaction.SOURCE_WALLET, today, today) }
        val sameConfirmed = recentConfirmed.firstOrNull {
            abs(MovementSearch.totalAmount(it) - detected.amount) < 0.005 && PaymentDedup.sameMerchant(it.description, detected.merchant)
        }
        if (sameConfirmed != null) {
            // già registrato (anche in automatico): se ora abbiamo il nome intero, lo aggiorniamo
            val betterName = PaymentDedup.moreComplete(sameConfirmed.description, detected.merchant)
            val newAccount = cardAccount ?: sameConfirmed.accountId
            if (betterName != null || newAccount != sameConfirmed.accountId) {
                if (betterName != null) aliases.learn(sameConfirmed.description, betterName)
                db.transactionDao().update(sameConfirmed.copy(
                    description = betterName ?: sameConfirmed.description, accountId = newAccount,
                    // il gemello che nomina la carta dice che è un pagamento con carta
                    isCardPayment = sameConfirmed.isCardPayment || PaymentNotificationParser.isCardPayment(detected.sourceApp, detected.cardDigits)
                ))
                PaymentDebugLog.log(context, "  già registrato #${sameConfirmed.id}: nome '${betterName ?: sameConfirmed.description}', conto=$newAccount")
                if (newAccount != sameConfirmed.accountId) TransferLinker.relinkWithRules(db, setOf(sameConfirmed.id))
            } else {
                PaymentDebugLog.log(context, "  saltato: già registrato oggi")
            }
            return
        }

        val category = categorize(db, detected.merchant, detected.amount)
        val history = db.transactionDao().getFrom(accountId, today.minusDays(365))
        val unusual = SpendingHabits.unusualReason(detected.merchant, category, detected.amount, history, today)
        val autoEnabled = SettingsRepository(context).settings.first().autoRegisterHabitual

        // Esercente abituale e importo normale: si registra senza chiedere
        if (autoEnabled && !detected.isIncome && unusual == null && SpendingHabits.isHabitual(detected.merchant, history, today)) {
            val isCard = PaymentNotificationParser.isCardPayment(detected.sourceApp, detected.cardDigits)
            val id = db.transactionDao().insert(newTransaction(detected.amount, detected.merchant, category, now, accountId, isCard)).toInt()
            PaymentDebugLog.log(context, "  registrato in automatico #$id categoria=$category (esercente abituale)")
            TransferLinker.relinkWithRules(db, setOf(id))
            showAutoRegistered(context, id, detected.amount, detected.merchant, category)
            afterChange(context)
            return
        }

        val pending = PendingPayment(
            amount = detected.amount,
            merchant = detected.merchant,
            suggestedCategory = category,
            sourceApp = detected.sourceApp,
            createdAt = now,
            accountId = accountId,
            cardDigits = if (cardAccount != null) detected.cardDigits else null
        )
        val id = pendingDao.insert(pending).toInt()
        PaymentDebugLog.log(context, "  in attesa #$id categoria=$category, notifica permessa=${canPostNotifications(context)}" +
            (unusual?.let { ", insolito: $it" } ?: ""))
        showPrompt(context, pending.copy(id = id), note = unusual)
        FinanceWidgets.refresh(context)
    }

    private suspend fun categorize(db: AppDatabase, merchant: String, amount: Double) = Categorizer.categorize(
        merchant, amount, null,
        db.categoryRuleDao().getAll(),
        db.categoryDao().getAllOnce().map { it.name }
    )

    private fun newTransaction(
        amount: Double, merchant: String, category: String, createdAt: Long, accountId: Int, isCardPayment: Boolean,
    ): Transaction {
        val date = Instant.ofEpochMilli(createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
        return Transaction(
            date = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
            amount = amount,
            description = merchant,
            category = category,
            parsedDate = date,
            source = Transaction.SOURCE_WALLET,
            accountId = accountId,
            isCardPayment = isCardPayment
        )
    }

    private suspend fun afterChange(context: Context) {
        FinanceWidgets.refresh(context)
        com.appgestionesoldi.planner.PlannerAlerts.checkBudgets(context)
    }

    /** [accountId]: il conto scelto nella scheda; senza, quello rilevato dalla notifica. */
    suspend fun confirm(context: Context, id: Int, category: String? = null, accountId: Int? = null) {
        val db = AppDatabase.getDatabase(context)
        val pending = db.pendingPaymentDao().get(id) ?: return cancelPrompt(context, id)
        val newId = db.transactionDao().insert(
            newTransaction(
                pending.amount, pending.merchant, category ?: pending.suggestedCategory, pending.createdAt, accountId ?: pending.accountId,
                isCardPayment = PaymentNotificationParser.isCardPayment(pending.sourceApp, pending.cardDigits)
            )
        ).toInt()
        db.pendingPaymentDao().delete(id)
        TransferLinker.relinkWithRules(db, setOf(newId))
        PaymentDebugLog.log(context, "  confermato #$id")
        cancelPrompt(context, id)
        afterChange(context)
    }

    suspend fun dismiss(context: Context, id: Int) {
        AppDatabase.getDatabase(context).pendingPaymentDao().delete(id)
        PaymentDebugLog.log(context, "  ignorato #$id")
        cancelPrompt(context, id)
        FinanceWidgets.refresh(context)
    }

    /** "Annulla" sulla notifica di un pagamento registrato in automatico. */
    suspend fun undoAuto(context: Context, transactionId: Int) {
        val dao = AppDatabase.getDatabase(context).transactionDao()
        dao.get(transactionId)?.let { dao.delete(it) }
        PaymentDebugLog.log(context, "  annullato #$transactionId (registrato in automatico)")
        NotificationManagerCompat.from(context).cancel(autoTag(transactionId), transactionId)
        afterChange(context)
    }

    fun canPostNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context, requestCode: Int) = PendingIntent.getActivity(
        context, requestCode,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(context: Context, kind: String, requestCode: Int, extra: String, id: Int) = PendingIntent.getBroadcast(
        context, requestCode,
        Intent(context, PaymentActionReceiver::class.java).setAction(kind).putExtra(extra, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun showPrompt(context: Context, p: PendingPayment, note: String?) {
        if (!canPostNotifications(context)) return // resta comunque nella card "Da confermare" dell'app
        ensureChannels(context)
        val title = if (p.amount > 0) "Registrare entrata di ${formatEuro(p.amount)}?" else "Registrare ${formatEuro(p.amount)}?"
        val text = "${p.merchant} · ${p.suggestedCategory}"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_payment)
            .setColor(0xFF16A34A.toInt())
            .setContentTitle(if (note != null) "Spesa insolita: ${formatEuro(p.amount)}" else title)
            .setContentText(text)
            .apply { if (note != null) setStyle(NotificationCompat.BigTextStyle().bigText("$text\n$note. Registrarla?")) }
            .setSubText(PaymentNotificationParser.displaySourceApp(p.sourceApp))
            .setContentIntent(openApp(context, p.id))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(0, "Registra", action(context, PaymentActionReceiver.ACTION_CONFIRM, p.id * 2, PaymentActionReceiver.EXTRA_ID, p.id))
            .addAction(0, "Ignora", action(context, PaymentActionReceiver.ACTION_DISMISS, p.id * 2 + 1, PaymentActionReceiver.EXTRA_ID, p.id))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(tag(p.id), p.id, notification)
        } catch (_: SecurityException) {
            // permesso revocato nel frattempo: il pagamento resta nell'app
        }
    }

    private fun showAutoRegistered(context: Context, transactionId: Int, amount: Double, merchant: String, category: String) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, AUTO_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_payment)
            .setColor(0xFF16A34A.toInt())
            .setContentTitle("Registrato ${formatEuro(amount)}")
            .setContentText("$merchant · $category")
            .setContentIntent(openApp(context, 100_000 + transactionId))
            .setAutoCancel(true)
            .addAction(0, "Annulla", action(context, PaymentActionReceiver.ACTION_UNDO_AUTO, 200_000 + transactionId, PaymentActionReceiver.EXTRA_TRANSACTION_ID, transactionId))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(autoTag(transactionId), transactionId, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun cancelPrompt(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(tag(id), id)
    }

    private fun tag(id: Int) = "pending-$id"
    private fun autoTag(id: Int) = "auto-$id"

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pagamenti rilevati", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Chiede se registrare i pagamenti fatti con wallet o carta"
                }
            )
        }
        if (manager.getNotificationChannel(AUTO_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(AUTO_CHANNEL_ID, "Pagamenti registrati in automatico", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Pagamenti agli esercenti abituali, registrati senza chiedere (con Annulla)"
                }
            )
        }
    }
}
