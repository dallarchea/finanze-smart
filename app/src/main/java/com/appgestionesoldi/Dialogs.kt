package com.appgestionesoldi.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.database.Category

@Composable
fun SettingsDialog(
    currentCycle: FinanceCycle,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSaveCycle: (FinanceCycle) -> Unit,
    onDeleteAll: () -> Unit,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit
) {
    var salaryDay by remember { mutableStateOf(currentCycle.salaryDay.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impostazioni Finanziarie") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Giorno accredito stipendio (1-31):", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(value = salaryDay, onValueChange = { salaryDay = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Il Budget viene calcolato in automatico in base alle Entrate caricate nel periodo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Button(onClick = onDeleteAll, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                            Text("Elimina tutte le transazioni")
                        }
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    CategoryManager(categories = categories, onAddCategory = onAddCategory, onDeleteCategory = onDeleteCategory, onUpdateCategoryBudget = onUpdateCategoryBudget)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val day = salaryDay.toIntOrNull()?.coerceIn(1, 31) ?: currentCycle.salaryDay
                onSaveCycle(currentCycle.copy(salaryDay = day))
            }) { Text("Salva") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

@Composable
fun CategoryManager(
    categories: List<Category>,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit
) {
    var newCategoryName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Gestione Categorie", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = newCategoryName, onValueChange = { newCategoryName = it }, label = { Text("Nuova categoria") }, modifier = Modifier.weight(1f))
            IconButton(onClick = { onAddCategory(newCategoryName); newCategoryName = "" }) { Icon(Icons.Default.AddCircle, contentDescription = "Aggiungi Categoria") }
        }
        Text("Categorie esistenti:", style = MaterialTheme.typography.labelMedium)
        Box(modifier = Modifier.heightIn(max = 200.dp)) {
            LazyColumn {
                items(categories) { category ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(category.name, modifier = Modifier.weight(1f))
                        if (category.name != "Entrate") {
                            var budget by remember { mutableStateOf(if (category.budget > 0) category.budget.toString() else "") }
                            OutlinedTextField(value = budget, onValueChange = { budget = it; onUpdateCategoryBudget(category, it.toDoubleOrNull() ?: 0.0) }, label = { Text("Budget €") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(100.dp).padding(horizontal = 8.dp))
                        }
                        IconButton(onClick = { onDeleteCategory(category) }) { Icon(Icons.Default.Delete, contentDescription = "Elimina ${category.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
fun CsvMappingDialog(
    headers: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var dateSelection by remember { mutableStateOf(headers.firstOrNull() ?: "") }
    var amountSelection by remember { mutableStateOf(headers.getOrNull(1) ?: "") }
    var descSelection by remember { mutableStateOf(headers.getOrNull(2) ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mappatura Colonne Banca") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Associa i campi della tua banca ai nostri:")
                Spacer(modifier = Modifier.padding(4.dp))
                MappingDropdown(label = "Colonna Data", options = headers, selected = dateSelection) { dateSelection = it }
                MappingDropdown(label = "Colonna Importo", options = headers, selected = amountSelection) { amountSelection = it }
                MappingDropdown(label = "Colonna Descrizione", options = headers, selected = descSelection) { descSelection = it }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(dateSelection, amountSelection, descSelection) }) { Text("Importa Dati") } },
        dismissButton = { Button(onClick = onDismiss) { Text("Annulla") } }
    )
}

@Composable
fun MappingDropdown(label: String, options: List<String>, selected: String, onSelectionChanged: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Card(modifier = Modifier.fillMaxWidth().clickable { expanded = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(selected.ifEmpty { "Seleziona..." })
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { onSelectionChanged(option); expanded = false })
                }
            }
        }
    }
}