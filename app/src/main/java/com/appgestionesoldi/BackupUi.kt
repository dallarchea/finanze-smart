package com.appgestionesoldi.ui.dialogs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.data.Backup
import com.appgestionesoldi.data.BackupSummary
import com.appgestionesoldi.ui.components.FlatCard
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Salva tutti i dati in un file (Drive, Download…) e li ripristina, per esempio su un telefono nuovo. */
@Composable
fun BackupSettings(onExport: (Uri) -> Unit, onRestore: (JSONObject, BackupSummary) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    // export e ripristino girano nel ViewModel: l'esito arriva come snackbar anche se questa sezione esce dallo schermo
    var toRestore by remember { mutableStateOf<Pair<JSONObject, BackupSummary>?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) onExport(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching { Backup.read(context, uri) }
                .onSuccess { toRestore = it }
                .onFailure { status = it.message ?: "File non valido" }
        }
    }

    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Salva movimenti, categorie, budget e obiettivi in un file: tienilo su Drive per non perdere nulla se cambi telefono.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportLauncher.launch(Backup.suggestedFileName()) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Salva backup")
                }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Restore, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ripristina")
                }
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }

    toRestore?.let { (root, s) ->
        AlertDialog(
            onDismissRequest = { toRestore = null },
            title = { Text("Ripristinare il backup?") },
            text = {
                Text(
                    "Backup del ${s.createdAt}: ${s.transactions} movimenti, ${s.categories} categorie, ${s.goals} obiettivi.\n\n" +
                        "Tutti i dati attuali verranno sostituiti. Se vuoi tenerli, salva prima un backup.\n\n" +
                        "Se poi un estratto conto non si importa bene, usa \"Dimentica i formati degli estratti conto\"."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        toRestore = null
                        onRestore(root, s)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                ) { Text("Sostituisci i dati") }
            },
            dismissButton = { TextButton(onClick = { toRestore = null }) { Text("Annulla") } }
        )
    }
}
