package com.appgestionesoldi.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.ui.formatSignedEuro
import kotlinx.coroutines.flow.first

/** Base comune: legge i dati del ciclo corrente e li tiene aggiornati finché il widget è attivo. */
abstract class FinanceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.observe(context)
        val initial = data.first()
        provideContent {
            val snapshot by data.collectAsState(initial)
            Content(snapshot)
        }
    }

    @Composable
    abstract fun Content(s: WidgetSnapshot)
}

// ---------------------------------------------------------------------------
// Piccolo (2×1, ridimensionabile a 2×2): solo il disponibile
// ---------------------------------------------------------------------------

class BalanceWidget : FinanceWidget() {
    @Composable
    override fun Content(s: WidgetSnapshot) {
        val height = LocalSize.current.height
        BalanceBlock(
            s,
            modifier = GlanceModifier.fillMaxSize().clickable(openAppAction()),
            amountSize = if (height >= 90.dp) 28.sp else 22.sp,
            showProgress = height >= 90.dp,
            footer = if (height >= 130.dp) spentLine(s) else null,
        )
    }
}

// ---------------------------------------------------------------------------
// Medio (4×2): disponibile, entrate/uscite e pulsante per aggiungere
// ---------------------------------------------------------------------------

class SummaryWidget : FinanceWidget() {
    @Composable
    override fun Content(s: WidgetSnapshot) {
        val context = LocalContext.current
        Row(
            modifier = GlanceModifier.fillMaxSize().background(WidgetColors.surface).cornerRadius(24.dp)
                .padding(8.dp).clickable(openAppAction()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BalanceBlock(
                s,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                footer = if (s.pendingCount > 0) pendingLine(s.pendingCount) else spentLine(s),
            )
            Column(
                modifier = GlanceModifier.width(112.dp).fillMaxHeight().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            ) {
                AmountStat("Entrate", s.income, WidgetColors.income)
                Gap(height = 6.dp)
                AmountStat("Uscite", s.expenses, WidgetColors.expense)
                Column(modifier = GlanceModifier.defaultWeight()) {}
                Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    AddButton(context)
                }
            }
        }
    }
}

private fun pendingLine(count: Int) = if (count == 1) "1 pagamento da confermare" else "$count pagamenti da confermare"

// ---------------------------------------------------------------------------
// Grande (4×3 – 4×4): riepilogo, categorie principali e ultimi movimenti
// ---------------------------------------------------------------------------

class DetailWidget : FinanceWidget() {
    @Composable
    override fun Content(s: WidgetSnapshot) {
        val context = LocalContext.current
        val height = LocalSize.current.height
        // Spazio disponibile sotto il riepilogo: decide quante righe mostrare
        val showRecent = height >= 400.dp
        val categoryRows = if (height >= 300.dp) 3 else 2

        Column(
            modifier = GlanceModifier.fillMaxSize().background(WidgetColors.surface).cornerRadius(24.dp)
                .padding(12.dp).clickable(openAppAction()),
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("Ciclo attuale", style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp))
                    Text(s.periodLabel, style = TextStyle(color = WidgetColors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                }
                PendingBadge(s.pendingCount)
                Gap(width = 8.dp)
                AddButton(context, size = 34.dp)
            }
            Gap(height = 10.dp)
            BalanceBlock(s, modifier = GlanceModifier.fillMaxWidth(), amountSize = 28.sp)
            Row(modifier = GlanceModifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp)) {
                AmountStat("Entrate", s.income, WidgetColors.income, GlanceModifier.defaultWeight())
                AmountStat("Uscite", s.expenses, WidgetColors.expense, GlanceModifier.defaultWeight())
                if (s.saved > 0.005) AmountStat("Messi da parte", s.saved, WidgetColors.onSurface, GlanceModifier.defaultWeight())
            }

            // Glance accetta al massimo 10 elementi per colonna: ogni sezione è un blocco a sé
            if (s.topCategories.isNotEmpty()) {
                Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 12.dp)) {
                    SectionTitle("Dove vanno i soldi")
                    s.topCategories.take(categoryRows).forEach { (name, value) ->
                        CategoryLine(name, value, if (s.expenses > 0) (value / s.expenses).toFloat() else 0f)
                    }
                }
            }

            if (showRecent && s.recent.isNotEmpty()) {
                Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
                    SectionTitle("Ultimi movimenti")
                    s.recent.take(if (height >= 460.dp) 4 else 3).forEach { t ->
                        Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp, horizontal = 4.dp)) {
                            Text(
                                t.description,
                                style = TextStyle(color = WidgetColors.onSurface, fontSize = 13.sp),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight()
                            )
                            Gap(width = 8.dp)
                            Text(
                                formatSignedEuro(t.amount),
                                style = TextStyle(
                                    color = if (t.amount > 0) WidgetColors.income else WidgetColors.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SectionTitle(text: String) {
        Text(
            text,
            style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp, fontWeight = FontWeight.Medium),
            modifier = GlanceModifier.padding(start = 4.dp, bottom = 4.dp)
        )
    }

    @Composable
    private fun CategoryLine(name: String, value: Double, share: Float) {
        Column(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp)) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Text(name, style = TextStyle(color = WidgetColors.onSurface, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(formatEuro(value), style = TextStyle(color = WidgetColors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium))
            }
            Gap(height = 3.dp)
            LinearProgressIndicator(
                progress = share.coerceIn(0f, 1f),
                modifier = GlanceModifier.fillMaxWidth().height(4.dp).cornerRadius(2.dp),
                color = WidgetColors.green,
                backgroundColor = WidgetColors.track,
            )
        }
    }
}

// ---------------------------------------------------------------------------

class BalanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BalanceWidget()
}

class SummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SummaryWidget()
}

class DetailWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DetailWidget()
}

/** Aggiorna tutti i widget sulla home (dopo un import, una conferma, un cambio di impostazioni…). */
object FinanceWidgets {
    suspend fun refresh(context: Context) {
        runCatching {
            BalanceWidget().updateAll(context)
            SummaryWidget().updateAll(context)
            DetailWidget().updateAll(context)
        }
    }
}
