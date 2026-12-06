package com.appgestionesoldi.data

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.utils.AccountMatcher
import com.appgestionesoldi.utils.Categories
import java.time.LocalDate

/**
 * Dopo un'importazione ricollega i giroconti fra i conti dell'utente e segna gli interessi
 * dei conti di risparmio. Tocca solo i movimenti recenti e solo quelli successivi al saldo iniziale
 * del conto di risparmio coinvolto: lo storico resta com'è.
 */
object TransferLinker {
    private const val RECENT_DAYS = 60L
    private val RECLASSIFIABLE = setOf(Categories.INCOME, Categories.OTHER, Categories.TRANSFERS)

    suspend fun relink(db: AppDatabase, today: LocalDate = LocalDate.now()) {
        val accounts = db.accountDao().getAll()
        if (accounts.size < 2) return
        val all = db.transactionDao().getAll()
        val since = today.minusDays(RECENT_DAYS)
        val updates = relinkPlan(accounts, all, since)
        if (updates.isNotEmpty()) db.transactionDao().updateAll(updates)
    }

    /** Parte pura di [relink]: i movimenti da aggiornare, già con la nuova categoria. */
    fun relinkPlan(accounts: List<Account>, all: List<Transaction>, since: LocalDate): List<Transaction> {
        val byId = accounts.associateBy { it.id }
        val result = mutableListOf<Transaction>()
        for (t in all) {
            val date = t.parsedDate ?: continue
            if (date.isBefore(since) || t.category !in RECLASSIFIABLE) continue
            val own = byId[t.accountId] ?: continue
            val others = all.filter { it.accountId != t.accountId }
            var newCategory: String? = null
            if (own.isSavings && AccountMatcher.isInterest(t.description) && t.amount > 0) {
                if (afterStart(date, own)) newCategory = Categories.INTEREST
            }
            if (newCategory == null) {
                val c = AccountMatcher.transferCategory(t, own, accounts, others)
                if (c != null && afterStart(date, savingsInvolved(t, own, accounts, others))) newCategory = c
            }
            if (newCategory != null && newCategory != t.category) result += t.copy(category = newCategory)
        }
        return result
    }

    /** Il conto di risparmio coinvolto nel movimento: il proprio, oppure quello della controparte. */
    private fun savingsInvolved(t: Transaction, own: Account, accounts: List<Account>, others: List<Transaction>): Account? {
        if (own.isSavings) return own
        val counterpart = accounts.firstOrNull { it.id != own.id && it.isSavings && AccountMatcher.numberAppearsIn(it.number, t.description) }
            ?: run {
                val date = t.parsedDate ?: return null
                others.filter { o ->
                    o.parsedDate != null && kotlin.math.abs(o.amount + t.amount) <= 0.005 &&
                        kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(date, o.parsedDate)) <= 5
                }.minByOrNull { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(date, it.parsedDate)) }
                    ?.let { m -> accounts.firstOrNull { it.id == m.accountId } }
            }
        return counterpart?.takeIf { it.isSavings }
    }

    private fun afterStart(date: LocalDate, savings: Account?): Boolean {
        val start = savings?.startBalanceDate ?: return true
        return date.isAfter(start)
    }
}
