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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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

@Composable
fun AnalysisScreen(viewModel: FinanceViewModel) {
    val historicalExpenses by viewModel.historicalExpenses.collectAsState(initial = emptyMap())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Andamento Spese", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Spese totali negli ultimi 6 cicli finanziari.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            if (historicalExpenses.values.all { it == 0.0 }) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text("Dati non sufficienti per generare un'analisi. Importa più transazioni.", modifier = Modifier.padding(16.dp))
                }
            } else {
                BarChartCard(data = historicalExpenses)
            }
        }
    }
}

@Composable
fun BarChartCard(data: Map<String, Double>) {
    Card(
        modifier = Modifier.fillMaxWidth().height(300.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Spese Mensili", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(16.dp))
            BarChart(data = data.toList(), modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun BarChart(data: List<Pair<String, Double>>, modifier: Modifier = Modifier) {
    val maxAmount = data.maxOfOrNull { pair -> pair.second } ?: 1.0
    val barColor = MaterialTheme.colorScheme.primary

    Row(modifier = modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        data.forEach { entry ->
            val (label, amount) = entry
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom, modifier = Modifier.weight(1f)) {
                val barHeight = (amount / maxAmount).toFloat()
                Text(text = "€${amount.toInt()}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth(0.6f).fillMaxHeight(barHeight).background(barColor, shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}