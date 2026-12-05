package com.appgestionesoldi.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.usermodel.Sheet
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

fun getFileName(context: Context, uri: Uri): String {
    var result = ""
    if (uri.scheme == "content") {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) result = cursor.getString(index)
            }
        }
    }
    if (result.isEmpty()) result = uri.path ?: ""
    return result.lowercase()
}

fun parseDate(dateStr: String): LocalDate? {
    val clean = dateStr.split(" ").firstOrNull()?.trim() ?: return null
    val formats = listOf("dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd", "MM/dd/yyyy", "d/M/yyyy", "dd-MM-yyyy", "dd-MMM-yyyy", "M/d/yy", "dd.MM.yyyy", "d.M.yyyy")
    for (format in formats) {
        try {
            return LocalDate.parse(clean, DateTimeFormatter.ofPattern(format, Locale.US))
        } catch (e: DateTimeParseException) {
            try {
                return LocalDate.parse(clean, DateTimeFormatter.ofPattern(format, Locale.ITALY))
            } catch (e2: DateTimeParseException) {
                // try next format
            }
        }
    }
    return null
}

fun parseAmount(amountStr: String): Double {
    var clean = amountStr.replace("€", "").replace(" ", "").trim()
    if (clean.contains(",") && clean.indexOf(",") > clean.lastIndexOf(".")) {
        clean = clean.replace(".", "").replace(",", ".")
    } else if (clean.contains(",") && clean.indexOf(".") > clean.lastIndexOf(",")) {
        clean = clean.replace(",", "")
    } else if (clean.contains(",")) {
        clean = clean.replace(",", ".")
    }
    return clean.toDoubleOrNull() ?: 0.0
}

fun findHeaderRowIndex(rows: List<List<String>>): Int {
    val keywords = listOf("data", "date", "importo", "amount", "descrizione", "description", "causale", "operazione", "dettagli", "valuta", "movimento")
    for ((index, row) in rows.withIndex()) {
        val matchCount = row.count { cell ->
            val lower = cell.lowercase()
            keywords.any { lower.contains(it) }
        }
        if (matchCount >= 2) return index
    }
    for ((index, row) in rows.withIndex()) {
        if (row.count { it.isNotBlank() } >= 3) return index
    }
    return 0
}


data class StatementTable(val headers: List<String>, val rows: List<List<String>>)

fun detectDelimiter(firstLines: List<String>): Char {
    val lines = firstLines.filter { it.isNotBlank() }
    val candidates = listOf(';', ',', '\t')
    return candidates.maxByOrNull { c -> lines.sumOf { l -> l.count { it == c } } }
        ?.takeIf { c -> lines.any { l -> l.contains(c) } } ?: ','
}

fun tableFromRows(raw: List<List<String>>): StatementTable {
    if (raw.isEmpty()) return StatementTable(emptyList(), emptyList())
    val headerIdx = findHeaderRowIndex(raw.take(50))
    val headers = raw[headerIdx].mapIndexed { index, name -> if (name.isNotBlank()) name.trim() else "Colonna $index" }
    return StatementTable(headers, raw.drop(headerIdx + 1))
}

fun StatementTable.toImportedRows(mapping: ColumnMapping): List<ImportedRow> {
    val list = mutableListOf<ImportedRow>()
    for (row in rows) {
        val date = row.getOrNull(mapping.date)?.trim() ?: ""
        val amountStr = row.getOrNull(mapping.amount)?.trim() ?: ""
        if (date.isBlank() && amountStr.isBlank()) continue
        if (parseDate(date) == null) continue
        val desc = row.getOrNull(mapping.description) ?: ""
        val cat = mapping.category?.let { row.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        val status = mapping.status?.let { row.getOrNull(it) }
        list.add(ImportedRow(date, parseAmount(amountStr), desc, cat, ColumnDetector.isPending(status)))
    }
    return list
}

suspend fun readStatement(context: Context, uri: Uri): StatementTable? {
    return withContext(Dispatchers.IO) {
        try {
            val fileName = getFileName(context, uri)
            val isExcel = fileName.endsWith(".xls") || fileName.endsWith(".xlsx")
            val raw: List<List<String>>? = if (isExcel) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val workbook = WorkbookFactory.create(stream)
                    val sheet = workbook.getSheetAt(0)
                    val rows = sheetToRows(sheet)
                    workbook.close()
                    rows
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val text = stream.readBytes().toString(Charsets.UTF_8).removePrefix("\uFEFF")
                    val delimiter = detectDelimiter(text.lineSequence().take(20).toList())
                    csvReader { this.delimiter = delimiter }.readAll(text)
                }
            }
            raw?.takeIf { it.isNotEmpty() }?.let { tableFromRows(it) }?.takeIf { it.headers.isNotEmpty() }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

fun sheetToRows(sheet: Sheet): List<List<String>> {
    val formatter = DataFormatter()
    val evaluator = sheet.workbook.creationHelper.createFormulaEvaluator()
    return (0..sheet.lastRowNum).map { i ->
        sheet.getRow(i)?.let { row ->
            (0 until maxOf(row.lastCellNum.toInt(), 0)).map { j ->
                val cell = row.getCell(j)
                if (cell == null) {
                    ""
                } else {
                    val numeric = cell.cellType == CellType.NUMERIC ||
                        (cell.cellType == CellType.FORMULA && cell.cachedFormulaResultType == CellType.NUMERIC)
                    if (numeric && DateUtil.isCellDateFormatted(cell)) {
                        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(cell.dateCellValue)
                    } else {
                        try { formatter.formatCellValue(cell, evaluator).trim() } catch (e: Exception) { "" }
                    }
                }
            }
        } ?: emptyList()
    }
}
