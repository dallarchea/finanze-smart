package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementFormatsTest {
    @Test
    fun roundTrip() {
        val formats = mapOf(
            "data|importo = x|descrizione" to SavedFormat(ColumnMapping(0, 1, 2, 3, 4), Account.MAIN_ID),
            "a|b|c" to SavedFormat(ColumnMapping(2, 0, 1), 3)
        )
        assertEquals(formats, StatementFormats.decode(StatementFormats.encode(formats)))
    }

    @Test
    fun missingOptionalColumnsAreDash() {
        val text = StatementFormats.encode(mapOf("a|b|c" to SavedFormat(ColumnMapping(0, 1, 2), Account.MAIN_ID)))
        assertEquals("a|b|c=0,1,2,-,-,-,1", text)
        assertEquals(SavedFormat(ColumnMapping(0, 1, 2, null, null), Account.MAIN_ID), StatementFormats.decode(text)["a|b|c"])
    }

    @Test
    fun malformedLinesAreIgnored() {
        val text = "buona=0,1,2,-,-\nrotta\n=0,1,2,-,-\nx=0,1\ny=a,1,2,-,-\nz=0,1,2,-,-1\nw=0,1,2,-,-,-,0\nok2=3,4,5,6,-"
        val decoded = StatementFormats.decode(text)
        assertEquals(setOf("buona", "ok2"), decoded.keys)
        assertEquals(SavedFormat(ColumnMapping(3, 4, 5, 6, null), Account.MAIN_ID), decoded["ok2"])
        assertTrue(StatementFormats.decode(null).isEmpty())
    }

    @Test
    fun `formati vecchi restano nel principale`() {
        val f = StatementFormats.decode("data|importo|descrizione=0,1,2,-,-")
        assertEquals(SavedFormat(ColumnMapping(0, 1, 2), Account.MAIN_ID), f["data|importo|descrizione"])
    }

    @Test
    fun `formato con conto`() {
        val m = mapOf("a|b" to SavedFormat(ColumnMapping(0, 2, 1, account = 3), 2))
        assertEquals(m, StatementFormats.decode(StatementFormats.encode(m)))
    }
}
