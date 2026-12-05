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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.ui.components.CategoryAvatar
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.CyclePace
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import com.appgestionesoldi.utils.FinancialReport
import com.appgestionesoldi.utils.PaceVerdict
import com.appgestionesoldi.utils.UpcomingForecast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val CycleInk = Color(0xFF0A0A0A)
private val shortDay = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
private val upcomingDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ITALIAN)

/** Scheda "Questo ciclo": come sta andando il ciclo e quanto resta da spendere. */
@Composable
fun CurrentCycleTab(report: FinancialReport, forecast: UpcomingForecast?, pace: CyclePace?) {
    val tips = report.tips.filter { it.aboutCurrentCycle }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (forecast != null) item { CycleSummaryCard(report, forecast) }
        if (pace != null) item { PaceCard(pace) }

        if (forecast != null && forecast.items.isNotEmpty()) {
            item { SectionHeader("Uscite in arrivo") }
            item { UpcomingList(forecast) }
        }

        if (report.categories.isNotEmpty()) {
            item { SectionHeader("Categorie: questo ciclo vs media") }
            item { CategoriesCard(report) }
        }

        if (report.oneOffs.isNotEmpty()) {
            item { SectionHeader("Spese straordinarie del ciclo") }
            item { OneOffsCard(report) }
        }

        if (tips.isNotEmpty()) {
            item { SectionHeader("Consigli per questo ciclo") }
            items(tips) { TipCard(it) }
        }
    }
}

@Composable
private fun CycleSummaryCard(report: FinancialReport, f: UpcomingForecast) {
    val free = f.freeToSpend
    val current = report.current
    val days = "mancano ${f.daysLeft} ${if (f.daysLeft == 1) "giorno" else "giorni"}"
    val dates = if (current != null) "${current.start.format(shortDay)} – ${current.end.format(shortDay)} · $days" else days
    FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) {
        Column(Modifier.padding(24.dp)) {
            Text(dates, style = MaterialTheme.typography.labelLarge, color = CycleInk.copy(alpha = 0.7f))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                SummaryFigure("Entrati", euro(f.income), Modifier.weight(1f))
                SummaryFigure("Spesi", euro(f.spent), Modifier.weight(1f))
                SummaryFigure("In arrivo", euro(f.upcomingTotal), Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
            Text("Disponibile fino allo stipendio", style = MaterialTheme.typography.labelLarge, color = CycleInk.copy(alpha = 0.7f))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    (if (free < 0) "−" else "") + euro(abs(free)),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = CycleInk,
                    modifier = Modifier.weight(1f)
                )
                if (free > 0) Text(
                    "${euro(f.dailyAllowance)} al giorno",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = CycleInk
                )
            }
            Text(
                when {
                    f.items.isEmpty() -> "Liberi da spendere: non ci sono altre uscite ricorrenti attese in questo ciclo."
                    free < 0 -> "Le uscite attese (${euro(f.upcomingTotal)}) superano quello che resta: rimanda le spese non necessarie."
                    else -> "Liberi da spendere, dopo ${euro(f.upcomingTotal)} di uscite già previste."
                },
                style = MaterialTheme.typography.bodySmall,
                color = CycleInk.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun SummaryFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = CycleInk.copy(alpha = 0.7f))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = CycleInk, maxLines = 1)
    }
}

@Composable
private fun PaceCard(pace: CyclePace) {
    val finance = AppTheme.finance
    val diff = euro(abs(pace.difference))
    val (text, color) = when (pace.verdict) {
        PaceVerdict.FASTER -> "Più veloce del solito: +$diff rispetto a questo punto del ciclo" to finance.expense
        PaceVerdict.IN_LINE -> "In linea con il solito" to MaterialTheme.colorScheme.onSurface
        PaceVerdict.SLOWER -> "Più lento del solito: −$diff" to finance.income
    }
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Ritmo di spesa", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.titleSmall, color = color)
            Text(
                "Spese ordinarie, al giorno ${pace.dayOfCycle} del ciclo.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UpcomingList(f: UpcomingForecast) {
    val finance = AppTheme.finance
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            f.items.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryAvatar(item.category, size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                item.isLate -> "attesa, non ancora arrivata"
                                item.expectedDate == LocalDate.now() -> "oggi"
                                else -> item.expectedDate.format(upcomingDay)
                            } + if (item.isPlanned) " · da accantonare" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isLate) finance.warning else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("−" + euro(item.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun OneOffsCard(report: FinancialReport) {
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            report.oneOffs.forEach { o ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryAvatar(o.category, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${o.category} · ${o.date.format(shortDay)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(euro(o.amount), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}
