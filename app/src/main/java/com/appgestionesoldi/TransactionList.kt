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

/** Riga transazione: toccandola si apre la scheda per modificarla o eliminarla. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun EditableTransactionRow(transaction: Transaction, viewModel: FinanceViewModel, allCategories: List<Category>, categoryLabel: String? = null) {
    var editing by remember { mutableStateOf(false) }
    TransactionRow(transaction = transaction, onClick = { editing = true }, categoryLabel = categoryLabel)
    if (editing) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { editing = false },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            com.appgestionesoldi.ui.dialogs.AddTransactionForm(
                categories = allCategories,
                initial = transaction,
                onSave = { desc, amount, cat, date, shared, sharedWith ->
                    viewModel.updateTransaction(transaction, desc, amount, cat, date, shared, sharedWith); editing = false
                },
                onCancel = { editing = false },
                onDelete = { viewModel.deleteTransaction(transaction); editing = false },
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
