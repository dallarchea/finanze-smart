package com.appgestionesoldi.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.ui.components.EditableTransactionRow
import com.appgestionesoldi.ui.components.EmptyState
import com.appgestionesoldi.ui.formatSignedEuro
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Kind(val label: String) { ALL("Tutti"), OUT("Uscite"), IN("Entrate") }

@Composable
fun SpeseScreen(viewModel: FinanceViewModel, transactions: List<Transaction>, periodLabel: String) {
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(Kind.ALL) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }

    val usedCategories = remember(transactions) { transactions.map { it.category }.distinct().sorted() }
    val filtered = remember(transactions, query, kind, category) {
        transactions.filter { t ->
            (query.isBlank() || t.description.contains(query, ignoreCase = true)) &&
                (category == null || t.category == category) &&
                when (kind) {
                    Kind.ALL -> true
                    Kind.OUT -> t.amount < 0
                    Kind.IN -> t.amount > 0
                }
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.parsedDate } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp)
    ) {
        item {
            Text(periodLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                placeholder = { Text("Cerca movimenti") },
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
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                items(Kind.entries) { k ->
                    AppChip(label = k.label, selected = kind == k) { kind = k }
                }
                items(usedCategories) { c ->
                    AppChip(label = c, selected = category == c) { category = if (category == c) null else c }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    title = if (transactions.isEmpty()) "Nessun movimento" else "Nessun risultato",
                    message = if (transactions.isEmpty()) "In questo ciclo non ci sono ancora movimenti." else "Prova a cambiare la ricerca o i filtri.",
                    icon = Icons.Default.ReceiptLong
                )
            }
        }

        grouped.forEach { (date, list) ->
            item(key = "h-$date") {
                androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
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
            items(list, key = { it.id }) { t -> EditableTransactionRow(t, viewModel, allCategories) }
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
    return when (date) {
        today -> "Oggi"
        today.minusDays(1) -> "Ieri"
        else -> date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)).replaceFirstChar { it.uppercase() }
    }
}
