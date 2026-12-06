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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.Account
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.payments.PendingPaymentCard
import com.appgestionesoldi.ui.components.EditableTransactionRow
import com.appgestionesoldi.ui.components.EmptyState
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.ui.formatEuroRounded
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.utils.SavingsSummary

/**
 * Nei conti di risparmio i giroconti si leggono come "Versato" (in entrata) o "Prelevato" (in uscita),
 * col nome dell'altro tuo conto quando si riconosce. Null per gli altri movimenti.
 */
fun savingsCategoryLabel(t: Transaction, partners: Map<Int, String>): String? {
    if (t.category != Categories.TRANSFERS) return null
    val other = partners[t.id]
    return if (t.amount >= 0) "Versato" + (other?.let { " da $it" } ?: "")
    else "Prelevato" + (other?.let { " verso $it" } ?: "")
}

/** Home di un conto di risparmio: saldo, interessi, versamenti, spese con la carta e previsione. */
@Composable
fun SavingsHomeScreen(
    viewModel: FinanceViewModel,
    account: Account,
    onImport: () -> Unit,
    onSeeAll: () -> Unit,
) {
    val summary by viewModel.savingsSummary.collectAsState(initial = null)
    val transactions by viewModel.allTransactions.collectAsState(initial = emptyList())
    val partners by viewModel.transferPartners.collectAsState(initial = emptyMap())
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val pending by viewModel.pendingPayments.collectAsState(initial = emptyList())
    val accounts by viewModel.accounts.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp)
    ) {
        // i pagamenti da confermare sono di tutta l'app: si vedono anche da qui
        if (pending.isNotEmpty()) {
            item { SectionHeader("Da confermare (${pending.size})") }
            items(pending, key = { "pending-${it.id}" }) { p ->
                PendingPaymentCard(
                    payment = p,
                    categories = allCategories,
                    accounts = accounts,
                    onConfirm = { cat, accountId -> viewModel.confirmPending(p, cat, accountId) },
                    onDismiss = { viewModel.dismissPending(p) }
                )
            }
        }

        summary?.let { s ->
            item { SavingsHero(s, account) }
            item { SavingsFigures(s) }
        }

        if (transactions.isEmpty()) {
            item {
                FlatCard(modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            title = "Nessun movimento",
                            message = "Importa l'estratto conto di questo conto (CSV o Excel) oppure aggiungi un movimento con il pulsante +.",
                            icon = Icons.Default.UploadFile
                        )
                        TextButton(onClick = onImport, modifier = Modifier.padding(bottom = 12.dp)) { Text("Importa file") }
                    }
                }
            }
            return@LazyColumn
        }

        item {
            SectionHeader("Movimenti") {
                TextButton(onClick = onSeeAll) { Text("Vedi tutti") }
            }
        }
        items(transactions.take(10), key = { "savings-${it.id}" }) { t ->
            EditableTransactionRow(t, viewModel, allCategories, savingsCategoryLabel(t, partners))
        }
    }
}

/** Card gialla con il saldo e, se il conto rende, la previsione a 12 mesi. */
@Composable
private fun SavingsHero(s: SavingsSummary, account: Account) {
    val ink = Color(0xFF0A0A0A)
    FlatCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text("Saldo", style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.7f))
            Text(
                (if (s.balance < 0) "−" else "") + formatEuro(s.balance),
                style = MaterialTheme.typography.displaySmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (account.annualRatePercent > 0.0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tra 12 mesi, senza altri versamenti: ~${formatEuroRounded(s.forecast12)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ink
                )
                Text(
                    "Al ${formatRate(account.annualRatePercent)}% annuo lordo",
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun SavingsFigures(s: SavingsSummary) {
    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            FigureRow("Interessi quest'anno", s.interestThisYear)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FigureRow("Versato questo mese", s.depositedThisMonth)
            if (s.withdrawnThisMonth > 0.005) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FigureRow("Prelevato questo mese", -s.withdrawnThisMonth)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FigureRow("Speso con la carta questo mese", -s.cardSpentThisMonth)
        }
    }
}

@Composable
private fun FigureRow(label: String, amount: Double) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        val text = when {
            kotlin.math.abs(amount) < 0.005 -> formatEuro(0.0)
            amount > 0 -> "+" + formatEuro(amount)
            else -> "−" + formatEuro(amount)
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (amount > 0.005) AppTheme.finance.income else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** 3.0 → "3", 2.5 → "2,5" */
internal fun formatRate(rate: Double): String =
    if (rate == Math.floor(rate)) rate.toLong().toString() else rate.toString().replace('.', ',')
