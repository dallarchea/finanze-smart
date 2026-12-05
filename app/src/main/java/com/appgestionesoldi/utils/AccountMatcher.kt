package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Assegna un movimento al conto giusto e riconosce i giroconti fra i conti dell'utente. */
object AccountMatcher {
    private const val MIN_NUMBER_DIGITS = 6
    private const val MAX_DAYS = 5L
    private const val AMOUNT_TOLERANCE = 0.005

    // Ultime 4 cifre dopo mascheratura (•, *, due o più "." / "x") oppure dopo "carta".
    private val CARD_REGEX = Regex(
        """(?<![\d.,])(?:[•*]+|[.x]{2,})\s*(\d{4})(?!\d)|carta\s*[•*.x]*\s*(\d{4})(?!\d)""",
        RegexOption.IGNORE_CASE,
    )

    fun cardDigitsIn(text: String): String? {
        val m = CARD_REGEX.find(text) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { null }
    }

    fun accountForNotification(text: String, accounts: List<Account>): Int {
        val card = cardDigitsIn(text) ?: return Account.MAIN_ID
        return accounts.firstOrNull { card in it.cardList }?.id ?: Account.MAIN_ID
    }

    fun accountForCell(cell: String?, accounts: List<Account>, fallback: Int): Int {
        if (cell.isNullOrBlank()) return fallback
        accounts.firstOrNull { numberAppearsIn(it.number, cell) }?.let { return it.id }
        val card = cardDigitsIn(cell)
        if (card != null) accounts.firstOrNull { card in it.cardList }?.let { return it.id }
        return fallback
    }

    fun isInterest(description: String): Boolean {
        val d = description.lowercase()
        return "interessi" in d || "competenze" in d
    }

    /** Categoria di giroconto per [t], o null se non è uno spostamento fra tuoi conti. */
    fun transferCategory(
        t: Transaction,
        own: Account,
        accounts: List<Account>,
        others: List<Transaction>,
    ): String? {
        val byNumber = accounts.firstOrNull { a ->
            a.id != own.id && numberAppearsIn(a.number, t.description)
        }
        val counterpartAccount: Account? = byNumber ?: run {
            val date = t.parsedDate ?: return@run null
            if (abs(t.amount) <= AMOUNT_TOLERANCE) return@run null
            fun dist(o: Transaction) = abs(ChronoUnit.DAYS.between(date, o.parsedDate!!))
            val match = others
                .filter { o ->
                    o.accountId != own.id && o.parsedDate != null &&
                        abs(o.amount + t.amount) <= AMOUNT_TOLERANCE && dist(o) <= MAX_DAYS
                }
                .minByOrNull { dist(it) } ?: return@run null
            accounts.firstOrNull { it.id == match.accountId }
                ?: Account(id = match.accountId, number = "", alias = "", type = Account.TYPE_MAIN)
        }
        if (counterpartAccount == null) return null
        if (own.isSavings) return Categories.TRANSFERS
        if (own.type == Account.TYPE_MAIN && t.amount < 0 && counterpartAccount.isSavings) {
            return Categories.SAVINGS
        }
        return Categories.TRANSFERS
    }

    /**
     * Il numero del conto compare scritto per intero nel testo: stessi caratteri (lettere e cifre),
     * al massimo con un separatore (spazio . / -) fra due caratteri consecutivi, non dentro un'altra sequenza.
     */
    private fun numberAppearsIn(number: String, text: String): Boolean {
        val chars = number.filter { it.isLetterOrDigit() }
        if (chars.count { it in '0'..'9' } < MIN_NUMBER_DIGITS) return false
        val body = chars.map { Regex.escape(it.toString()) }.joinToString("""[\s./-]?""")
        val re = Regex("""(?<![A-Za-z0-9])$body(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)
        return re.containsMatchIn(text)
    }
}
