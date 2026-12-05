package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementTableTest {

    private val intesaHeader = listOf("Data", "Operazione", "Dettagli", "Conto o carta", "Contabilizzazione", "Categoria ", "Valuta", "Importo")

    private fun intesaRow(date: String, details: String, status: String, amount: String) =
        listOf(date, "Pagamento", details, "Conto", status, "Caffe", "EUR", amount)

    @Test
    fun `intestazione intesa dopo il preambolo`() {
        val raw = listOf(
            listOf("I movimenti selezionati sono:"),
            listOf("Data", "01/11/2026 - 03/12/2026"),
            listOf("Conti e Carte:", "Tutti"),
            emptyList(),
            intesaHeader,
            intesaRow("02/12/2026", "Bar", "CONTABILIZZATO", "-2,50"),
            intesaRow("03/12/2026", "Pizzeria", "CONTABILIZZATO", "-10,00"),
        )
        val table = tableFromRows(raw)
        assertEquals("Dettagli", table.headers[2])
        assertEquals(2, table.rows.size)
    }

    @Test
    fun `separatore punto e virgola`() {
        assertEquals(';', detectDelimiter(listOf("Data;Descrizione;Importo", "01/12/2026;Bar;-2,50")))
        assertEquals(',', detectDelimiter(listOf("Data,Descrizione,Importo", "01/12/2026,Bar,-2.50")))
    }

    @Test
    fun `righe importate`() {
        val table = tableFromRows(
            listOf(
                intesaHeader,
                intesaRow("04/12/2026", "Torrefazione Caffe Gras", "NON CONTABILIZZATO", "-4,5"),
                intesaRow("03/12/2026", "Stipendio", "CONTABILIZZATO", "1.234,56"),
                listOf("", "", "Saldo contabile", "", "", "", "", "100,00"),
            )
        )
        val mapping = ColumnMapping(date = 0, amount = 7, description = 2, category = 5, status = 4)
        val rows = table.toImportedRows(mapping)
        assertEquals(2, rows.size)
        assertTrue(rows[0].pending)
        assertEquals(-4.5, rows[0].amount, 0.0001)
        assertEquals("Torrefazione Caffe Gras", rows[0].description)
        assertFalse(rows[1].pending)
        assertEquals(1234.56, rows[1].amount, 0.0001)
    }
}
