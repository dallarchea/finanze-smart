package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class TrendScaleTest {
    @Test
    fun `un picco isolato non schiaccia il grafico`() {
        assertEquals(6100.0, TrendScale.ceiling(listOf(3000.0, 3100.0, 2900.0, 12365.0)), 0.001)
    }

    @Test
    fun `senza picchi vale il massimo`() {
        assertEquals(3200.0, TrendScale.ceiling(listOf(3000.0, 3200.0)), 0.001)
    }

    @Test
    fun `lista vuota o tutta a zero`() {
        assertEquals(1.0, TrendScale.ceiling(emptyList()), 0.001)
        assertEquals(1.0, TrendScale.ceiling(listOf(0.0, 0.0)), 0.001)
    }
}
