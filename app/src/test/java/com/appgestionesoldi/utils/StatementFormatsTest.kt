package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementFormatsTest {
    @Test
    fun roundTrip() {
        val formats = mapOf(
            "data|importo = x|descrizione" to ColumnMapping(0, 1, 2, 3, 4),
            "a|b|c" to ColumnMapping(2, 0, 1)
        )
        assertEquals(formats, StatementFormats.decode(StatementFormats.encode(formats)))
    }

    @Test
    fun missingOptionalColumnsAreDash() {
        val text = StatementFormats.encode(mapOf("a|b|c" to ColumnMapping(0, 1, 2)))
        assertEquals("a|b|c=0,1,2,-,-", text)
        assertEquals(ColumnMapping(0, 1, 2, null, null), StatementFormats.decode(text)["a|b|c"])
    }

    @Test
    fun malformedLinesAreIgnored() {
        val text = "buona=0,1,2,-,-\nrotta\n=0,1,2,-,-\nx=0,1\ny=a,1,2,-,-\nz=0,1,2,-,-1\nok2=3,4,5,6,-"
        val decoded = StatementFormats.decode(text)
        assertEquals(setOf("buona", "ok2"), decoded.keys)
        assertEquals(ColumnMapping(3, 4, 5, 6, null), decoded["ok2"])
        assertTrue(StatementFormats.decode(null).isEmpty())
    }
}
