package com.appgestionesoldi.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.ui.components.TransactionList

@Composable
fun DashboardScreen(
    viewModel: FinanceViewModel,
    cycle: FinanceCycle,
    periodOffset: Int,
    currentPeriodTransactions: List<Transaction>,
    categories: List<Pair<String, Double>>
) {
    val insights = listOf(
        "Budget residuo: € 820,00",
        "Spesa maggiore: Ristoranti 24%",
        "Suggerimento IA: riduci i piccoli pagamenti ricorrenti del 10%"
    )

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Periodo finanziario corrente", style = MaterialTheme.typography.labelMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = { viewModel.changePeriod(-1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Precedente")
                        }
                        Text(
                            cycle.currentPeriodLabel(periodOffset),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center
                        )
                        IconButton(onClick = { viewModel.changePeriod(1) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Successivo")
                        }
                    }

                    val expenses = currentPeriodTransactions.filter { it.amount < 0 }.sumOf { kotlin.math.abs(it.amount) }
                    val income = currentPeriodTransactions.filter { it.amount > 0 }.sumOf { it.amount }
                    val remaining = income - expenses
                    Text("Entrate totali: € ${String.format("%.2f", income)} | Residuo: € ${String.format("%.2f", remaining)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            val expenses = currentPeriodTransactions.filter { it.amount < 0 }.sumOf { kotlin.math.abs(it.amount) }
            val income = currentPeriodTransactions.filter { it.amount > 0 }.sumOf { it.amount }
            val remaining = income - expenses
            val percentage = if (income > 0) ((expenses / income) * 100).toInt() else 0

            DashboardCard(
                title = "Budget Residuo",
                value = "€ ${String.format("%.2f", remaining)}",
                subtitle = "Hai speso il $percentage% delle tue entrate"
            )
        }

        item {
            DashboardCard(title = "Info Ciclo", value = "${currentPeriodTransactions.size} Transazioni", subtitle = "Nel periodo selezionato")
        }

        item {
            Text("Insight IA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            insights.forEach { insight ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("  $insight", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        item {
            Text("Distribuzione categorie", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val expenseCategories = categories.filter { it.second < 0 }.map { it.first to kotlin.math.abs(it.second) }
            if (expenseCategories.isNotEmpty()) {
                PieChartCard(data = expenseCategories)
            } else {
                Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("Nessuna spesa registrata in questo periodo.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        items(categories) { (label, amount) ->
            CategoryCard(label = label, amount = amount, transactions = currentPeriodTransactions.filter { it.category == label }, viewModel = viewModel)
        }
    }
}

@Composable
fun DashboardCard(title: String, value: String, subtitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PieChartCard(data: List<Pair<String, Double>>) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PieChart(
                data = data,
                modifier = Modifier.size(120.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Legend(data = data, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun PieChart(
    data: List<Pair<String, Double>>,
    modifier: Modifier = Modifier
) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFFF48FB1), // rosa
        Color(0xFF81D4FA), // azzurro
        Color(0xFFA5D6A7), // verde chiaro
        Color(0xFFFFCC80)  // arancione
    )

    val total = data.sumOf { it.second }
    var startAngle = -90f

    Canvas(modifier = modifier) {
        data.forEachIndexed { index, item ->
            val sweepAngle = (item.second / total * 360).toFloat()
            drawArc(
                color = colors[index % colors.size],
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                style = Stroke(width = 35f)
            )
            startAngle += sweepAngle
        }
    }
}

@Composable
fun Legend(data: List<Pair<String, Double>>, modifier: Modifier = Modifier) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFFF48FB1),
        Color(0xFF81D4FA),
        Color(0xFFA5D6A7),
        Color(0xFFFFCC80)
    )
    val total = data.sumOf { it.second }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        data.forEachIndexed { index, item ->
            val percentage = (item.second / total * 100).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors[index % colors.size])
                ) { /* drawArc was here */ }
                Text(" ${item.first} ($percentage%)", style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryCard(label: String, amount: Double, transactions: List<Transaction>, viewModel: FinanceViewModel) {
    var expanded by remember { mutableStateOf(false) }
    var showTransactions by remember { mutableStateOf(false) }

    val icon = when (label) {
        "Casa", "Affitto" -> Icons.Default.Home
        "Ristoranti" -> Icons.Default.Restaurant
        "Trasporti" -> Icons.Default.DirectionsCar
        "Benessere" -> Icons.Default.Favorite
        "Entrate" -> Icons.Default.Add
        else -> Icons.Default.Category
    }

    val isPositive = amount > 0
    val amountColor = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val amountText = if (isPositive) "+ € ${String.format("%.2f", amount)}" else "- € ${String.format("%.2f", kotlin.math.abs(amount))}"

    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val categoryInfo = allCategories.find { it.name == label }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .animateContentSize(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = label,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .weight(1f),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }
            if (categoryInfo?.budget != null && categoryInfo.budget > 0 && !isPositive) {
                val spent = kotlin.math.abs(amount)
                val progress = (spent / categoryInfo.budget).toFloat().coerceIn(0f, 1f)
                val progressColor = when {
                    progress > 0.9 -> MaterialTheme.colorScheme.error
                    progress > 0.7 -> Color(0xFFFFA726) // Amber
                    else -> MaterialTheme.colorScheme.primary
                }

                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = progressColor
                )
                Text("Speso ${String.format("%.2f", spent)} di ${String.format("%.2f", categoryInfo.budget)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                androidx.compose.material3.Button(
                    onClick = { showTransactions = true },
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text("Vedi transazioni")
                }
            }
        }
    }

    if (showTransactions) {
        ModalBottomSheet(
            onDismissRequest = { showTransactions = false }
        ) {
            TransactionList(category = label, transactions = transactions, viewModel = viewModel, allCategories = allCategories)
        }
    }
}