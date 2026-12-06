package com.appgestionesoldi.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.ui.components.EditableTransactionRow
import com.appgestionesoldi.ui.components.EmptyState
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.ui.formatSignedEuro
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.utils.CsvExport
import com.appgestionesoldi.utils.MovementSearch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Kind(val label: String) { ALL("Tutti"), OUT("Uscite"), IN("Entrate") }

/** Dove cercare: il ciclo scelto in Home, l'anno solare in corso o tutti i movimenti. */
private enum class Range(val label: String) { CYCLE("Questo ciclo"), YEAR("Quest'anno"), ALL("Sempre") }

@Composable
fun SpeseScreen(
    viewModel: FinanceViewModel,
    transactions: List<Transaction>,
    periodLabel: String,
    allTransactions: List<Transaction> = transactions,
    /** Nome del primo filtro: "Questo ciclo" nel principale, "Questo mese" negli altri conti. */
    currentRangeLabel: String = "Questo ciclo",
    /** Testo al posto della categoria di un movimento, se serve (giroconti dei conti di risparmio). */
    categoryLabel: (Transaction) -> String? = { null },
) {
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(Kind.ALL) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var range by rememberSaveable { mutableStateOf(Range.CYCLE) }

    val source = remember(range, transactions, allTransactions) {
        when (range) {
            Range.CYCLE -> transactions
            Range.YEAR -> LocalDate.now().withDayOfYear(1).let { start -> allTransactions.filter { it.parsedDate?.isBefore(start) == false } }
            Range.ALL -> allTransactions
        }
    }
    val usedCategories = remember(source) { source.map { it.category }.distinct().sorted() }
    val filtered = remember(source, query, kind, category) {
        source.filter { t ->
            MovementSearch.matches(t, query) &&
                (category == null || t.category == category) &&
                when (kind) {
                    Kind.ALL -> true
                    Kind.OUT -> t.amount < 0
                    Kind.IN -> t.amount > 0
                }
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.parsedDate } }
    val filtering = query.isNotBlank() || category != null || kind != Kind.ALL || range != Range.CYCLE

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportCsv(uri, filtered)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp)
    ) {
        item {
            Text(
                if (range == Range.CYCLE) periodLabel else range.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                placeholder = { Text("Cerca: pizza, 16,50, >50, <10…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Cancella ricerca") }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainer,
                )
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                items(Range.entries) { r ->
                    AppChip(label = if (r == Range.CYCLE) currentRangeLabel else r.label, selected = range == r) { range = r }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                items(Kind.entries) { k -> AppChip(label = k.label, selected = kind == k) { kind = k } }
                items(usedCategories) { c -> AppChip(label = c, selected = category == c) { category = if (category == c) null else c } }
            }
        }

        if (filtering && filtered.isNotEmpty()) {
            item { SearchSummary(filtered) { exportLauncher.launch(CsvExport.suggestedFileName()) } }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    title = if (source.isEmpty()) "Nessun movimento" else "Nessun risultato",
                    message = if (source.isEmpty()) "In questo periodo non ci sono ancora movimenti." else "Prova a cambiare la ricerca o i filtri.",
                    icon = Icons.Default.ReceiptLong
                )
            }
        }

        grouped.forEach { (date, list) ->
            item(key = "h-$date") {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
                    Text(
                        dayLabel(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatSignedEuro(list.sumOf { it.amount }),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(list, key = { it.id }) { t -> EditableTransactionRow(t, viewModel, allCategories, categoryLabel(t)) }
        }
    }
}

/** Totale dei risultati: risponde a "quanto ho speso da … quest'anno?". */
@Composable
private fun SearchSummary(results: List<Transaction>, onExport: () -> Unit) {
    val counted = results.filter { !Categories.isExcluded(it.category) }
    val spent = -counted.filter { it.amount < 0 }.sumOf { it.amount }
    val income = counted.filter { it.amount > 0 }.sumOf { it.amount }
    FlatCard(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${results.size} ${if (results.size == 1) "movimento" else "movimenti"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    listOfNotNull(
                        spent.takeIf { it > 0.005 }?.let { "Spesi ${formatEuro(it)}" },
                        income.takeIf { it > 0.005 }?.let { "entrati ${formatEuro(it)}" },
                    ).joinToString(" · ").ifEmpty { "Nessun importo da contare" },
                    style = MaterialTheme.typography.titleMedium
                )
            }
            IconButton(onClick = onExport) { Icon(Icons.Default.FileDownload, contentDescription = "Esporta questi movimenti in CSV") }
        }
    }
}

@Composable
private fun AppChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = MaterialTheme.shapes.extraLarge,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondary,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = MaterialTheme.colorScheme.secondary,
        )
    )
}

private fun dayLabel(date: LocalDate?): String {
    if (date == null) return "Data sconosciuta"
    val today = LocalDate.now()
    return when {
        date == today -> "Oggi"
        date == today.minusDays(1) -> "Ieri"
        date.year == today.year -> date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)).replaceFirstChar { it.uppercase() }
        else -> date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALIAN)).replaceFirstChar { it.uppercase() }
    }
}
