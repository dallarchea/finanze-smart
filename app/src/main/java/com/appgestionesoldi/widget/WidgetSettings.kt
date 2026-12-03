package com.appgestionesoldi.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.ui.components.FlatCard

private data class HomeWidget(val name: String, val size: String, val description: String, val receiver: Class<*>)

private val homeWidgets = listOf(
    HomeWidget("Disponibile", "Piccolo · 2×1", "Quanto ti resta nel ciclo", BalanceWidgetReceiver::class.java),
    HomeWidget("Riepilogo", "Medio · 4×2", "Disponibile, entrate, uscite e +", SummaryWidgetReceiver::class.java),
    HomeWidget("Panoramica", "Grande · 4×4", "Con categorie e ultimi movimenti", DetailWidgetReceiver::class.java),
)

/** Chiede al launcher di aggiungere il widget alla Home (Android 8+, se il launcher lo supporta). */
private fun pinWidget(context: Context, receiver: Class<*>): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    return manager.requestPinAppWidget(ComponentName(context, receiver), null, null)
}

@Composable
fun HomeWidgetsSettings() {
    val context = LocalContext.current
    val supported = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (supported) "Aggiungi un widget alla schermata Home, oppure tieni premuto sulla Home e scegli Widget › Finanze Smart."
                else "Tieni premuto sulla schermata Home e scegli Widget › Finanze Smart.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            homeWidgets.forEach { w ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(w.name, style = MaterialTheme.typography.titleSmall)
                        Text("${w.size} — ${w.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (supported) {
                        OutlinedButton(onClick = { pinWidget(context, w.receiver) }) { Text("Aggiungi") }
                    }
                }
            }
        }
    }
}
