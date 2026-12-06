package com.appgestionesoldi.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.ui.components.CategoryAvatar
import com.appgestionesoldi.ui.components.DonutChart
import com.appgestionesoldi.ui.components.EmptyState
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.LegendDot
import com.appgestionesoldi.ui.components.ProgressRing
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.components.TransactionList
import com.appgestionesoldi.ui.components.TransactionRow
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.ui.formatSignedEuro
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.payments.PaymentTipCard
import com.appgestionesoldi.payments.PendingPaymentCard
import com.appgestionesoldi.payments.rememberOpenPaymentDetectionSettings
import com.appgestionesoldi.payments.PaymentStalledCard
import com.appgestionesoldi.payments.rememberPaymentDetectionEnabled
import com.appgestionesoldi.payments.rememberPaymentDetectionStalled
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: FinanceViewModel,
    cycle: FinanceCycle,
    periodOffset: Int,
    currentPeriodTransactions: List<Transaction>,
    categories: List<Pair<String, Double>>,
    onImport: () -> Unit,
    onSeeAll: () -> Unit,
) {
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    var openCategory by remember { mutableStateOf<String?>(null) }
    val pending by viewModel.pendingPayments.collectAsState(initial = emptyList())
    val accounts by viewModel.accounts.collectAsState()
    val openCredits by viewModel.openCredits.collectAsState(initial = emptyList())
    val settings by viewModel.settings.collectAsState()
    val upcoming by viewModel.upcoming.collectAsState(initial = null)
    val detectionEnabled = rememberPaymentDetectionEnabled()
    val detectionStalled = rememberPaymentDetectionStalled()
    val openDetectionSettings = rememberOpenPaymentDetectionSettings()

    // Risparmi e giroconti spostano soldi tra i tuoi conti: non contano come entrate o spese
    val counted = currentPeriodTransactions.filter { !Categories.isExcluded(it.category) }
    val income = counted.filter { it.amount > 0 }.sumOf { it.amount }
    val expenses = counted.filter { it.amount < 0 }.sumOf { abs(it.amount) }
    val saved = -currentPeriodTransactions.filter { it.category == Categories.SAVINGS }.sumOf { it.amount }
    val expenseCategories = categories.filter { it.second < 0 && !Categories.isExcluded(it.first) }.map { it.first to abs(it.second) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp)
    ) {
        item {
            PeriodSelector(
                label = cycle.currentPeriodLabel(periodOffset),
                isCurrent = periodOffset == 0,
                onPrev = { viewModel.changePeriod(-1) },
                onNext = { viewModel.changePeriod(1) },
                onReset = { viewModel.resetPeriod() }
            )
        }

        if (detectionEnabled && detectionStalled) {
            item { PaymentStalledCard() }
        }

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
        } else if (!detectionEnabled && !settings.paymentTipDismissed) {
            item { PaymentTipCard(onEnable = openDetectionSettings, onDismiss = viewModel::dismissPaymentTip) }
        }

        if (openCredits.isNotEmpty()) {
            item { SectionHeader("Ti devono · ${com.appgestionesoldi.ui.formatEuro(openCredits.sumOf { it.sharedAmount })}") }
            items(openCredits, key = { "credit-${it.id}" }) { t ->
                CreditRow(t, onSettle = { viewModel.settleCredit(t) })
            }
        }

        item { BalanceHero(income = income, expenses = expenses, saved = saved) }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Entrate", income, Icons.Default.ArrowDownward, AppTheme.finance.income, Modifier.weight(1f))
                StatTile("Uscite", expenses, Icons.Default.ArrowUpward, AppTheme.finance.expense, Modifier.weight(1f))
            }
        }

        // Solo sul ciclo in corso: per i cicli passati non c'è niente da prevedere
        upcoming?.takeIf { periodOffset == 0 && currentPeriodTransactions.isNotEmpty() }?.let { f ->
            item { UpcomingCard(f) }
        }

        if (currentPeriodTransactions.isEmpty()) {
            item {
                FlatCard(modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(
                            title = "Nessun movimento",
                            message = "Importa l'estratto conto della tua banca (CSV o Excel) oppure aggiungi una spesa con il pulsante +.",
                            icon = Icons.Default.UploadFile
                        )
                        TextButton(onClick = onImport, modifier = Modifier.padding(bottom = 12.dp)) { Text("Importa file") }
                    }
                }
            }
            return@LazyColumn
        }

        val insights = buildInsights(cycle, periodOffset, income, expenses, expenseCategories, allCategories)
        if (insights.isNotEmpty()) {
            item { SectionHeader("Per te") }
            items(insights) { InsightCard(it) }
        }

        if (expenseCategories.isNotEmpty()) {
            item { SectionHeader("Dove vanno i soldi") }
            item { CategoryBreakdownCard(expenseCategories) }
        }

        item { SectionHeader("Categorie") }
        items(categories, key = { it.first }) { (label, amount) ->
            CategoryRow(
                label = label,
                amount = amount,
                budget = allCategories.find { it.name == label }?.budget ?: 0.0,
                onClick = { openCategory = label }
            )
        }

        item {
            SectionHeader("Ultimi movimenti") {
                TextButton(onClick = onSeeAll) { Text("Vedi tutti") }
            }
        }
        items(currentPeriodTransactions.take(5), key = { "recent-${it.id}" }) { TransactionRow(it) }
    }

    openCategory?.let { label ->
        ModalBottomSheet(onDismissRequest = { openCategory = null }) {
            TransactionList(
                category = label,
                transactions = currentPeriodTransactions.filter { it.category == label },
                viewModel = viewModel,
                allCategories = allCategories
            )
        }
    }
}

@Composable
private fun PeriodSelector(label: String, isCurrent: Boolean, onPrev: () -> Unit, onNext: () -> Unit, onReset: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onPrev) { Icon(Icons.Default.ChevronLeft, contentDescription = "Periodo precedente") }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (isCurrent) {
                Text("Ciclo attuale", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            } else {
                Text(
                    "Torna al ciclo attuale",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp).clickable(onClick = onReset)
                )
            }
        }
        IconButton(onClick = onNext) { Icon(Icons.Default.ChevronRight, contentDescription = "Periodo successivo") }
    }
}

/** Card principale gialla con saldo del ciclo e anello di spesa. */
@Composable
private fun BalanceHero(income: Double, expenses: Double, saved: Double) {
    val remaining = income - expenses
    val spentRatio = if (income > 0) (expenses / income).toFloat() else if (expenses > 0) 1f else 0f
    val ink = Color(0xFF0A0A0A)

    FlatCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) {
        Row(modifier = Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Disponibile", style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.7f))
                Text(
                    (if (remaining < 0) "−" else "") + formatEuro(remaining),
                    style = MaterialTheme.typography.displaySmall,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (income > 0) "Hai speso il ${(spentRatio * 100).toInt()}% delle entrate"
                    else "Nessuna entrata registrata nel ciclo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.copy(alpha = 0.7f)
                )
                if (saved > 0.005) {
                    Text(
                        "Messi da parte: ${formatEuro(saved)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ink
                    )
                }
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
                ProgressRing(
                    progress = spentRatio,
                    modifier = Modifier.fillMaxSize(),
                    color = ink,
                    trackColor = ink.copy(alpha = 0.12f),
                    strokeWidth = 8.dp
                )
                Text("${(spentRatio * 100).toInt().coerceAtMost(999)}%", style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, amount: Double, icon: ImageVector, accent: Color, modifier: Modifier = Modifier) {
    FlatCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            Text(formatEuro(amount), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun InsightCard(text: String) {
    FlatCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun CategoryBreakdownCard(data: List<Pair<String, Double>>) {
    val palette = AppTheme.finance.chart
    // Mostra le prime 5 categorie, raggruppa il resto in "Altro"
    val shown = if (data.size > 6) data.take(5) + ("Altro" to data.drop(5).sumOf { it.second }) else data
    val total = shown.sumOf { it.second }

    FlatCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(120.dp)) {
                DonutChart(values = shown.map { it.second }, colors = palette, modifier = Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Totale", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatEuro(total).substringBefore(","), style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                shown.forEachIndexed { i, (name, value) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LegendDot(palette[i % palette.size])
                        Spacer(Modifier.width(8.dp))
                        Text(name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(value / total * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(label: String, amount: Double, budget: Double, onClick: () -> Unit) {
    val isIncome = amount > 0
    FlatCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryAvatar(label, isIncome = isIncome)
                Spacer(Modifier.width(12.dp))
                Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    formatSignedEuro(amount),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isIncome) AppTheme.finance.income else MaterialTheme.colorScheme.onSurface
                )
            }
            if (!isIncome && budget > 0) {
                val spent = abs(amount)
                val progress = (spent / budget).toFloat()
                val color = when {
                    progress > 1f -> AppTheme.finance.expense
                    progress > 0.8f -> AppTheme.finance.warning
                    else -> MaterialTheme.colorScheme.primary
                }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = color,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {}
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (spent > budget) "Budget superato di ${formatEuro(spent - budget)}"
                    else "Restano ${formatEuro(budget - spent)} su ${formatEuro(budget)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (spent > budget) AppTheme.finance.expense else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Suggerimenti calcolati sui dati reali del ciclo. */
private fun buildInsights(
    cycle: FinanceCycle,
    periodOffset: Int,
    income: Double,
    expenses: Double,
    expenseCategories: List<Pair<String, Double>>,
    categories: List<Category>,
): List<String> {
    val list = mutableListOf<String>()
    val remaining = income - expenses

    // la spesa giornaliera la calcola la card "Fino allo stipendio", tenendo conto delle uscite attese
    if (periodOffset == 0 && income > 0) {
        if (remaining <= 0) {
            list += "Hai già speso più di quanto è entrato in questo ciclo."
        }
    }

    expenseCategories.maxByOrNull { it.second }?.let { (name, value) ->
        if (expenses > 0) list += "$name è la tua spesa principale: ${(value / expenses * 100).toInt()}% delle uscite."
    }

    val over = expenseCategories.mapNotNull { (name, spent) ->
        val budget = categories.find { it.name == name }?.budget ?: 0.0
        if (budget > 0 && spent > budget) name else null
    }
    if (over.isNotEmpty()) list += "Budget superato in: ${over.joinToString(", ")}."

    return list
}

/** Una spesa divisa di cui aspetti la quota: "Mario ti deve 8,25 € · Planet Pizza". */
@Composable
private fun CreditRow(t: com.appgestionesoldi.Transaction, onSettle: () -> Unit) {
    com.appgestionesoldi.ui.components.FlatCard(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(
                    "${t.sharedWith ?: "Qualcuno"} ti deve ${com.appgestionesoldi.ui.formatEuro(t.sharedAmount)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "${t.description} · ${t.date}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            androidx.compose.material3.TextButton(onClick = onSettle) { Text("Saldato") }
        }
    }
}
