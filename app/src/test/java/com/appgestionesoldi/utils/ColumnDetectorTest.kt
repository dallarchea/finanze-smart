package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnDetectorTest {
    private val formatoConCategoriaHeaders = listOf(
        "Data", "Operazione", "Dettagli", "Conto o carta", "Contabilizzazione", "Categoria ", "Valuta", "Importo"
    )

    private fun formatoConCategoriaRow(i: Int) = listOf(
        "0${i}/12/2026", "Pagamento Tramite Pos", "Negozio Numero $i Milano", "Conto 1000/00003696",
        if (i % 2 == 0) "CONTABILIZZATO" else "NON CONTABILIZZATO", "Ristoranti e bar", "EUR", "-${i},5"
    )

    private val formatoConCategoriaRows = (1..6).map { formatoConCategoriaRow(it) }
    private val formatoConCategoriaMapping = ColumnMapping(date = 0, amount = 7, description = 2, category = 5, status = 4, account = 3)

    @Test
    fun `riconosce il formato con categoria`() {
        val result = ColumnDetector.detect(formatoConCategoriaHeaders, formatoConCategoriaRows)
        assertEquals(formatoConCategoriaMapping, result.mapping)
        assertTrue(result.confident)
    }

    @Test
    fun `file corto con riga di totale e colonna saldo`() {
        val headers = listOf("Data operazione", "Causale", "Movimento", "Saldo")
        val rows = listOf(
            listOf("28/11/2026", "Ottica Demo; occhiali", "-89,00", "910,00"),
            listOf("27/11/2026", "Lavanderia Demo", "-15,00", "999,00"),
            listOf("26/11/2026", "Ristorante Demo", "-35,50", "1.014,00"),
            listOf("Saldo contabile", "", "", "1.049,50")
        )
        val result = ColumnDetector.detect(headers, rows)
        assertEquals(ColumnMapping(date = 0, amount = 2, description = 1), result.mapping)
        assertFalse(result.confident)
    }

    @Test
    fun `saldo non e mai l importo se c e un altra colonna`() {
        val headers = listOf("Data", "Saldo", "Descrizione", "Movimento")
        val rows = (1..6).map { listOf("0$it/12/2026", "1.0$it,00", "Spesa numero $it", "-$it,5") }
        val result = ColumnDetector.detect(headers, rows)
        assertEquals(3, result.mapping?.amount)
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
        val rows = formatoConCategoriaRows + listOf(
            listOf("", "", "", "", "", "", "Saldo contabile", "1.234,56"),
            emptyList()
        )
        val result = ColumnDetector.detect(formatoConCategoriaHeaders, rows)
        assertEquals(formatoConCategoriaMapping, result.mapping)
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
    fun `colonna operazione non e lo stato`() {
        val headers = listOf("Data", "Operazione", "Dettagli", "Importo")
        val rows = (1..6).map {
            listOf("0$it/12/2026", if (it % 2 == 0) "Addebito preautorizzato" else "Bonifico", "Negozio Numero $it Milano", "-$it,5")
        }
        val mapping = ColumnDetector.detect(headers, rows).mapping
        assertNull(mapping?.status)
    }

    @Test
    fun `stato senza intestazione se tutti i valori sono stati`() {
        val headers = listOf("Data", "Colonna", "Dettagli", "Importo")
        val rows = (1..6).map {
            listOf("0$it/12/2026", if (it % 2 == 0) "Contabilizzato" else "In attesa", "Negozio Numero $it Milano", "-$it,5")
        }
        assertEquals(1, ColumnDetector.detect(headers, rows).mapping?.status)
    }

    @Test
    fun `guarda al massimo 50 righe`() {
        val headers = listOf("Data", "Importo", "Descrizione")
        val good = (1..50).map { listOf("01/12/2026", "-$it,5", "Negozio $it") }
        val junk = (1..200).map { listOf("non una data", "testo", "Negozio $it") }
        assertEquals(ColumnMapping(0, 1, 2), ColumnDetector.detect(headers, good + junk).mapping)
    }

    @Test
    fun `importo con valuta come testo`() {
        val headers = listOf("Data valuta", "Data", "Causale", "Movimento", "Beneficiario", "Importo")
        val rows = (1..6).map { listOf("0$it/11/2026", "0$it/11/2026", "Negozio Demo $it", "Pagamento con carta", "-", "-$it.5 EUR") }
        assertEquals(ColumnMapping(date = 1, amount = 5, description = 2), ColumnDetector.detect(headers, rows).mapping)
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

    @Test
    fun `colonna conto o carta`() {
        assertEquals(3, ColumnDetector.detect(formatoConCategoriaHeaders, formatoConCategoriaRows).mapping?.account)
    }

    @Test
    fun `saldo conto numerico non e la colonna del conto`() {
        val headers = listOf("Data", "Descrizione", "Importo", "Saldo conto")
        val rows = (1..6).map { i -> listOf("0$i/12/2026", "Negozio Numero $i", "-$i,50", "${1000 - i * 7},25") }
        val mapping = ColumnDetector.detect(headers, rows).mapping
        assertEquals(2, mapping?.amount)
        assertNull(mapping?.account)
    }
}
