package com.appgestionesoldi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.ui.theme.AppGestioneSoldiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppGestioneSoldiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FinanceApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceApp() {
    val cycle = FinanceCycle(salaryDay = 27, monthlyBudget = 2500.0)
    val insights = listOf(
        "Budget residuo: € 820,00",
        "Spesa maggiore: Ristoranti 24%",
        "Suggerimento IA: riduci i piccoli pagamenti ricorrenti del 10%"
    )
    val categories = listOf(
        "Casa" to 420.0,
        "Ristoranti" to 310.0,
        "Trasporti" to 180.0,
        "Benessere" to 140.0
    )

    var selectedTab by remember { mutableStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Finanze Smart") },
                actions = {
                    Icon(Icons.Default.Settings, contentDescription = null)
                }
            )
        },
        bottomBar = {
            NavigationBar {
                listOf("Dashboard", "Spese", "AI").forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                when (label) {
                                    "Dashboard" -> Icons.Default.PieChart
                                    "Spese" -> Icons.Default.CalendarToday
                                    else -> Icons.Default.Analytics
                                },
                                contentDescription = null
                            )
                        },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Periodo finanziario corrente", style = MaterialTheme.typography.labelMedium)
                        Text(cycle.currentPeriodLabel(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text("Budget totale: € ${String.format("%.2f", cycle.monthlyBudget)}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            item {
                DashboardCard(title = "Budget residuo", value = "€ 820,00", subtitle = "Hai speso il 67% del budget")
            }

            item {
                DashboardCard(title = "AI Advisor", value = "Consigli attivi", subtitle = "Analisi automatica del tuo ciclo di spesa")
            }

            item {
                Text("Insight IA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                insights.forEach { insight ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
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
            }

            items(categories) { (label, amount) ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label)
                            Text("€ ${String.format("%.2f", amount)}")
                        }
                        HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardCard(title: String, value: String, subtitle: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
