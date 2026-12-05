package com.appgestionesoldi.utils

/** Scala dei grafici: un picco isolato non deve schiacciare tutti gli altri valori. */
object TrendScale {
    /** Massimo del grafico: il valore più alto, ma non oltre il doppio della mediana dei valori positivi. */
    fun ceiling(values: List<Double>): Double {
        val positive = values.filter { it > 0 }.sorted()
        if (positive.isEmpty()) return 1.0
        val mid = positive.size / 2
        val median = if (positive.size % 2 == 1) positive[mid] else (positive[mid - 1] + positive[mid]) / 2
        return minOf(positive.last(), 2 * median)
    }
}
