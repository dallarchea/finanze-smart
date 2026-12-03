package com.appgestionesoldi.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.ui.components.CategoryAvatar
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import com.appgestionesoldi.utils.UpcomingForecast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)

/** "Fino allo stipendio": quanto puoi spendere davvero dopo le uscite già previste, e quali sono. */
@Composable
fun UpcomingCard(f: UpcomingForecast) {
    val finance = AppTheme.finance
    var expanded by remember { mutableStateOf(false) }
    val free = f.freeToSpend
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Fino allo stipendio · ${f.daysLeft} ${if (f.daysLeft == 1) "giorno" else "giorni"}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    (if (free < 0) "−" else "") + euro(free),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (free < 0) finance.expense else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (free > 0) Text(
                    "${euro(f.dailyAllowance)} al giorno",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = finance.income
                )
            }
            Text(
                when {
                    f.items.isEmpty() -> "Liberi da spendere: non ci sono altre uscite ricorrenti attese in questo ciclo."
                    free < 0 -> "Le uscite attese (${euro(f.upcomingTotal)}) superano quello che resta: rimanda le spese non necessarie."
                    else -> "Liberi da spendere, dopo ${euro(f.upcomingTotal)} di uscite già previste."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (f.items.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                val shown = if (expanded) f.items else f.items.take(4)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                    shown.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryAvatar(item.category, size = 32.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    when {
                                        item.isLate -> "attesa, non ancora arrivata"
                                        item.expectedDate == LocalDate.now() -> "oggi"
                                        else -> item.expectedDate.format(dayFormat)
                                    } + if (item.isPlanned) " · da accantonare" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.isLate) finance.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("−" + euro(item.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (f.items.size > 4) {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (expanded) "Mostra meno" else "Tutte le ${f.items.size} uscite previste")
                    }
                }
            }
        }
    }
}
