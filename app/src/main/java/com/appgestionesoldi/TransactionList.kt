package com.appgestionesoldi.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.Category

@Composable
fun TransactionList(category: String, transactions: List<Transaction>, viewModel: FinanceViewModel, allCategories: List<Category>) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "Ultime Transazioni: $category",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        if (transactions.isEmpty()) {
            Text("Nessuna transazione in questo periodo.", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn {
                items(transactions) { t ->
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { expanded = true }.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.description, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                Text(t.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val isPositive = t.amount > 0
                            val amountColor = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            val amountText = if (isPositive) "+ € ${String.format("%.2f", t.amount)}" else "- € ${String.format("%.2f", kotlin.math.abs(t.amount))}"

                            Text(amountText, style = MaterialTheme.typography.bodyLarge, color = amountColor, modifier = Modifier.padding(start = 8.dp))
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            allCategories.forEach { cat -> DropdownMenuItem(text = { Text(cat.name) }, onClick = { viewModel.updateTransactionCategory(t, cat.name); expanded = false }) }
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("Elimina", color = MaterialTheme.colorScheme.error) }, onClick = { viewModel.deleteTransaction(t); expanded = false }, leadingIcon = { Icon(Icons.Default.Delete, contentDescription = "Elimina", tint = MaterialTheme.colorScheme.error) })
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
                item { Spacer(modifier = Modifier.height(40.dp)) }
            }
        }
    }
}