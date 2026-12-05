package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnDetectorTest {
    private val intesaHeaders = listOf(
        "Data", "Operazione", "Dettagli", "Conto o carta", "Contabilizzazione", "Categoria ", "Valuta", "Importo"
    )

    private fun intesaRow(i: Int) = listOf(
        "0${i}/12/2026", "Pagamento Tramite Pos", "Negozio Numero $i Milano", "Conto 1000/00003696",
        if (i % 2 == 0) "CONTABILIZZATO" else "NON CONTABILIZZATO", "Ristoranti e bar", "EUR", "-${i},5"
    )

    private val intesaRows = (1..6).map { intesaRow(it) }
    private val intesaMapping = ColumnMapping(date = 0, amount = 7, description = 2, category = 5, status = 4)

    @Test
    fun `riconosce il formato Intesa`() {
        val result = ColumnDetector.detect(intesaHeaders, intesaRows)
        assertEquals(intesaMapping, result.mapping)
        assertTrue(result.confident)
    }

    @Test
    fun `csv con data iso e importo con punto`() {
        val headers = listOf("Booking date", "Amount", "Payee", "Reference")
        val rows = (1..6).map { listOf("2026-11-0$it", "-1$it.30", "Negozio Milano $it", "REF000$it") }
        val result = ColumnDetector.detect(headers, rows)
        assertEquals(ColumnMapping(date = 0, amount = 1, description = 2), result.mapping)
    }

    @Test
    fun `due colonne data vince quella chiamata data`() {
        val headers = listOf("Valuta", "Data", "Importo", "Descrizione")
        val rows = (1..6).map { listOf("0$it/12/2026", "0$it/12/2026", "-$it,5", "Spesa numero $it") }
        val result = ColumnDetector.detect(headers, rows)
        assertEquals(1, result.mapping?.date)
        assertTrue(result.confident)
    }

    @Test
    fun `righe di totale e vuote non confondono`() {
        val rows = intesaRows + listOf(
            listOf("", "", "", "", "", "", "Saldo contabile", "1.234,56"),
            emptyList()
        )
        val result = ColumnDetector.detect(intesaHeaders, rows)
        assertEquals(intesaMapping, result.mapping)
    }

    @Test
    fun `senza importi mapping nullo`() {
        val headers = listOf("Nome", "Citta")
        val rows = (1..6).map { listOf("Mario $it", "Roma $it") }
        val result = ColumnDetector.detect(headers, rows)
        assertNull(result.mapping)
        assertFalse(result.confident)
    }

    @Test
    fun `isPending`() {
        assertTrue(ColumnDetector.isPending("NON CONTABILIZZATO"))
        assertTrue(ColumnDetector.isPending("In attesa"))
        assertTrue(ColumnDetector.isPending("PENDING"))
        assertFalse(ColumnDetector.isPending("CONTABILIZZATO"))
        assertFalse(ColumnDetector.isPending(""))
        assertFalse(ColumnDetector.isPending(null))
    }

    @Test
    fun `signature`() {
        assertEquals("data|importo|categoria", ColumnDetector.signature(listOf(" Data ", "Importo  ", "Categoria ")))
    }
}
