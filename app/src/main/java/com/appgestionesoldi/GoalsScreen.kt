package com.appgestionesoldi.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.data.database.SavingsGoal
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import com.appgestionesoldi.utils.GoalPlan
import com.appgestionesoldi.utils.GoalStatus
import com.appgestionesoldi.utils.PlanSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val Ink = Color(0xFF0A0A0A)
private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)

/** Modello di partenza proposto quando non ci sono ancora obiettivi. */
private data class GoalTemplate(val name: String, val type: String, val target: Double, val months: Long?, val yearly: Boolean = false)

/** Obiettivi di risparmio e spese previste: quanto mettere da parte ogni mese per arrivarci. */
@Composable
fun GoalsScreen(viewModel: FinanceViewModel) {
    val plans by viewModel.goalPlans.collectAsState(initial = null)
    val summary by viewModel.planSummary.collectAsState(initial = null)
    val essential by viewModel.essentialMonthly.collectAsState(initial = 0.0)
    var editing by remember { mutableStateOf<SavingsGoal?>(null) }
    var depositFor by remember { mutableStateOf<GoalPlan?>(null) }
    var deleting by remember { mutableStateOf<SavingsGoal?>(null) }

    val list = plans ?: return
    val goals = list.filter { !it.goal.isPlannedExpense }
    val planned = list.filter { it.goal.isPlannedExpense }

    fun new(type: String) = SavingsGoal(name = "", type = type, target = 0.0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SummaryCard(summary, list.isEmpty()) }

        item {
            SectionHeader("Obiettivi di risparmio") {
                TextButton(onClick = { editing = new(SavingsGoal.TYPE_GOAL) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Nuovo")
                }
            }
        }
        if (goals.isEmpty()) {
            val emergency = ((if (essential > 0) essential * 3 else 3000.0) / 100).roundToInt() * 100.0
            item {
                Templates(
                    "Inizia da un fondo emergenza: 3 mesi di spese essenziali ti proteggono dagli imprevisti.",
                    listOf(
                        GoalTemplate("Fondo emergenza", SavingsGoal.TYPE_GOAL, emergency, 12),
                        GoalTemplate("Vacanze", SavingsGoal.TYPE_GOAL, 1200.0, 7),
                    )
                ) { editing = it }
            }
        }
        items(goals, key = { it.goal.id }) { p ->
            GoalCard(p, onDeposit = { depositFor = p }, onEdit = { editing = p.goal }, onPaid = {})
        }

        item {
            SectionHeader("Spese previste") {
                TextButton(onClick = { editing = new(SavingsGoal.TYPE_PLANNED) }) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Nuova")
                }
            }
        }
        if (planned.isEmpty()) {
            item {
                Templates(
                    "Le spese che arrivano una volta l'anno non sono imprevisti: dividile in quote mensili e non ti coglieranno di sorpresa.",
                    listOf(
                        GoalTemplate("Assicurazione auto", SavingsGoal.TYPE_PLANNED, 600.0, null, yearly = true),
                        GoalTemplate("Bollo auto", SavingsGoal.TYPE_PLANNED, 250.0, null, yearly = true),
                        GoalTemplate("Regali di Natale", SavingsGoal.TYPE_PLANNED, 400.0, null, yearly = true),
                    )
                ) { editing = it }
            }
        }
        items(planned, key = { it.goal.id }) { p ->
            GoalCard(
                p, onDeposit = { depositFor = p }, onEdit = { editing = p.goal },
                onPaid = { viewModel.markPlannedPaid(p.goal) }
            )
        }
    }

    editing?.let { g ->
        GoalEditor(g, onDismiss = { editing = null }, onSave = { viewModel.saveGoal(it); editing = null },
            onDelete = { deleting = g; editing = null })
    }
    depositFor?.let { p ->
        DepositDialog(p, onDismiss = { depositFor = null }, onConfirm = { viewModel.addToGoal(p.goal, it); depositFor = null })
    }
    deleting?.let { g ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Eliminare ${g.name}?") },
            text = { Text("L'obiettivo e quanto hai segnato come accantonato verranno eliminati. I movimenti non cambiano.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteGoal(g); deleting = null }) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Annulla") } }
        )
    }
}

@Composable
private fun SummaryCard(summary: PlanSummary?, empty: Boolean) {
    FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) {
        Column(Modifier.padding(24.dp)) {
            Text("Da mettere da parte ogni mese", style = MaterialTheme.typography.labelLarge, color = Ink.copy(alpha = 0.7f))
            Text(if (empty) "Pianifica i risparmi" else euro(summary?.totalMonthly ?: 0.0), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(8.dp))
            Text(
                if (empty) "Crea un obiettivo o una spesa prevista: l'app calcola la quota mensile e la confronta con quanto ti resta davvero a fine mese."
                else summary?.message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium, color = Ink
            )
            val s = summary
            if (s?.averageMargin != null && s.totalMonthly > 0) {
                Spacer(Modifier.height(12.dp))
                val ratio = if (s.averageMargin > 0) (s.totalMonthly / s.averageMargin).toFloat() else 1f
                LinearProgressIndicator(
                    progress = { ratio.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = if (s.gap > 0) AppTheme.finance.expense else Ink,
                    trackColor = Ink.copy(alpha = 0.12f),
                    drawStopIndicator = {}
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (ratio > 1f) "Le quote sono ${"%.1f".format(Locale.ITALIAN, ratio)} volte il margine medio di ${euro(s.averageMargin.coerceAtLeast(0.0))}"
                    else "${(ratio * 100).roundToInt()}% del margine medio di ${euro(s.averageMargin)}",
                    style = MaterialTheme.typography.labelSmall, color = Ink.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun Templates(intro: String, templates: List<GoalTemplate>, onPick: (SavingsGoal) -> Unit) {
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(intro, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            templates.forEach { t ->
                OutlinedButton(onClick = {
                    val today = LocalDate.now()
                    onPick(
                        SavingsGoal(
                            name = t.name, type = t.type, target = t.target,
                            dueDate = t.months?.let { today.plusMonths(it) }, repeatsYearly = t.yearly
                        )
                    )
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("${t.name} · ${euro(t.target)}", modifier = Modifier.weight(1f))
                    Icon(Icons.Default.Add, null)
                }
            }
        }
    }
}

@Composable
private fun GoalCard(p: GoalPlan, onDeposit: () -> Unit, onEdit: () -> Unit, onPaid: () -> Unit) {
    val finance = AppTheme.finance
    val g = p.goal
    val accent = when (p.status) {
        GoalStatus.DONE, GoalStatus.ON_TRACK -> finance.income
        GoalStatus.BEHIND, GoalStatus.DUE_SOON -> finance.warning
        GoalStatus.OVERDUE -> finance.expense
        GoalStatus.NO_DEADLINE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // tutta la card apre la modifica (ed elimina, dentro l'editor): meno icone, niente eliminazioni per sbaglio
    FlatCard(Modifier.fillMaxWidth(), onClick = onEdit) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val due = g.dueDate?.let { "entro ${it.format(dateFormat)}" + if (g.repeatsYearly) " · ogni anno" else "" } ?: "senza scadenza"
                    Text(due, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Edit, "Modifica ${g.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(euro(g.saved), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(" di ${euro(g.target)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(bottom = 2.dp))
                p.monthlyQuota?.let {
                    Text("${euro(it)}/mese", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = accent)
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { p.progress },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = accent,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                drawStopIndicator = {}
            )
            Spacer(Modifier.height(8.dp))
            Text(p.message, style = MaterialTheme.typography.bodySmall, color = if (p.status == GoalStatus.ON_TRACK) MaterialTheme.colorScheme.onSurfaceVariant else accent)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.status != GoalStatus.DONE) {
                    FilledTonalButton(onClick = onDeposit) { Text(if (g.isPlannedExpense) "Accantona" else "Versa") }
                }
                if (g.isPlannedExpense) {
                    OutlinedButton(onClick = onPaid) { Text("Pagata") }
                } else if (p.status == GoalStatus.DONE) {
                    OutlinedButton(onClick = onDeposit) { Text("Correggi") }
                }
            }
        }
    }
}

@Composable
private fun DepositDialog(p: GoalPlan, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    val suggested = p.monthlyQuota?.let { Math.round(it).toDouble() }
    var text by remember { mutableStateOf(suggested?.let { "%.0f".format(it) } ?: "") }
    var withdraw by remember { mutableStateOf(false) }
    val value = text.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.goal.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Segna quanto hai messo da parte (per esempio spostandolo sul conto risparmio). " +
                        (suggested?.let { "La quota di questo mese è ${euro(it)}." } ?: ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Importo") },
                    suffix = { Text("€") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Preleva invece di versare", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = withdraw, onCheckedChange = { withdraw = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(if (withdraw) -value!! else value!!) }, enabled = value != null && value > 0) {
                Text(if (withdraw) "Preleva" else "Aggiungi")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalEditor(initial: SavingsGoal, onDismiss: () -> Unit, onSave: (SavingsGoal) -> Unit, onDelete: () -> Unit) {
    fun fmt(v: Double) = if (v > 0) v.toBigDecimal().stripTrailingZeros().toPlainString() else ""
    var name by remember { mutableStateOf(initial.name) }
    var type by remember { mutableStateOf(initial.type) }
    var target by remember { mutableStateOf(fmt(initial.target)) }
    var saved by remember { mutableStateOf(fmt(initial.saved)) }
    var due by remember { mutableStateOf(initial.dueDate) }
    var yearly by remember { mutableStateOf(initial.repeatsYearly) }
    var pickDate by remember { mutableStateOf(false) }

    val planned = type == SavingsGoal.TYPE_PLANNED
    val targetValue = target.replace(',', '.').toDoubleOrNull()
    val savedValue = saved.replace(',', '.').toDoubleOrNull() ?: 0.0
    val valid = name.isNotBlank() && targetValue != null && targetValue > 0 && (!planned || due != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0) (if (planned) "Nuova spesa prevista" else "Nuovo obiettivo") else "Modifica") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(SavingsGoal.TYPE_GOAL to "Obiettivo", SavingsGoal.TYPE_PLANNED to "Spesa prevista").forEachIndexed { i, (t, label) ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = { type = t },
                            shape = SegmentedButtonDefaults.itemShape(i, 2)
                        ) { Text(label) }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { v -> target = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text(if (planned) "Quanto costa" else "Quanto vuoi mettere da parte") },
                    suffix = { Text("€") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = saved,
                    onValueChange = { v -> saved = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Già accantonati") },
                    suffix = { Text("€") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                FlatCard(Modifier.fillMaxWidth(), onClick = { pickDate = true }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarToday, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            due?.let { "Scadenza: ${it.format(dateFormat)}" } ?: if (planned) "Scegli la scadenza" else "Scadenza (facoltativa)",
                            modifier = Modifier.weight(1f)
                        )
                        if (due != null && !planned) TextButton(onClick = { due = null }) { Text("Togli") }
                    }
                }
                if (planned) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Si ripete ogni anno", modifier = Modifier.weight(1f))
                        Switch(checked = yearly, onCheckedChange = { yearly = it })
                    }
                }
                if (targetValue != null && due != null) {
                    val preview = com.appgestionesoldi.utils.GoalPlanner.plan(
                        initial.copy(target = targetValue, saved = savedValue, dueDate = due, type = type)
                    )
                    preview.monthlyQuota?.let {
                        Text("Quota: ${euro(it)} al mese per ${preview.monthsLeft} ${if (preview.monthsLeft == 1) "mese" else "mesi"}",
                            style = MaterialTheme.typography.bodyMedium, color = AppTheme.finance.income, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = {
                onSave(
                    initial.copy(
                        name = name.trim(), type = type, target = targetValue!!, saved = savedValue,
                        dueDate = due, repeatsYearly = planned && yearly
                    )
                )
            }) { Text("Salva") }
        },
        dismissButton = {
            Row {
                if (initial.id != 0) TextButton(onClick = onDelete) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Annulla") }
            }
        }
    )

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (due ?: LocalDate.now().plusMonths(6)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { due = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Annulla") } }
        ) { DatePicker(state = state) }
    }
}
