package com.appgestionesoldi.data

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.utils.AccountMatcher
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.utils.Categorizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Dopo un'importazione ricollega i giroconti fra i conti dell'utente e segna gli interessi
 * dei conti di risparmio. Sono candidati solo i movimenti appena scritti ([newIds]); la loro controparte
 * in un altro conto cambia solo se ha ancora la categoria automatica. Conta solo ciò che è successivo
 * al saldo iniziale del conto di risparmio coinvolto: lo storico e le scelte a mano restano come sono.
 */
object TransferLinker {
    private const val WINDOW_DAYS = 5L
    private const val AMOUNT_TOLERANCE = 0.005
    private val RECLASSIFIABLE = setOf(Categories.INCOME, Categories.OTHER, Categories.TRANSFERS)
    private val LINKED = setOf(Categories.SAVINGS, Categories.TRANSFERS)

    /**
     * [autoCategory]: la categoria che l'app darebbe oggi a un movimento (regole + categorizzatore).
     * [updatedIds]: fra [newIds], i movimenti che esistevano già (provvisori confermati): cambiano solo
     * se hanno ancora la categoria automatica.
     */
    suspend fun relink(
        db: AppDatabase,
        newIds: Set<Int>,
        updatedIds: Set<Int> = emptySet(),
        autoCategory: (Transaction) -> String,
    ) {
        if (newIds.isEmpty()) return
        val accounts = db.accountDao().getAll()
        if (accounts.size < 2) return
        val updates = relinkPlan(accounts, db.transactionDao().getAll(), newIds, autoCategory, updatedIds)
        if (updates.isNotEmpty()) db.transactionDao().updateAll(updates)
    }

    /** Come [relink], con la categoria automatica calcolata dalle regole e dalle categorie salvate. */
    suspend fun relinkWithRules(db: AppDatabase, newIds: Set<Int>) {
        if (newIds.isEmpty()) return
        val rules = db.categoryRuleDao().getAll()
        val categoryNames = db.categoryDao().getAllOnce().map { it.name }
        relink(db, newIds) { Categorizer.categorize(it.description, it.amount, null, rules, categoryNames) }
    }

    /** Parte pura di [relink]: i movimenti da aggiornare, già con la nuova categoria. */
    fun relinkPlan(
        accounts: List<Account>,
        all: List<Transaction>,
        newIds: Set<Int>,
        autoCategory: (Transaction) -> String,
        updatedIds: Set<Int> = emptySet(),
    ): List<Transaction> {
        if (accounts.size < 2) return emptyList()
        val byId = accounts.associateBy { it.id }
        // i pagamenti registrati dalle notifiche (carta) non sono mai giroconti, né da una parte né dall'altra
        val linkable = all.filter { it.source != Transaction.SOURCE_WALLET && it.parsedDate != null }
        val candidates = linkable.filter { it.id in newIds }
        if (candidates.isEmpty()) return emptyList()
        val from = candidates.minOf { it.parsedDate!! }.minusDays(WINDOW_DAYS)
        val to = candidates.maxOf { it.parsedDate!! }.plusDays(WINDOW_DAYS)
        val window = linkable.filter { o -> o.parsedDate!!.let { !it.isBefore(from) && !it.isAfter(to) } }
        val result = LinkedHashMap<Int, Transaction>()
        // giroconti collegati in questo giro: ogni movimento ha al più una controparte
        val pairedWith = HashMap<Int, Int>()

        fun apply(t: Transaction, category: String?) {
            if (category != null && category != t.category) result[t.id] = t.copy(category = category)
        }
        fun current(t: Transaction) = result[t.id] ?: t

        /** [o] è già metà di un giroconto collegato con un movimento diverso da [t]. */
        fun linkedElsewhere(o: Transaction, t: Transaction): Boolean {
            pairedWith[o.id]?.let { return it != t.id }
            if (current(o).category !in LINKED) return false
            val d = o.parsedDate!!
            return linkable.any { m ->
                m.id != t.id && m.id != o.id && m.accountId != o.accountId && current(m).category in LINKED &&
                    abs(m.amount + o.amount) <= AMOUNT_TOLERANCE &&
                    abs(ChronoUnit.DAYS.between(d, m.parsedDate!!)) <= WINDOW_DAYS
            }
        }

        for (t in candidates) {
            val own = byId[t.accountId] ?: continue
            val others = window.filter { it.accountId != t.accountId && !linkedElsewhere(it, t) }
            val date = t.parsedDate!!
            if (t.category !in RECLASSIFIABLE) continue
            // un provvisorio confermato con una categoria scelta a mano resta com'è
            if (t.id in updatedIds && t.category != Categories.TRANSFERS && t.category != autoCategory(t)) continue
            if (own.isSavings && t.amount > 0 && AccountMatcher.isInterest(t.description)) {
                if (afterStart(date, own)) apply(t, Categories.INTEREST)
                continue
            }
            val counterAccount = AccountMatcher.transferCounterpartAccount(t, own, accounts, others) ?: continue
            val savings = if (own.isSavings) own else counterAccount.takeIf { it.isSavings }
            if (!afterStart(date, savings)) continue
            apply(t, AccountMatcher.transferCategory(t, own, accounts, others))

            // la metà più vecchia del giroconto: cambia solo se la categoria è ancora quella automatica
            val partner = AccountMatcher.transferCounterpartTransaction(t, own, others) ?: continue
            pairedWith[t.id] = partner.id
            pairedWith[partner.id] = t.id
            if (partner.id in newIds || partner.category !in RECLASSIFIABLE) continue
            val partnerOwn = byId[partner.accountId] ?: continue
            if (partner.category != Categories.TRANSFERS && partner.category != autoCategory(partner)) continue
            val partnerDate = partner.parsedDate ?: continue
            if (!afterStart(partnerDate, savings)) continue
            apply(partner, AccountMatcher.transferCategory(partner, partnerOwn, accounts, listOf(t)))
        }
        return result.values.toList()
    }

    private fun afterStart(date: LocalDate, savings: Account?): Boolean {
        val start = savings?.startBalanceDate ?: return true
        return date.isAfter(start)
    }
}
