package com.appgestionesoldi.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
    for ((us, italy) in dateFormatters) {
        try {
            return LocalDate.parse(clean, us)
        } catch (e: DateTimeParseException) {
            try {
                return LocalDate.parse(clean, italy)
            } catch (e2: DateTimeParseException) {
                // try next format
            }
        }
    }
    return null
}

private val dateFormatters: List<Pair<DateTimeFormatter, DateTimeFormatter>> =
    listOf("dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd", "MM/dd/yyyy", "d/M/yyyy", "dd-MM-yyyy", "dd-MMM-yyyy", "M/d/yy", "dd.MM.yyyy", "d.M.yyyy")
        .map { DateTimeFormatter.ofPattern(it, Locale.US) to DateTimeFormatter.ofPattern(it, Locale.ITALY) }

fun parseAmount(amountStr: String): Double = parseAmountOrNull(amountStr) ?: 0.0

fun parseAmountOrNull(amountStr: String): Double? {
    var clean = amountStr.replace("€", "").replace(Regex("EUR", RegexOption.IGNORE_CASE), "").replace(" ", "").trim()
    if (clean.contains(",") && clean.indexOf(",") > clean.lastIndexOf(".")) {
        clean = clean.replace(".", "").replace(",", ".")
    } else if (clean.contains(",") && clean.indexOf(".") > clean.lastIndexOf(",")) {
        clean = clean.replace(",", "")
    } else if (clean.contains(",")) {
        clean = clean.replace(",", ".")
    }
    return clean.toDoubleOrNull()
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
        if (parseDate(date) == null) continue
        val amount = parseAmountOrNull(amountStr) ?: continue
        val desc = row.getOrNull(mapping.description) ?: ""
        val cat = mapping.category?.let { row.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        val status = mapping.status?.let { row.getOrNull(it) }
        val accountCell = mapping.account?.let { row.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
        list.add(ImportedRow(date, amount, desc, cat, ColumnDetector.isPending(status), accountCell))
    }
    return list
}

/** Legge un CSV tollerando righe di larghezza diversa (preambolo, righe di totale); rispetta i campi fra virgolette. */
fun parseCsvText(rawText: String): List<List<String>> {
    val text = rawText.removePrefix("﻿")
    val delimiter = detectDelimiter(text.lineSequence().take(20).toList())
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    fun endField() { row.add(field.toString()); field.setLength(0) }
    fun endRow() { endField(); rows.add(row); row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        when {
            inQuotes -> when {
                c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' -> inQuotes = false
                else -> field.append(c)
            }
            c == '"' && field.isEmpty() -> inQuotes = true
            c == delimiter -> endField()
            c == '\r' -> { if (text.getOrNull(i + 1) == '\n') i++; endRow() }
            c == '\n' -> endRow()
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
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
                    parseCsvText(stream.readBytes().toString(Charsets.UTF_8))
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
                        SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(cell.dateCellValue)
                    } else {
                        try { formatter.formatCellValue(cell, evaluator).trim() } catch (e: Exception) { "" }
                    }
                }
            }
        } ?: emptyList()
    }
}
