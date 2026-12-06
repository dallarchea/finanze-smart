package com.appgestionesoldi.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.payments.PaymentDetectionSettings
import com.appgestionesoldi.widget.HomeWidgetsSettings
import com.appgestionesoldi.payments.rememberOpenPaymentDetectionSettings
import com.appgestionesoldi.payments.rememberPaymentDetectionEnabled
import com.appgestionesoldi.ui.components.CategoryAvatar
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.theme.ThemeMode
import com.appgestionesoldi.utils.BudgetSuggestion
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.appgestionesoldi.utils.ColumnMapping
import com.appgestionesoldi.utils.StatementTable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------
// Impostazioni (schermata intera)
// ---------------------------------------------------------------------------

@Composable
fun SettingsScreen(
    salaryDay: Int,
    themeMode: ThemeMode,
    categories: List<Category>,
    onSalaryDayChange: (Int) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDeleteAll: () -> Unit,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit,
    budgetSuggestions: List<BudgetSuggestion> = emptyList(),
    onApplyBudgets: (List<BudgetSuggestion>) -> Unit = {},
    onExport: (android.net.Uri) -> Unit = {},
    onRestoreBackup: (org.json.JSONObject, com.appgestionesoldi.data.BackupSummary) -> Unit = { _, _ -> },
    appLock: Boolean = false,
    onAppLockChange: (Boolean) -> Unit = {},
    autoRegisterHabitual: Boolean = true,
    onAutoRegisterHabitualChange: (Boolean) -> Unit = {},
    onExportCsv: (android.net.Uri) -> Unit = {},
    onForgetFormats: () -> Unit = {},
) {
    val csvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) onExportCsv(uri) }
    var showSuggestions by remember { mutableStateOf(false) }
    var salaryText by remember(salaryDay) { mutableStateOf(salaryDay.toString()) }
    var newCategory by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader("Aspetto") }
        item { ThemeSelector(themeMode, onThemeModeChange) }

        item { SectionHeader("Sicurezza") }
        item { com.appgestionesoldi.security.AppLockSettings(appLock, onAppLockChange) }

        item { SectionHeader("Pagamenti automatici") }
        item {
            PaymentDetectionSettings(
                enabled = rememberPaymentDetectionEnabled(),
                onOpenSettings = rememberOpenPaymentDetectionSettings()
            )
        }
        item {
            FlatCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Registra in automatico gli esercenti abituali", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Dove paghi spesso (almeno 3 volte in 4 mesi) il pagamento viene registrato senza chiedere, con \"Annulla\" nella notifica. Le spese insolite chiedono sempre conferma.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    androidx.compose.material3.Switch(checked = autoRegisterHabitual, onCheckedChange = onAutoRegisterHabitualChange)
                }
            }
        }

        item { SectionHeader("Widget nella Home") }
        item { HomeWidgetsSettings() }

        item { SectionHeader("Ciclo finanziario") }
        item {
            FlatCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = salaryText,
                        onValueChange = { v ->
                            salaryText = v.filter { it.isDigit() }.take(2)
                            salaryText.toIntOrNull()?.takeIf { it in 1..31 }?.let(onSalaryDayChange)
                        },
                        label = { Text("Giorno di accredito stipendio") },
                        supportingText = { Text("Il ciclo va da questo giorno al giorno prima del mese successivo.") },
                        singleLine = true,
                        isError = salaryText.toIntOrNull()?.let { it !in 1..31 } ?: true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item { SectionHeader("Categorie e budget") }
        item {
            FlatCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Con un budget per categoria ricevi un avviso quando arrivi all'80% e quando lo superi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showSuggestions = true },
                        enabled = budgetSuggestions.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (budgetSuggestions.isEmpty()) "Servono più movimenti per suggerire i budget" else "Suggerisci budget dalle tue spese")
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newCategory,
                    onValueChange = { newCategory = it },
                    placeholder = { Text("Nuova categoria") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { onAddCategory(newCategory); newCategory = "" },
                    enabled = newCategory.isNotBlank()
                ) { Icon(Icons.Default.Add, contentDescription = "Aggiungi categoria") }
            }
        }
        items(categories, key = { it.id }) { category ->
            CategoryBudgetRow(category, onDeleteCategory, onUpdateCategoryBudget)
        }

        item { SectionHeader("Dati") }
        item(key = "backup") { BackupSettings(onExport, onRestoreBackup) }
        item {
            OutlinedButton(
                onClick = { csvLauncher.launch(com.appgestionesoldi.utils.CsvExport.suggestedFileName()) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Esporta tutti i movimenti (CSV per Excel)")
            }
        }
        item {
            OutlinedButton(
                onClick = onForgetFormats,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Dimentica i formati degli estratti conto")
            }
        }
        item {
            OutlinedButton(
                onClick = onDeleteAll,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Elimina tutte le transazioni")
            }
        }
    }

    if (showSuggestions) {
        BudgetSuggestionsDialog(
            suggestions = budgetSuggestions,
            current = categories.associate { it.name to it.budget },
            onDismiss = { showSuggestions = false },
            onApply = { onApplyBudgets(it); showSuggestions = false }
        )
    }
}

@Composable
private fun BudgetSuggestionsDialog(
    suggestions: List<BudgetSuggestion>,
    current: Map<String, Double>,
    onDismiss: () -> Unit,
    onApply: (List<BudgetSuggestion>) -> Unit,
) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(suggestions.map { it.category }) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Budget suggeriti") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    Text(
                        "Calcolati sulla media dei tuoi ultimi mesi: −10% su ristoranti, shopping, tempo libero e abbonamenti, dove è più facile risparmiare.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(suggestions, key = { it.category }) { s ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        if (s.category in selected) selected.remove(s.category) else selected.add(s.category)
                    }) {
                        Checkbox(checked = s.category in selected, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.category, style = MaterialTheme.typography.bodyLarge)
                            val now = current[s.category]?.takeIf { it > 0 }?.let { " · ora ${euro(it)}" } ?: ""
                            Text(s.reason + now, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(euro(s.suggested), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(suggestions.filter { it.category in selected }) }, enabled = selected.isNotEmpty()) {
                Text("Applica")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = listOf(ThemeMode.SYSTEM to "Sistema", ThemeMode.LIGHT to "Chiaro", ThemeMode.DARK to "Scuro")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (mode, label) ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.secondary,
                    activeContentColor = MaterialTheme.colorScheme.onSecondary,
                )
            ) { Text(label) }
        }
    }
}

@Composable
private fun CategoryBudgetRow(
    category: Category,
    onDelete: (Category) -> Unit,
    onUpdateBudget: (Category, Double) -> Unit,
) {
    FlatCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryAvatar(category.name, isIncome = category.name == "Entrate", size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Text(category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (category.name != "Entrate") {
                var budget by remember(category.id) {
                    mutableStateOf(if (category.budget > 0) category.budget.toBigDecimal().stripTrailingZeros().toPlainString() else "")
                }
                // budget cambiato da fuori (suggerimenti applicati): aggiorna il campo
                LaunchedEffect(category.budget) {
                    if ((budget.toDoubleOrNull() ?: 0.0) != category.budget) {
                        budget = if (category.budget > 0) category.budget.toBigDecimal().stripTrailingZeros().toPlainString() else ""
                    }
                }
                OutlinedTextField(
                    value = budget,
                    onValueChange = { v ->
                        budget = v.replace(',', '.').filter { it.isDigit() || it == '.' }
                        onUpdateBudget(category, budget.toDoubleOrNull() ?: 0.0)
                    },
                    placeholder = { Text("Budget") },
                    suffix = { Text("€") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(120.dp)
                )
            }
            IconButton(onClick = { onDelete(category) }) {
                Icon(Icons.Default.Delete, contentDescription = "Elimina ${category.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Scelta azione dal pulsante +
// ---------------------------------------------------------------------------

@Composable
fun AddActionChooser(onManual: () -> Unit, onImport: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Aggiungi", style = MaterialTheme.typography.headlineSmall)
        ActionRow(Icons.Default.EditNote, "Nuovo movimento", "Inserisci a mano una spesa o un'entrata", onManual)
        ActionRow(Icons.Default.UploadFile, "Importa estratto conto", "File CSV o Excel della tua banca", onImport)
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHighest, onClick = onClick) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Nuovo movimento manuale
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionForm(
    categories: List<Category>,
    /** [amount]: la tua quota con segno; [sharedAmount]: la parte che ti devono gli altri (0 se non divisa). */
    onSave: (description: String, amount: Double, category: String, date: LocalDate, sharedAmount: Double, sharedWith: String?) -> Unit,
    onCancel: () -> Unit,
    /** Movimento da modificare; null per uno nuovo. */
    initial: Transaction? = null,
    onDelete: (() -> Unit)? = null,
) {
    // I movimenti dell'estratto conto si riconoscono da data, importo e descrizione quando reimporti il file:
    // si cambia solo la categoria, altrimenti tornerebbero doppi
    val fromBank = initial?.source == Transaction.SOURCE_IMPORT || initial?.source == Transaction.SOURCE_PROVISIONAL
    var isExpense by remember { mutableStateOf(initial?.let { it.amount < 0 } ?: true) }
    fun plain(v: Double) = v.toBigDecimal().setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')
    // Il campo importo mostra quanto hai pagato in tutto; la quota degli altri si toglie al salvataggio
    var amountText by remember {
        mutableStateOf(initial?.let { plain(kotlin.math.abs(it.amount) + if (it.amount < 0) it.sharedAmount else 0.0) } ?: "")
    }
    var split by remember { mutableStateOf((initial?.sharedAmount ?: 0.0) > 0) }
    var sharedText by remember { mutableStateOf(initial?.sharedAmount?.takeIf { it > 0 }?.let { plain(it) } ?: "") }
    var sharedWith by remember { mutableStateOf(initial?.sharedWith ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var date by remember { mutableStateOf(initial?.parsedDate ?: LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val categoryOptions = categories.map { it.name }.filter { if (isExpense) it != "Entrate" else true }
    var category by remember(isExpense) {
        mutableStateOf(
            when {
                initial != null && (initial.amount < 0) == isExpense -> initial.category
                isExpense -> categoryOptions.firstOrNull() ?: "Altre Uscite"
                else -> "Entrate"
            }
        )
    }
    val amount = amountText.replace(',', '.').toDoubleOrNull()
    val shared = if (split && isExpense) sharedText.replace(',', '.').toDoubleOrNull() ?: 0.0 else 0.0
    val splitValid = !split || !isExpense || (amount != null && shared > 0 && shared < amount)

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(if (initial == null) "Nuovo movimento" else "Movimento", style = MaterialTheme.typography.headlineSmall)
        if (fromBank) {
            Text(
                "Dall'estratto conto: puoi cambiare la categoria o eliminarlo. Importo, data e descrizione restano quelli della banca.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!fromBank) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(true to "Uscita", false to "Entrata").forEachIndexed { i, (expense, label) ->
                SegmentedButton(
                    selected = isExpense == expense,
                    onClick = { isExpense = expense },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.secondary,
                        activeContentColor = MaterialTheme.colorScheme.onSecondary,
                    )
                ) { Text(label) }
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { v -> amountText = v.filter { it.isDigit() || it == ',' || it == '.' } },
            label = { Text("Importo") },
            suffix = { Text("€") },
            singleLine = true,
            readOnly = fromBank,
            textStyle = MaterialTheme.typography.headlineSmall,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Descrizione") },
            singleLine = !fromBank,
            maxLines = 3,
            readOnly = fromBank,
            modifier = Modifier.fillMaxWidth()
        )

        // per un'entrata nuova la categoria è "Entrate"; modificando si può scegliere (rimborsi, giroconti…)
        if (isExpense || initial != null) {
            // parte dalla categoria scelta, così si vede subito qual è
            val chips = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = categoryOptions.indexOf(category).coerceAtLeast(0))
            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categoryOptions) { c ->
                    FilterChip(
                        selected = category == c,
                        onClick = { category = c },
                        label = { Text(c) },
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                        )
                    )
                }
            }
        }

        if (isExpense) {
            SplitSection(
                split = split,
                onSplitChange = { split = it },
                sharedText = sharedText,
                onSharedTextChange = { v -> sharedText = v.filter { it.isDigit() || it == ',' || it == '.' } },
                sharedWith = sharedWith,
                onSharedWithChange = { sharedWith = it },
                total = amount,
                settled = initial?.sharedSettled == true,
            )
        }

        FlatCard(Modifier.fillMaxWidth(), onClick = if (fromBank) null else ({ showDatePicker = true })) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALIAN)).replaceFirstChar { it.uppercase() })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(52.dp)) { Text("Annulla") }
            Button(
                onClick = {
                    val total = kotlin.math.abs(amount!!)
                    val signed = if (isExpense) -(total - shared) else total
                    onSave(description.ifBlank { category }, signed, category, date, shared, sharedWith.takeIf { shared > 0 })
                },
                enabled = amount != null && amount > 0 && splitValid,
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text("Salva") }
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text("Elimina movimento", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Annulla") } }
        ) { DatePicker(state = state) }
    }
}

/** "Ho pagato anche per altri": la quota degli altri non conta come tua spesa e resta come credito. */
@Composable
private fun SplitSection(
    split: Boolean,
    onSplitChange: (Boolean) -> Unit,
    sharedText: String,
    onSharedTextChange: (String) -> Unit,
    sharedWith: String,
    onSharedWithChange: (String) -> Unit,
    total: Double?,
    settled: Boolean,
) {
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dividi la spesa", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (settled) "Quota già restituita" else "Hai pagato anche per qualcun altro",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                androidx.compose.material3.Switch(checked = split, onCheckedChange = onSplitChange)
            }
            if (split) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = sharedWith,
                        onValueChange = onSharedWithChange,
                        label = { Text("Chi") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sharedText,
                        onValueChange = onSharedTextChange,
                        label = { Text("Ti deve") },
                        suffix = { Text("€") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(120.dp)
                    )
                }
                if (total != null && total > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        listOf(2, 3, 4).forEach { people ->
                            TextButton(onClick = {
                                val share = total - total / people
                                onSharedTextChange(share.toBigDecimal().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ','))
                            }) { Text("In $people") }
                        }
                    }
                    val owed = sharedText.replace(',', '.').toDoubleOrNull()
                    if (owed != null && owed > 0) {
                        Text(
                            if (owed < total) "La tua spesa: ${euro(total - owed)}" else "La quota degli altri deve essere minore del totale",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (owed < total) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Mappatura colonne import
// ---------------------------------------------------------------------------

@Composable
fun CsvMappingDialog(
    table: StatementTable,
    initial: ColumnMapping?,
    accounts: List<com.appgestionesoldi.Account>,
    defaultAccountId: Int,
    onDismiss: () -> Unit,
    onConfirm: (ColumnMapping, Int) -> Unit
) {
    val columnCount = maxOf(table.headers.size, table.rows.maxOfOrNull { it.size } ?: 0)
    val labels = (0 until columnCount).map { i -> table.headers.getOrNull(i)?.takeIf { it.isNotBlank() } ?: "Colonna ${i + 1}" }
    fun example(col: Int?, isAmount: Boolean = false): String? {
        val raw = col?.let { c -> table.rows.firstNotNullOfOrNull { it.getOrNull(c)?.trim()?.takeIf { v -> v.isNotEmpty() } } }
            ?: return null
        // una cella numerica di Excel arriva come "-3.2": si mostra all'italiana
        return if (isAmount && Regex("""[+-]?\d+\.\d{1,2}""").matches(raw)) "%.2f".format(java.util.Locale.ITALY, raw.toDouble()) else raw
    }

    var date by remember(table) { mutableStateOf<Int?>(initial?.date ?: 0.takeIf { columnCount > 0 }) }
    var amount by remember(table) { mutableStateOf<Int?>(initial?.amount ?: 1.takeIf { columnCount > 1 }) }
    var description by remember(table) { mutableStateOf<Int?>(initial?.description ?: 2.takeIf { columnCount > 2 }) }
    var category by remember(table) { mutableStateOf(initial?.category) }
    var status by remember(table) { mutableStateOf(initial?.status) }
    var accountColumn by remember(table) { mutableStateOf(initial?.account) }
    var accountId by remember(table) { mutableStateOf(defaultAccountId) }
    val required = listOf(date, amount, description)
    val valid = required.all { it != null } && required.toSet().size == 3

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Colonne del file") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (initial != null) "L'app le ha riconosciute dal contenuto: controlla e importa."
                    else "Indica quali colonne contengono data, importo e descrizione.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MappingDropdown("Data", labels, date, example(date), null) { date = it }
                MappingDropdown("Importo", labels, amount, example(amount, isAmount = true), null) { amount = it }
                MappingDropdown("Descrizione", labels, description, example(description), null) { description = it }
                MappingDropdown("Categoria della banca (facoltativa)", labels, category, example(category), "Nessuna (automatica)") { category = it }
                MappingDropdown("Stato (facoltativo)", labels, status, example(status), "Nessuno") { status = it }
                MappingDropdown("Conto o carta (facoltativa)", labels, accountColumn, example(accountColumn), "Nessuna") { accountColumn = it }
                MappingDropdown("Conto", accounts.map { it.displayName }, accounts.indexOfFirst { it.id == accountId }.takeIf { it >= 0 }, null, null) { i ->
                    i?.let { accounts.getOrNull(it) }?.let { accountId = it.id }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(ColumnMapping(date!!, amount!!, description!!, category, status, accountColumn), accountId) },
                enabled = valid
            ) { Text("Importa") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

/** Menu a tendina sulle colonne (per posizione); [noneLabel] != null rende la colonna facoltativa. */
@Composable
private fun MappingDropdown(
    label: String,
    options: List<String>,
    selected: Int?,
    example: String?,
    noneLabel: String?,
    onSelectionChanged: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.clickable { expanded = true }.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(selected?.let { options.getOrNull(it) } ?: noneLabel ?: "Seleziona…", modifier = Modifier.weight(1f))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (noneLabel != null) {
                    DropdownMenuItem(text = { Text(noneLabel) }, onClick = { onSelectionChanged(null); expanded = false })
                }
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { onSelectionChanged(index); expanded = false })
                }
            }
        }
        if (example != null) {
            Text(
                "es. $example",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
        }
    }
}
