package com.appgestionesoldi.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.Category
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.WorkbookFactory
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
    val formats = listOf("dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd", "MM/dd/yyyy", "d/M/yyyy", "dd-MM-yyyy", "dd-MMM-yyyy", "M/d/yy")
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

suspend fun parseCsvData(context: Context, uri: Uri, dateCol: String, amountCol: String, descCol: String, categories: List<Category>): List<Transaction> {
    return withContext(Dispatchers.IO) {
        val list = mutableListOf<Transaction>()
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val rows = csvReader().readAll(stream)
                if (rows.isEmpty()) return@withContext emptyList()

                val headerIdx = findHeaderRowIndex(rows.take(50))
                val headers = rows[headerIdx].mapIndexed { index, name -> if (name.isNotBlank()) name else "Colonna $index" }

                val dateIdx = headers.indexOf(dateCol)
                val amountIdx = headers.indexOf(amountCol)
                val descIdx = headers.indexOf(descCol)

                if (dateIdx == -1 || amountIdx == -1 || descIdx == -1) return@withContext emptyList()

                for (i in (headerIdx + 1) until rows.size) {
                    val row = rows[i]
                    if (row.size <= maxOf(dateIdx, amountIdx, descIdx)) continue

                    val date = row[dateIdx]
                    val amountStr = row[amountIdx]

                    if (date.isBlank() && amountStr.isBlank()) continue

                    val amount = parseAmount(amountStr)
                    val desc = row[descIdx]

                    val cat = categorize(desc, amount, categories)
                    list.add(Transaction(date = date, amount = amount, description = desc, category = cat, parsedDate = parseDate(date)))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list
    }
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

suspend fun parseExcelData(context: Context, uri: Uri, dateCol: String, amountCol: String, descCol: String, headers: List<String>, categories: List<Category>): List<Transaction> {
    return withContext(Dispatchers.IO) {
        val list = mutableListOf<Transaction>()
        try {
            val dateIdx = headers.indexOf(dateCol)
            val amountIdx = headers.indexOf(amountCol)
            val descIdx = headers.indexOf(descCol)

            if (dateIdx == -1 || amountIdx == -1 || descIdx == -1) return@withContext emptyList()

            context.contentResolver.openInputStream(uri)?.use { stream ->
                val workbook = WorkbookFactory.create(stream)
                val sheet = workbook.getSheetAt(0)
                val formatter = DataFormatter()

                val previewRows = (0..Math.min(50, sheet.lastRowNum)).map { i ->
                    sheet.getRow(i)?.let { row ->
                        (0 until row.lastCellNum).map { j ->
                            row.getCell(j)?.let { formatter.formatCellValue(it) }?.trim() ?: ""
                        }
                    } ?: emptyList()
                }
                val headerIdx = findHeaderRowIndex(previewRows)

                for (i in (headerIdx + 1)..sheet.lastRowNum) {
                    val row = sheet.getRow(i) ?: continue

                    val dateCell = row.getCell(dateIdx)
                    val date = if (dateCell != null && DateUtil.isCellDateFormatted(dateCell)) {
                        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(dateCell.dateCellValue)
                    } else {
                        dateCell?.let { formatter.formatCellValue(it) } ?: ""
                    }

                    val amountCell = row.getCell(amountIdx)
                    val amountStr = amountCell?.let { formatter.formatCellValue(it) } ?: "0"

                    if (date.isBlank() && amountStr.isBlank()) continue

                    val amount = parseAmount(amountStr)
                    val desc = row.getCell(descIdx)?.let { formatter.formatCellValue(it) } ?: ""

                    val parsedD = parseDate(date)
                    Log.d("CSV_MAP", "Importato: data_str='$date' -> parsed=$parsedD, amount=$amount, desc='$desc'")

                    val cat = categorize(desc, amount, categories)
                    list.add(Transaction(date = date, amount = amount, description = desc, category = cat, parsedDate = parsedD))
                }
                workbook.close()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list
    }
}

fun categorize(desc: String, amount: Double, categories: List<Category>): String {
    if (amount > 0) return "Entrate"

    val lowerDesc = desc.lowercase()
    // First, check user-defined categories (excluding "Entrate")
    for (category in categories) {
        if (category.name != "Entrate" && lowerDesc.contains(category.name.lowercase())) {
            return category.name
        }
    }

    // Fallback to hardcoded keywords
    return when {
        lowerDesc.contains("ristorant") || lowerDesc.contains("pizza") || lowerDesc.contains("bar") || lowerDesc.contains("caff") -> "Ristoranti"
        lowerDesc.contains("spesa") || lowerDesc.contains("supermercat") || lowerDesc.contains("affitto") || lowerDesc.contains("bollett") || lowerDesc.contains("luce") -> "Casa"
        lowerDesc.contains("tren") || lowerDesc.contains("benzina") || lowerDesc.contains("taxi") || lowerDesc.contains("carburant") -> "Trasporti"
        lowerDesc.contains("farmacia") || lowerDesc.contains("medico") || lowerDesc.contains("palestra") -> "Benessere"
        else -> "Altre Uscite"
    }
}

suspend fun extractHeaders(context: Context, uri: Uri): List<String> {
    return withContext(Dispatchers.IO) {
        try {
            val fileName = getFileName(context, uri)
            val isExcel = fileName.endsWith(".xls") || fileName.endsWith(".xlsx")

            context.contentResolver.openInputStream(uri)?.use { stream ->
                val previewRows = if (isExcel) {
                    val workbook = WorkbookFactory.create(stream)
                    val sheet = workbook.getSheetAt(0)
                    val formatter = DataFormatter()
                    val rows = (0..Math.min(50, sheet.lastRowNum)).map { i ->
                        sheet.getRow(i)?.let { row ->
                            (0 until row.lastCellNum).map { j ->
                                row.getCell(j)?.let { formatter.formatCellValue(it) }?.trim() ?: ""
                            }
                        } ?: emptyList()
                    }
                    workbook.close()
                    rows
                } else {
                    csvReader().readAll(stream).take(50)
                }

                if (previewRows.isNotEmpty()) {
                    val headerIdx = findHeaderRowIndex(previewRows)
                    previewRows[headerIdx].mapIndexed { index, name ->
                        if (name.isNotBlank()) name else "Colonna $index"
                    }
                } else emptyList()
            } ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}