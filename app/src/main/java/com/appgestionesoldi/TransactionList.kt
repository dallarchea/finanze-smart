package com.appgestionesoldi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.Category

/** Riga transazione con menu: cambia categoria o elimina. */
@Composable
fun EditableTransactionRow(transaction: Transaction, viewModel: FinanceViewModel, allCategories: List<Category>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TransactionRow(transaction = transaction, onClick = { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Text(
                "Sposta in categoria",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
            allCategories.forEach { cat ->
                DropdownMenuItem(
                    text = { Text(cat.name) },
                    trailingIcon = {
                        if (cat.name == transaction.category) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    onClick = { viewModel.updateTransactionCategory(transaction, cat.name); expanded = false }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Elimina", color = MaterialTheme.colorScheme.error) },
                onClick = { viewModel.deleteTransaction(transaction); expanded = false },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
            )
        }
    }
}

/** Contenuto del bottom sheet con le transazioni di una categoria. */
@Composable
fun TransactionList(category: String, transactions: List<Transaction>, viewModel: FinanceViewModel, allCategories: List<Category>) {
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(category, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp))
        if (transactions.isEmpty()) {
            EmptyState("Nessuna transazione", "Non ci sono movimenti in questo periodo.", icon = Icons.Default.ReceiptLong)
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(transactions, key = { it.id }) { t ->
                    EditableTransactionRow(t, viewModel, allCategories)
                }
                item { Spacer(modifier = Modifier.height(40.dp)) }
            }
        }
    }
}
