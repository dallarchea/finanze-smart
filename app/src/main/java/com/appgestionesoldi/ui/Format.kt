package com.appgestionesoldi.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

private val euroFormat: NumberFormat = NumberFormat.getCurrencyInstance(Locale.ITALY).apply {
    currency = Currency.getInstance("EUR")
}

/** 1234.5 → "1.234,50 €" */
fun formatEuro(amount: Double): String = euroFormat.format(abs(amount))

private val euroRoundedFormat: NumberFormat = NumberFormat.getCurrencyInstance(Locale.ITALY).apply {
    currency = Currency.getInstance("EUR")
    maximumFractionDigits = 0
    minimumFractionDigits = 0
}

/** Arrotondato all'euro: 1351.6 → "1.352 €" */
fun formatEuroRounded(amount: Double): String = euroRoundedFormat.format(Math.round(abs(amount)).toDouble())

/** Con segno: "+1.234,50 €" / "−12,00 €" */
fun formatSignedEuro(amount: Double): String =
    (if (amount >= 0) "+" else "−") + formatEuro(amount)

fun categoryIcon(name: String): ImageVector = when (name.lowercase()) {
    "casa" -> Icons.Default.Home
    "affitto" -> Icons.Default.Key
    "ristoranti" -> Icons.Default.Restaurant
    "trasporti" -> Icons.Default.DirectionsCar
    "benessere" -> Icons.Default.Favorite
    "spesa" -> Icons.Default.ShoppingCart
    "entrate" -> Icons.Default.TrendingUp
    "risparmi" -> Icons.Default.Savings
    "giroconti" -> Icons.Default.SwapHoriz
    "interessi" -> Icons.Default.Percent
    "bollette" -> Icons.Default.Bolt
    "shopping" -> Icons.Default.ShoppingBag
    "tempo libero" -> Icons.Default.Celebration
    "abbonamenti" -> Icons.Default.Subscriptions
    "rate e prestiti" -> Icons.Default.AccountBalance
    "contanti" -> Icons.Default.Payments
    "tasse e commissioni" -> Icons.Default.Receipt
    else -> Icons.Default.Category
}
