package com.appgestionesoldi.utils

/**
 * Formati di estratto conto gia' visti: una riga per formato,
 * `firma=data,importo,descrizione,categoria,stato` con "-" per i facoltativi assenti.
 */
object StatementFormats {
    private const val NONE = "-"

    fun encode(formats: Map<String, ColumnMapping>): String =
        formats.entries.joinToString("\n") { (signature, m) ->
            val parts = listOf(m.date, m.amount, m.description, m.category, m.status)
            signature + "=" + parts.joinToString(",") { it?.toString() ?: NONE }
        }

    fun decode(text: String?): Map<String, ColumnMapping> {
        val result = LinkedHashMap<String, ColumnMapping>()
        text.orEmpty().lineSequence().forEach { line ->
            val eq = line.lastIndexOf('=')
            if (eq <= 0) return@forEach
            val parts = line.substring(eq + 1).split(',')
            if (parts.size != 5) return@forEach
            val date = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return@forEach
            val amount = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return@forEach
            val description = parts[2].toIntOrNull()?.takeIf { it >= 0 } ?: return@forEach
            val category = optional(parts[3]) ?: return@forEach
            val status = optional(parts[4]) ?: return@forEach
            result[line.substring(0, eq)] = ColumnMapping(date, amount, description, category.value, status.value)
        }
        return result
    }

    private class Opt(val value: Int?)

    /** null = valore non valido; Opt(null) = colonna assente. */
    private fun optional(s: String): Opt? =
        if (s == NONE) Opt(null) else s.toIntOrNull()?.takeIf { it >= 0 }?.let { Opt(it) }
}
