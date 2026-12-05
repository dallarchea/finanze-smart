package com.appgestionesoldi.payments

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Su alcuni telefoni (Xiaomi/HyperOS) il sistema uccide l'app e non ricollega più il servizio che legge le
 * notifiche, anche con il permesso concesso: i pagamenti restano non registrati finché non si riapre l'app.
 * Questo controllo gira ogni 15 minuti (il minimo di Android) e, se il servizio è fermo, ne chiede il ricollegamento.
 */
object ListenerWatchdog {
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ListenerWatchdogWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("listener-watchdog", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class ListenerWatchdogWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        PaymentListenerService.ensureConnected(applicationContext)
        return Result.success()
    }
}
