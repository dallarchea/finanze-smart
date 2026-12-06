package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementTableTest {

    private val formatoConCategoriaHeader = listOf("Data", "Operazione", "Dettagli", "Conto o carta", "Contabilizzazione", "Categoria ", "Valuta", "Importo")

    private fun formatoConCategoriaRow(date: String, details: String, status: String, amount: String) =
        listOf(date, "Pagamento", details, "Conto", status, "Caffe", "EUR", amount)

    @Test
    fun `intestazione con categoria dopo il preambolo`() {
        val raw = listOf(
            listOf("I movimenti selezionati sono:"),
            listOf("Data", "01/11/2026 - 03/12/2026"),
            listOf("Conti e Carte:", "Tutti"),
            emptyList(),
            formatoConCategoriaHeader,
            formatoConCategoriaRow("02/12/2026", "Bar", "CONTABILIZZATO", "-2,50"),
            formatoConCategoriaRow("03/12/2026", "Pizzeria", "CONTABILIZZATO", "-10,00"),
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
    fun `date con punti`() {
        assertEquals(java.time.LocalDate.of(2026, 12, 5), parseDate("05.12.2026"))
        assertEquals(java.time.LocalDate.of(2026, 12, 5), parseDate("5.12.2026"))
    }

    @Test
    fun `excel con formule booleani e date`() {
        val wb = org.apache.poi.xssf.usermodel.XSSFWorkbook()
        val sheet = wb.createSheet()
        val h = sheet.createRow(0)
        listOf("Data", "Descrizione", "Importo", "Flag", "Calc").forEachIndexed { i, s -> h.createCell(i).setCellValue(s) }
        val r = sheet.createRow(1)
        val dateCell = r.createCell(0)
        dateCell.setCellValue(java.time.LocalDate.of(2026, 12, 5))
        val style = wb.createCellStyle()
        style.dataFormat = wb.creationHelper.createDataFormat().getFormat("dd/mm/yyyy")
        dateCell.cellStyle = style
        r.createCell(1).setCellValue("Bar")
        r.createCell(2).setCellValue(-2.5)
        r.createCell(3).setCellValue(true)
        r.createCell(4).cellFormula = "B2&\"x\""
        wb.creationHelper.createFormulaEvaluator().evaluateAll()
        val table = tableFromRows(sheetToRows(sheet))
        wb.close()
        assertEquals(1, table.rows.size)
        assertEquals("05/12/2026", table.rows[0][0])
        assertEquals("Barx", table.rows[0][4])
    }

    @Test
    fun `csv con preambolo e righe corte`() {
        val text = "﻿I movimenti selezionati sono:\r\n" +
            "Data;Operazione;Dettagli;Importo\r\n" +
            "02/12/2026;Pagamento;\"Bar; Roma \"\"centro\"\"\";-2,50\r\n" +
            "03/12/2026;Bonifico;Stipendio;1.234,56\r\n" +
            ";;Saldo contabile\r\n"
        val table = tableFromRows(parseCsvText(text))
        assertEquals(listOf("Data", "Operazione", "Dettagli", "Importo"), table.headers)
        val rows = table.toImportedRows(ColumnMapping(date = 0, amount = 3, description = 2))
        assertEquals(2, rows.size)
        assertEquals("Bar; Roma \"centro\"", rows[0].description)
        assertEquals(-2.5, rows[0].amount, 0.0001)
        assertEquals(1234.56, rows[1].amount, 0.0001)
    }

    @Test
    fun `righe senza importo valido saltate`() {
        val table = StatementTable(
            listOf("Data", "Importo", "Descrizione"),
            listOf(
                listOf("01/12/2026", "", "Senza importo"),
                listOf("02/12/2026", "n.d.", "Importo illeggibile"),
                listOf("03/12/2026", "-5,00", "Valida"),
            )
        )
        val rows = table.toImportedRows(ColumnMapping(0, 1, 2))
        assertEquals(1, rows.size)
        assertEquals("Valida", rows[0].description)
    }

    @Test
    fun `righe importate`() {
        val table = tableFromRows(
            listOf(
                formatoConCategoriaHeader,
                formatoConCategoriaRow("04/12/2026", "Torrefazione Caffe Gras", "NON CONTABILIZZATO", "-4,5"),
                formatoConCategoriaRow("03/12/2026", "Stipendio", "CONTABILIZZATO", "1.234,56"),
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

    @Test
    fun `importi con la valuta`() {
        assertEquals(-4.0, parseAmountOrNull("-4 EUR")!!, 0.001)
        assertEquals(0.02, parseAmountOrNull("0.02 EUR")!!, 0.001)
        assertEquals(-4.5, parseAmountOrNull("EUR -4,50")!!, 0.001)
        assertEquals(-104.54, parseAmountOrNull("-104.54 EUR")!!, 0.001)
        assertEquals(-1234.56, parseAmountOrNull("-1.234,56 €")!!, 0.001)
    }
}
