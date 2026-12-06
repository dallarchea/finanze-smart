package com.appgestionesoldi.utils

import com.appgestionesoldi.Account

/** Un formato di estratto conto riconosciuto: le colonne e il conto in cui importare. */
data class SavedFormat(val mapping: ColumnMapping, val accountId: Int)

/**
 * Formati di estratto conto gia' visti: una riga per formato,
 * `firma=data,importo,descrizione,categoria,stato,colonnaConto,accountId` con "-" per i facoltativi assenti.
 * Le righe vecchie con 5 campi restano valide: nessuna colonna conto, conto principale.
 */
object StatementFormats {
    private const val NONE = "-"

    fun encode(formats: Map<String, SavedFormat>): String =
        formats.entries.joinToString("\n") { (signature, f) ->
            val m = f.mapping
            val parts = listOf(m.date, m.amount, m.description, m.category, m.status, m.account)
            signature + "=" + parts.joinToString(",") { it?.toString() ?: NONE } + "," + f.accountId
        }

    fun decode(text: String?): Map<String, SavedFormat> {
        val result = LinkedHashMap<String, SavedFormat>()
        text.orEmpty().lineSequence().forEach { line ->
            val eq = line.lastIndexOf('=')
            if (eq <= 0) return@forEach
            val parts = line.substring(eq + 1).split(',')
            if (parts.size != 5 && parts.size != 7) return@forEach
            val date = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return@forEach
            val amount = parts[1].toIntOrNull()?.takeIf { it >= 0 } ?: return@forEach
            val description = parts[2].toIntOrNull()?.takeIf { it >= 0 } ?: return@forEach
            val category = optional(parts[3]) ?: return@forEach
            val status = optional(parts[4]) ?: return@forEach
            val accountColumn = if (parts.size == 7) optional(parts[5]) ?: return@forEach else Opt(null)
            val accountId = if (parts.size == 7) parts[6].toIntOrNull()?.takeIf { it >= 1 } ?: return@forEach else Account.MAIN_ID
            result[line.substring(0, eq)] = SavedFormat(
                ColumnMapping(date, amount, description, category.value, status.value, accountColumn.value),
                accountId
            )
        }
        return result
    }

    private class Opt(val value: Int?)

    /** null = valore non valido; Opt(null) = colonna assente. */
    private fun optional(s: String): Opt? =
        if (s == NONE) Opt(null) else s.toIntOrNull()?.takeIf { it >= 0 }?.let { Opt(it) }
}
