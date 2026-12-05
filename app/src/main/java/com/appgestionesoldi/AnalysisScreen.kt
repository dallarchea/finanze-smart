package com.appgestionesoldi.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appgestionesoldi.utils.TrendScale
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.ui.components.CategoryAvatar
import com.appgestionesoldi.ui.components.EmptyState
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.components.LegendDot
import com.appgestionesoldi.ui.components.ProgressRing
import com.appgestionesoldi.ui.components.SectionHeader
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.ui.theme.AppTheme
import com.appgestionesoldi.utils.CycleSummary
import com.appgestionesoldi.utils.FinancialAnalysis
import com.appgestionesoldi.utils.FinancialAnalysis.euro
import com.appgestionesoldi.utils.FinancialAnalysis.pct
import com.appgestionesoldi.utils.FinancialRatio
import com.appgestionesoldi.utils.FinancialReport
import com.appgestionesoldi.utils.PriceChange
import com.appgestionesoldi.utils.SavingTip
import com.appgestionesoldi.utils.TipLevel
import kotlin.math.abs

private val Ink = Color(0xFF0A0A0A)

/** Statistiche, indici di bilancio, consigli per risparmiare e report condivisibile. */
@Composable
fun AnalysisScreen(viewModel: FinanceViewModel) {
    val report by viewModel.financialReport.collectAsState(initial = null)
    val priceChanges by viewModel.priceChanges.collectAsState(initial = emptyList())
    val forecast by viewModel.upcoming.collectAsState(initial = null)
    val pace by viewModel.cyclePace.collectAsState(initial = null)
    var tab by rememberSaveable { mutableStateOf(StatsTab.CURRENT) }
    // qui, non dentro la scheda: così restano scelti anche cambiando scheda
    var months by rememberSaveable { mutableStateOf(6) }
    var showAllTips by rememberSaveable { mutableStateOf(false) }

    val r = report
    if (r == null) return
    if (!r.hasEnoughData) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp)
        ) {
            item {
                FlatCard(Modifier.fillMaxWidth()) {
                    EmptyState(
                        "Dati insufficienti",
                        "Importa almeno un mese di movimenti per vedere statistiche, indici e consigli.",
                        icon = Icons.Default.BarChart
                    )
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatsTab.values().forEach { t ->
                FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label) })
            }
        }
        when (tab) {
            StatsTab.CURRENT -> CurrentCycleTab(r, forecast, pace)
            StatsTab.HISTORY -> HistoryTab(
                r, priceChanges,
                months = months, onMonthsChange = { months = it },
                showAllTips = showAllTips, onShowAllTipsChange = { showAllTips = it },
            )
        }
    }
}

private enum class StatsTab(val label: String) { CURRENT("Questo ciclo"), HISTORY("Ultimi mesi") }

@Composable
private fun HistoryTab(
    r: FinancialReport,
    priceChanges: List<PriceChange>,
    months: Int,
    onMonthsChange: (Int) -> Unit,
    showAllTips: Boolean,
    onShowAllTipsChange: (Boolean) -> Unit,
) {
    val subtitle = "Ultimi ${r.monthsAnalyzed} ${if (r.monthsAnalyzed == 1) "ciclo chiuso" else "cicli chiusi"}"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { DiagnosisCard(r) }
        item { KpiGrid(r) }

        item {
            SectionHeader("Andamento") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 12).forEach { m ->
                        FilterChip(selected = months == m, onClick = { onMonthsChange(m) }, label = { Text("$m mesi") })
                    }
                }
            }
        }
        item { TrendCard(r.cycles.filter { !it.isCurrent }.takeLast(months), r) }

        val historyTips = r.tips.filter { !it.aboutCurrentCycle }
        if (historyTips.isNotEmpty()) {
            item { SectionHeader("Consigli per risparmiare") }
            val tips = if (showAllTips) historyTips else historyTips.take(4)
            items(tips) { TipCard(it) }
            if (historyTips.size > 4) {
                item {
                    TextButton(onClick = { onShowAllTipsChange(!showAllTips) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (showAllTips) "Mostra meno" else "Mostra tutti i ${historyTips.size} consigli")
                    }
                }
            }
        }

        if (priceChanges.isNotEmpty()) {
            item { SectionHeader("Aumenti di prezzo") }
            item { PriceChangesCard(priceChanges) }
        }

        item { SectionHeader("Indici") }
        item {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { RatiosCard(r) }

        if (r.recurring.isNotEmpty()) {
            item { SectionHeader("Spese ricorrenti") }
            item { RecurringCard(r) }
        }

        if (r.topMerchants.isNotEmpty()) {
            item { SectionHeader("Dove spendi di più") }
            item { MerchantsCard(r) }
        }

        item { SectionHeader("Report") }
        item { ReportCard(r) }
    }
}

// --------------------------------------------------------------------------- Diagnosi

@Composable
private fun DiagnosisCard(r: FinancialReport) {
    val d = r.diagnosis
    FlatCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Diagnosi del bilancio", style = MaterialTheme.typography.labelLarge, color = Ink.copy(alpha = 0.7f))
                    Text(d.verdict, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Ink)
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
                    ProgressRing(
                        progress = d.score / 100f,
                        modifier = Modifier.fillMaxSize(),
                        color = Ink,
                        trackColor = Ink.copy(alpha = 0.12f),
                        strokeWidth = 8.dp
                    )
                    Text("${d.score}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Ink)
                }
            }
            if (d.summary.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(d.summary, style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Analisi su ${r.monthsAnalyzed} ${if (r.monthsAnalyzed == 1) "ciclo chiuso" else "cicli chiusi"} · punteggio su 100",
                style = MaterialTheme.typography.labelSmall,
                color = Ink.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun KpiGrid(r: FinancialReport) {
    val finance = AppTheme.finance
    val net = r.avgIncome - r.avgExpenses
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kpi("Entrate medie", euro(r.avgIncome), "al mese", finance.income, Modifier.weight(1f))
            Kpi("Uscite medie", euro(r.avgExpenses), "al mese", finance.expense, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kpi(
                "Margine medio",
                (if (net < 0) "−" else "+") + euro(net),
                "al mese",
                if (net < 0) finance.expense else finance.income,
                Modifier.weight(1f)
            )
            Kpi(
                "Tasso di risparmio",
                r.savingsRate?.let { pct(it) } ?: "—",
                "obiettivo 20%",
                if ((r.savingsRate ?: 0.0) >= 0.2) finance.income else if ((r.savingsRate ?: 0.0) < 0) finance.expense else finance.warning,
                Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun Kpi(label: String, value: String, caption: String, color: Color, modifier: Modifier = Modifier) {
    FlatCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// --------------------------------------------------------------------------- Andamento

@Composable
private fun TrendCard(cycles: List<CycleSummary>, r: FinancialReport) {
    val finance = AppTheme.finance
    val ceiling = TrendScale.ceiling(cycles.flatMap { listOf(it.income, it.expenses) })
    val compact = cycles.size > 6
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(200.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                cycles.forEach { c ->
                    Row(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Bar(c.income, ceiling, true, finance.income.copy(alpha = 0.85f), Modifier.weight(1f))
                        Bar(c.expenses, ceiling, !compact || c.expenses > ceiling * 1.0001,finance.expense.copy(alpha = 0.85f), Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (cycles.size > 6) 4.dp else 10.dp)) {
                cycles.forEach { c ->
                    Text(
                        if (cycles.size > 6) c.label.take(1) else c.label,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LegendDot(finance.income); Spacer(Modifier.width(6.dp))
                Text("Entrate", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(14.dp))
                LegendDot(finance.expense); Spacer(Modifier.width(6.dp))
                Text("Uscite", style = MaterialTheme.typography.labelMedium)
            }
            r.expenseTrend?.let { t ->
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (t >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                        contentDescription = null,
                        tint = if (t > 0.05) finance.expense else finance.income,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Spese dell'ultimo trimestre: ${if (t >= 0) "+" else "−"}${pct(abs(t))} rispetto al precedente",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            // migliore e peggiore tra i cicli che si vedono nel grafico
            val shown = cycles.filter { it.hasData && it.income > 0 }
            val best = shown.maxByOrNull { it.net }
            val worst = shown.minByOrNull { it.net }
            if (best != null && worst != null && best != worst) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Mese migliore: ${best.label} (${signed(best.net)}) · peggiore: ${worst.label} (${signed(worst.net)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Bar(value: Double, ceiling: Double, showAmount: Boolean, color: Color, modifier: Modifier) {
    val over = value > ceiling * 1.0001
    val fraction = (minOf(value, ceiling) / ceiling).toFloat().coerceIn(0.015f, 1f)
    Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight((1f - fraction).coerceAtLeast(0.001f)))
        // il testo occupa sempre la stessa altezza, così le barre restano confrontabili
        Text(
            if (showAmount && value > 0) abbreviateAmount(value) else " ",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            Modifier
                .fillMaxWidth()
                .weight(fraction)
                .background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
        ) {
            if (over) {
                // segno di taglio: la barra è più alta della scala
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.surface)
                )
            }
        }
    }
}

/** Importo breve per le barre: 3,1k invece di 3.120 €. */
private fun abbreviateAmount(v: Double): String =
    if (v >= 1000) String.format(java.util.Locale.ITALIAN, "%.1fk", v / 1000) else String.format(java.util.Locale.ITALIAN, "%.0f", v)

private fun signed(v: Double) = (if (v < 0) "−" else "+") + euro(v)

// --------------------------------------------------------------------------- Consigli

@Composable
internal fun TipCard(tip: SavingTip) {
    val finance = AppTheme.finance
    val (icon, tint) = when (tip.level) {
        TipLevel.WARNING -> Icons.Default.WarningAmber to finance.expense
        TipLevel.SUGGESTION -> Icons.Default.Lightbulb to finance.warning
        TipLevel.POSITIVE -> Icons.Default.CheckCircle to finance.income
    }
    FlatCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp)) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tip.title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(tip.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                tip.yearlySaving?.takeIf { it >= 10 }?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Fino a ${euro(it)} l'anno",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- Indici

@Composable
private fun RatiosCard(r: FinancialReport) {
    val finance = AppTheme.finance
    val ratios = r.ratios.filterNot { it.shownInKpi }
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ratios.forEach { ratio ->
                val color = if (ratio.isHealthy) finance.income else finance.expense
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ratio.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(pct(ratio.value), style = MaterialTheme.typography.titleSmall, color = color)
                    }
                    Spacer(Modifier.height(6.dp))
                    // la barra arriva al doppio dell'obiettivo, così l'obiettivo è a metà
                    LinearProgressIndicator(
                        progress = { (ratio.value / (ratio.target * 2)).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${if (ratio.higherIsBetter) "Obiettivo: almeno" else "Soglia: massimo"} ${pct(ratio.target)} · ${ratio.explanation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StructureContent(r)
        }
    }
}

// --------------------------------------------------------------------------- Struttura

@Composable
private fun StructureContent(r: FinancialReport) {
    val finance = AppTheme.finance
    Column {
        Text("Costi fissi e variabili (media mensile)", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        val total = (r.fixedMonthly + r.variableMonthly).takeIf { it > 0 } ?: 1.0
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) {
            if (r.fixedMonthly > 0) Box(Modifier.weight((r.fixedMonthly / total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            if (r.variableMonthly > 0) Box(Modifier.weight((r.variableMonthly / total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(MaterialTheme.colorScheme.secondary))
        }
        Spacer(Modifier.height(8.dp))
        Row {
            LegendLine(MaterialTheme.colorScheme.primary, "Fissi", "${euro(r.fixedMonthly)} · ${pct(r.fixedMonthly / total)}", Modifier.weight(1f))
            LegendLine(MaterialTheme.colorScheme.secondary, "Variabili", "${euro(r.variableMonthly)} · ${pct(r.variableMonthly / total)}", Modifier.weight(1f))
        }

        r.split?.let { s ->
            Spacer(Modifier.height(20.dp))
            Text("Regola 50/30/20 sulle entrate", style = MaterialTheme.typography.titleSmall)
            Text(
                "Una guida diffusa: 50% necessità, 30% desideri, 20% risparmio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            SplitRow("Necessità", s.needs, 0.50, higherIsBetter = false, finance.expense, finance.income)
            SplitRow("Desideri", s.wants, 0.30, higherIsBetter = false, finance.expense, finance.income)
            SplitRow("Risparmio", s.savings, 0.20, higherIsBetter = true, finance.expense, finance.income)
        }
    }
}

@Composable
private fun LegendLine(color: Color, label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        LegendDot(color)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SplitRow(label: String, value: Double, target: Double, higherIsBetter: Boolean, bad: Color, good: Color) {
    val ok = if (higherIsBetter) value >= target else value <= target
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(92.dp))
        LinearProgressIndicator(
            progress = { value.toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (ok) good else bad,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "${if (value < 0) "−" else ""}${pct(abs(value))} / ${pct(target)}",
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) good else bad,
            modifier = Modifier.width(84.dp),
            textAlign = TextAlign.End
        )
    }
}

// --------------------------------------------------------------------------- Categorie, ricorrenti, esercenti

@Composable
internal fun CategoriesCard(r: FinancialReport) {
    val finance = AppTheme.finance
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            r.categories.take(10).forEach { c ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryAvatar(c.name, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Media ${euro(c.average)}/mese · ${pct(c.share)} delle uscite",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(euro(c.current), style = MaterialTheme.typography.titleSmall)
                        if (c.current - c.currentOrdinary > 1) {
                            Text(
                                "di cui ${euro(c.current - c.currentOrdinary)} straord.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (c.isOnlyExtraordinary) {
                            Text(
                                "straordinaria",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        c.deltaPercent?.let { d ->
                            Text(
                                (if (d > 0) "+" else "") + "$d%",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    d > 15 -> finance.expense
                                    d < -15 -> finance.income
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
            Text(
                "A destra quanto hai speso nel ciclo attuale; la variazione rispetto alla media dei cicli chiusi esclude le spese straordinarie.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun RecurringCard(r: FinancialReport) {
    val total = r.recurring.sumOf { it.monthly }
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            r.recurring.take(10).forEach { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryAvatar(e.category, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.category} · presente in ${e.months} mesi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${formatEuro(e.monthly)}/mese", style = MaterialTheme.typography.titleSmall)
                        Text("${euro(e.yearly)}/anno", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                "Totale: ${euro(total)} al mese, ${euro(total * 12)} l'anno",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

/** Pagamenti ricorrenti aumentati di recente: quanto costano in più in un anno. */
@Composable
private fun PriceChangesCard(changes: List<PriceChange>) {
    val finance = AppTheme.finance
    val dayMonth = java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ITALIAN)
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            changes.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryAvatar(c.category, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatEuro(c.oldAmount)} → ${formatEuro(c.newAmount)} dal ${c.since.format(dayMonth)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("+${pct(c.percent)}", style = MaterialTheme.typography.titleSmall, color = finance.expense)
                        Text("+${euro(c.yearlyImpact)}/anno", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                "Controlla se puoi passare a un piano più economico o disdire quello che usi poco.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun MerchantsCard(r: FinancialReport) {
    val max = r.topMerchants.maxOf { it.total }
    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            r.topMerchants.forEach { m ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text(euro(m.total), style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (m.total / max).toFloat() },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        drawStopIndicator = {},
                    )
                    Text(
                        "${m.count} ${if (m.count == 1) "movimento" else "movimenti"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------------------------- Report

@Composable
private fun ReportCard(r: FinancialReport) {
    val context = LocalContext.current
    val options = listOfNotNull(
        r.cycles.lastOrNull()?.let { "Ciclo attuale" to it },
        r.cycles.dropLast(1).lastOrNull { it.hasData }?.let { "Ciclo precedente" to it },
    )
    var selected by remember { mutableStateOf(0) }
    val (_, cycle) = options.getOrNull(selected) ?: return
    val finance = AppTheme.finance

    FlatCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { i, (label, _) ->
                    FilterChip(selected = selected == i, onClick = { selected = i }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(12.dp))
            ReportLine("Entrate", euro(cycle.income), finance.income)
            ReportLine("Uscite", euro(cycle.expenses), finance.expense)
            ReportLine("Saldo", signed(cycle.net), if (cycle.net < 0) finance.expense else finance.income)
            if (cycle.saved > 0.005) ReportLine("Messi da parte", euro(cycle.saved), MaterialTheme.colorScheme.onSurface)
            if (r.avgExpenses > 0) {
                val delta = (cycle.expenses - r.avgExpenses) / r.avgExpenses
                ReportLine(
                    "Uscite vs media",
                    (if (delta >= 0) "+" else "−") + pct(abs(delta)),
                    if (delta > 0.1) finance.expense else MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Report Finanze Smart")
                        .putExtra(Intent.EXTRA_TEXT, FinancialAnalysis.reportText(r, cycle))
                    context.startActivity(Intent.createChooser(send, "Condividi report"))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Condividi report")
            }
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = color)
    }
}
