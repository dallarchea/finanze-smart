package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Ricerca nei movimenti. Il testo cerca in descrizione e categoria; i numeri cercano l'importo:
 * "16,50" importo esatto, ">50" più di 50 €, "<10" meno di 10 €. Si possono combinare: "pizza >20".
 */
object MovementSearch {
    private val amountToken = Regex("""^([<>]=?)?(\d+(?:[.,]\d{1,2})?)€?$""")

    fun matches(t: Transaction, query: String): Boolean {
        val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        val spent = abs(totalAmount(t))
        val text = PaymentDedup.normalize("${t.description} ${t.category} ${t.sharedWith.orEmpty()}")
        val words = mutableListOf<String>()
        for (token in tokens) {
            val m = amountToken.matchEntire(token.replace("€", "").ifEmpty { token })
            if (m == null) { words += token.lowercase(); continue }
            val value = m.groupValues[2].replace(',', '.').toDouble()
            val ok = when (m.groupValues[1]) {
                ">" -> spent > value
                ">=" -> spent >= value
                "<" -> spent < value
                "<=" -> spent <= value
                // un numero senza simbolo può anche essere parte del nome ("Bar 2000")
                else -> abs(spent - value) < 0.005 || text.contains(m.groupValues[2])
            }
            if (!ok) return false
        }
        return words.all { text.contains(it) }
    }

    /** Importo pagato davvero: per le spese divise comprende la quota degli altri. */
    fun totalAmount(t: Transaction) = if (t.amount < 0) t.amount - t.sharedAmount else t.amount
}

/** Esportazione dei movimenti in CSV leggibile da Excel in italiano (separatore ";", virgola decimale). */
object CsvExport {
    private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun build(transactions: List<Transaction>): String {
        val sb = StringBuilder("Data;Descrizione;Categoria;Importo;Quota altri;Diviso con;Origine\r\n")
        transactions.sortedWith(compareBy(nullsLast()) { it.parsedDate }).forEach { t ->
            sb.append(listOf(
                t.parsedDate?.format(dateFormat) ?: t.date,
                t.description,
                t.category,
                number(t.amount),
                if (t.sharedAmount > 0) number(t.sharedAmount) else "",
                t.sharedWith.orEmpty(),
                when (t.source) {
                    Transaction.SOURCE_WALLET -> "Notifica"
                    Transaction.SOURCE_MANUAL -> "Manuale"
                    Transaction.SOURCE_PROVISIONAL -> "Provvisorio"
                    else -> "Estratto conto"
                },
            ).joinToString(";") { cell(it) }).append("\r\n")
        }
        return sb.toString()
    }

    fun suggestedFileName(today: LocalDate = LocalDate.now()) = "movimenti-$today.csv"

    private fun number(v: Double) = String.format(Locale.ITALY, "%.2f", v)

    private fun cell(v: String) =
        if (v.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
}
