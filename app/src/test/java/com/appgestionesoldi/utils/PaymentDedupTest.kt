package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentDedupTest {
    @Test
    fun `nome troncato dalla banca e nome intero del wallet sono lo stesso esercente`() {
        assertTrue(PaymentDedup.sameMerchant("PLANET PI", "PLANET PIZZA"))
        assertTrue(PaymentDedup.sameMerchant("CARTOLIBRERIA FOLLINA ", "CARTOLIBR"))
        assertTrue(PaymentDedup.sameMerchant("Bar  Centrale", "bar centrale"))
    }

    @Test
    fun `esercenti diversi o nomi troppo corti non si confondono`() {
        assertFalse(PaymentDedup.sameMerchant("PLANET PIZZA", "PIZZERIA PLANET"))
        assertFalse(PaymentDedup.sameMerchant("Bar Centrale", "Bar Sport"))
        assertFalse(PaymentDedup.sameMerchant("BA", "BAR CENTRALE"))
        assertFalse(PaymentDedup.sameMerchant("", "BAR"))
    }

    @Test
    fun `tiene il nome piu completo`() {
        assertEquals("PLANET PIZZA", PaymentDedup.moreComplete("PLANET PI", "PLANET PIZZA  "))
        assertNull(PaymentDedup.moreComplete("PLANET PIZZA", "PLANET PI"))
        assertNull(PaymentDedup.moreComplete("Bar Centrale", "Bar Sport"))
    }
}
