package com.appgestionesoldi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.ui.components.EmptyState
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.formatEuro

@Composable
fun AnalysisScreen(viewModel: FinanceViewModel) {
    val history by viewModel.historicalExpenses.collectAsState(initial = emptyList())
    val nonZero = history.filter { it.second > 0 }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Spese negli ultimi 6 cicli", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (nonZero.isEmpty()) {
            item {
                FlatCard(Modifier.fillMaxWidth()) {
                    EmptyState("Dati insufficienti", "Importa più movimenti per vedere l'andamento delle tue spese.", icon = Icons.Default.BarChart)
                }
            }
            return@LazyColumn
        }

        val avg = nonZero.sumOf { it.second } / nonZero.size
        val current = history.lastOrNull()?.second ?: 0.0
        val previous = history.getOrNull(history.size - 2)?.second ?: 0.0

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MetricTile("Media mensile", formatEuro(avg), Modifier.weight(1f))
                val delta = if (previous > 0) ((current - previous) / previous * 100).toInt() else null
                MetricTile(
                    "vs ciclo precedente",
                    delta?.let { (if (it > 0) "+" else "") + "$it%" } ?: "—",
                    Modifier.weight(1f)
                )
            }
        }

        item { SectionHeader("Andamento") }
        item { BarChartCard(history, avg) }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    FlatCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun BarChartCard(data: List<Pair<String, Double>>, average: Double) {
    val max = data.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(200.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                data.forEachIndexed { i, (label, amount) ->
                    val isCurrent = i == data.lastIndex
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            if (amount > 0) formatEuro(amount).substringBefore(",") else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(((amount / max).toFloat() * 0.85f).coerceAtLeast(0.02f))
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
                                )
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                data.forEachIndexed { i, (label, _) ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (i == data.lastIndex) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "In giallo il ciclo attuale · media ${formatEuro(average)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
