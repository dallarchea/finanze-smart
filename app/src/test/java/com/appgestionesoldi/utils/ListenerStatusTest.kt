package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class ListenerStatusTest {
    @Test
    fun `senza permesso il rilevamento e spento`() {
        assertEquals(ListenerStatus.OFF, ListenerStatus.of(enabled = false, connected = false))
        assertEquals(ListenerStatus.OFF, ListenerStatus.of(enabled = false, connected = true))
    }

    @Test
    fun `con permesso e servizio collegato funziona`() {
        assertEquals(ListenerStatus.RUNNING, ListenerStatus.of(enabled = true, connected = true))
    }

    @Test
    fun `con permesso ma servizio non collegato e fermo`() {
        // il caso di Xiaomi/HyperOS: il sistema uccide il processo e non ricollega il listener
        assertEquals(ListenerStatus.STALLED, ListenerStatus.of(enabled = true, connected = false))
    }
}
