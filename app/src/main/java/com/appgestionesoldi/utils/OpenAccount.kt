package com.appgestionesoldi.utils

import com.appgestionesoldi.Account

/** Il conto aperto nell'app e piccoli aiuti per i moduli dei conti. */
object OpenAccount {

    /** [savedId] se è ancora fra i conti, altrimenti il conto principale. */
    fun resolve(savedId: Int?, accounts: List<Account>): Int =
        savedId?.takeIf { id -> accounts.any { it.id == id } } ?: Account.MAIN_ID

    /**
     * Cifre delle carte scritte dall'utente ("1234, 5678" o "1234 5678") → "1234,5678".
     * Null se una carta non ha esattamente 4 cifre.
     */
    fun normalizeCards(text: String): String? {
        val parts = text.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.any { p -> p.length != 4 || !p.all { it.isDigit() } }) return null
        return parts.distinct().joinToString(",")
    }

    /** Numero accorciato per le schede: "••9622", null se ha meno di 4 cifre. */
    fun shortNumber(number: String): String? {
        val digits = number.filter { it.isDigit() }
        return if (digits.length >= 4) "••${digits.takeLast(4)}" else null
    }
}
