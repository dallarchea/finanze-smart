package com.appgestionesoldi.payments

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.appgestionesoldi.Account
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.data.database.PendingPayment
import com.appgestionesoldi.ui.components.CategoryAvatar
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.ui.formatSignedEuro
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.utils.ListenerStatus
import com.appgestionesoldi.utils.PaymentNotificationParser
import kotlinx.coroutines.delay

/** Stato dell'accesso alle notifiche, aggiornato ogni volta che si torna nell'app. */
@Composable
fun rememberPaymentDetectionEnabled(): Boolean {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(PaymentListenerService.isEnabled(context)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = PaymentListenerService.isEnabled(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return enabled
}

/**
 * True se l'accesso alle notifiche è concesso ma il servizio non è collegato (il telefono lo ha fermato).
 * Al ritorno nell'app prova a ricollegarlo e ricontrolla dopo qualche secondo.
 */
@Composable
fun rememberPaymentDetectionStalled(): Boolean {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var stalled by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                PaymentListenerService.ensureConnected(context)
                check++
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(check) {
        delay(4_000) // dà tempo ad Android di ricollegare il servizio
        stalled = PaymentListenerService.status(context) == ListenerStatus.STALLED
    }
    return stalled
}

/** Avviso: il permesso c'è, ma il telefono ha fermato il servizio e i pagamenti non vengono registrati. */
@Composable
fun PaymentStalledCard() {
    val context = LocalContext.current
    FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.padding(16.dp)) {
            Text("Rilevamento pagamenti fermo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                "Il telefono ha fermato il servizio che legge le notifiche, quindi i pagamenti non vengono registrati. " +
                    "Su Xiaomi attiva \"Avvio automatico\", imposta il risparmio batteria su \"Nessuna restrizione\" " +
                    "e blocca l'app nelle app recenti.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(top = 6.dp)
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("Impostazioni app") }
                Button(onClick = { PaymentListenerService.ensureConnected(context) }) { Text("Riattiva") }
            }
        }
    }
}

/** Chiede il permesso per le notifiche (Android 13+) e apre la schermata di sistema per l'accesso alle notifiche. */
@Composable
fun rememberOpenPaymentDetectionSettings(): () -> Unit {
    val context = LocalContext.current
    val openSystemSettings = {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { openSystemSettings() }
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !PaymentInbox.canPostNotifications(context)) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openSystemSettings()
        }
    }
}

@Composable
fun PaymentTipCard(onEnable: () -> Unit, onDismiss: () -> Unit) {
    FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Contactless, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.width(12.dp))
                Text("Registra i pagamenti in automatico", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.padding(top = 6.dp))
            Text(
                "Quando paghi con Google Wallet, Samsung Wallet o l'app della banca, o ti arriva un accredito come lo stipendio, ti chiediamo se registrarlo. Nessun dato lascia il telefono.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Non ora") }
                Button(onClick = onEnable) { Text("Attiva") }
            }
        }
    }
}

@Composable
fun PendingPaymentCard(
    payment: PendingPayment,
    categories: List<Category>,
    accounts: List<Account>,
    onConfirm: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var category by remember(payment.id) { mutableStateOf(payment.suggestedCategory) }
    var menuOpen by remember { mutableStateOf(false) }
    var accountId by remember(payment.id) { mutableStateOf(payment.accountId) }
    var accountMenuOpen by remember { mutableStateOf(false) }

    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryAvatar(category)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(payment.merchant, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Da ${PaymentNotificationParser.displaySourceApp(payment.sourceApp)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    formatSignedEuro(payment.amount),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (payment.amount > 0) AppTheme.finance.income else MaterialTheme.colorScheme.onSurface
                )
            }
            if (accounts.size > 1) {
                Box(Modifier.padding(top = 8.dp)) {
                    AssistChip(
                        onClick = { accountMenuOpen = true },
                        label = { Text(accounts.firstOrNull { it.id == accountId }?.displayName ?: "Conto") },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = "Cambia conto", modifier = Modifier.size(18.dp)) }
                    )
                    DropdownMenu(expanded = accountMenuOpen, onDismissRequest = { accountMenuOpen = false }) {
                        accounts.forEach { a ->
                            DropdownMenuItem(text = { Text(a.displayName) }, onClick = { accountId = a.id; accountMenuOpen = false })
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    AssistChip(
                        onClick = { menuOpen = true },
                        label = { Text(category) },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = "Cambia categoria", modifier = Modifier.size(18.dp)) }
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        // un'entrata può essere anche un giroconto o un rientro dai risparmi
                        categories.filter { payment.amount > 0 || it.name != Categories.INCOME }.forEach { c ->
                            DropdownMenuItem(text = { Text(c.name) }, onClick = { category = c.name; menuOpen = false })
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("Ignora") }
                Button(onClick = { onConfirm(category, accountId) }) { Text("Registra") }
            }
        }
    }
}

@Composable
fun PaymentDetectionSettings(enabled: Boolean, onOpenSettings: () -> Unit) {
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (enabled) Icons.Default.CheckCircle else Icons.Default.Contactless,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (enabled) "Rilevamento pagamenti attivo" else "Rilevamento pagamenti disattivato",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                "L'app legge solo le notifiche di Google Wallet, Samsung Wallet e dell'app della banca (pagamenti e accrediti, come lo stipendio) e ti chiede sempre conferma prima di registrare. " +
                    "Per attivarlo concedi l'\"Accesso alle notifiche\" a Finanze Smart.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 12.dp)) {
                Text(if (enabled) "Gestisci accesso" else "Attiva")
            }
        }
    }
}
