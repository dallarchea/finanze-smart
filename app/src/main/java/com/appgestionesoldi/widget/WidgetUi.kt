package com.appgestionesoldi.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.appgestionesoldi.MainActivity
import com.appgestionesoldi.R
import com.appgestionesoldi.ui.formatEuro

/** Palette dell'app: giallo e verde, su bianco (chiaro) o nero (scuro). */
internal object WidgetColors {
    val surface = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF161616))
    val onSurface = ColorProvider(day = Color(0xFF0A0A0A), night = Color(0xFFF5F5F0))
    val muted = ColorProvider(day = Color(0xFF6B6B66), night = Color(0xFFA3A39C))
    val track = ColorProvider(day = Color(0xFFEDEDE8), night = Color(0xFF262624))
    val income = ColorProvider(day = Color(0xFF16A34A), night = Color(0xFF4ADE80))
    val expense = ColorProvider(day = Color(0xFFE5484D), night = Color(0xFFFF6B6B))
    val green = ColorProvider(day = Color(0xFF16A34A), night = Color(0xFF4ADE80))

    // Il riquadro giallo resta uguale nei due temi, come nella Panoramica
    val yellow = ColorProvider(Color(0xFFFACC15))
    val ink = ColorProvider(Color(0xFF0A0A0A))
    val inkMuted = ColorProvider(Color(0xB30A0A0A))
    val inkTrack = ColorProvider(Color(0x290A0A0A))
    val danger = ColorProvider(Color(0xFFB91C1C))
}

internal fun openAppAction(): Action = actionStartActivity<MainActivity>()

internal fun addMovementAction(context: Context): Action = actionStartActivity(
    Intent(context, MainActivity::class.java)
        .setAction(MainActivity.ACTION_ADD_MOVEMENT)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
)

/** "1.234,50 €", con il meno se negativo. */
internal fun balanceText(value: Double) = (if (value < -0.005) "−" else "") + formatEuro(value)

internal fun spentLine(s: WidgetSnapshot): String = when {
    s.income <= 0 && s.expenses <= 0 -> "Nessun movimento nel ciclo"
    // con lo storico: quanto puoi spendere al giorno dopo le uscite già previste
    s.income > 0 && s.forecast != null -> s.forecast.let { f ->
        val until = f.cycleEnd.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ITALIAN))
        if (f.freeToSpend > 0) "${formatEuro(f.dailyAllowance)} al giorno fino al $until"
        else "Uscite attese oltre il disponibile"
    }
    s.income <= 0 -> "Speso ${formatEuro(s.expenses)}"
    else -> "Speso il ${(s.spentRatio * 100).toInt()}% delle entrate"
}

/** Riquadro giallo con il disponibile del ciclo. */
@Composable
internal fun BalanceBlock(
    s: WidgetSnapshot,
    modifier: GlanceModifier = GlanceModifier,
    amountSize: TextUnit = 26.sp,
    showProgress: Boolean = true,
    footer: String? = spentLine(s),
) {
    Column(
        modifier = modifier.background(WidgetColors.yellow).cornerRadius(20.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Disponibile", style = TextStyle(color = WidgetColors.inkMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium))
        Text(
            balanceText(s.remaining),
            style = TextStyle(
                color = if (s.remaining < -0.005) WidgetColors.danger else WidgetColors.ink,
                fontSize = amountSize,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        if (showProgress) {
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = s.spentRatio.coerceIn(0f, 1f),
                modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
                color = if (s.spentRatio > 1f) WidgetColors.danger else WidgetColors.ink,
                backgroundColor = WidgetColors.inkTrack,
            )
        }
        if (footer != null) {
            Spacer(GlanceModifier.height(6.dp))
            Text(footer, style = TextStyle(color = WidgetColors.inkMuted, fontSize = 11.sp), maxLines = 1)
        }
    }
}

/** Pulsante giallo "+" che apre il modulo per un nuovo movimento. */
@Composable
internal fun AddButton(context: Context, size: Dp = 36.dp) {
    Box(
        modifier = GlanceModifier.size(size).background(WidgetColors.yellow).cornerRadius(size / 2)
            .clickable(addMovementAction(context)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(R.drawable.ic_widget_add),
            contentDescription = "Aggiungi movimento",
            modifier = GlanceModifier.size(size * 0.6f),
            colorFilter = ColorFilter.tint(WidgetColors.ink),
        )
    }
}

@Composable
internal fun AmountStat(label: String, value: Double, color: ColorProvider, modifier: GlanceModifier = GlanceModifier) {
    Column(modifier = modifier) {
        Text(label, style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp))
        Text(formatEuro(value), style = TextStyle(color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
internal fun PendingBadge(count: Int) {
    if (count <= 0) return
    Box(
        modifier = GlanceModifier.background(WidgetColors.green).cornerRadius(10.dp)
            .padding(horizontal = 8.dp, vertical = 3.dp).clickable(openAppAction()),
    ) {
        Text(
            if (count == 1) "1 da confermare" else "$count da confermare",
            style = TextStyle(color = ColorProvider(day = Color.White, night = Color(0xFF0A0A0A)), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
    }
}

@Composable
internal fun Gap(width: Dp = 0.dp, height: Dp = 0.dp) {
    Spacer(GlanceModifier.width(width).height(height))
}

