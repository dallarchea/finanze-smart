package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import java.time.LocalDate
import kotlin.math.abs

/**
 * Abitudini di spesa ricavate dai movimenti: esercenti abituali (registrati senza chiedere)
 * e spese insolite (molto più alte del solito per quell'esercente o quella categoria).
 */
object SpendingHabits {
    /** Pagamenti allo stesso esercente negli ultimi [HABIT_DAYS] giorni perché sia "abituale". */
    const val HABIT_MIN_COUNT = 3
    const val HABIT_DAYS = 120L

    /** True se il movimento è una spesa fatta da questo esercente (anche se la banca lo scrive in modo diverso). */
    fun isFromMerchant(t: Transaction, merchant: String): Boolean {
        val m = PaymentDedup.normalize(merchant)
        if (m.length < 3 || t.amount >= 0) return false
        val d = PaymentDedup.normalize(t.description)
        return d == m || PaymentDedup.sameMerchant(d, m) || (m.length >= 4 && d.contains(m))
    }

    private fun spendable(t: Transaction) = t.amount < 0 && !Categories.isExcluded(t.category) && t.parsedDate != null

    /** True se da questo esercente hai pagato almeno [HABIT_MIN_COUNT] volte negli ultimi mesi. */
    fun isHabitual(merchant: String, history: List<Transaction>, today: LocalDate = LocalDate.now()): Boolean {
        val from = today.minusDays(HABIT_DAYS)
        return history.count { spendable(it) && !it.parsedDate!!.isBefore(from) && isFromMerchant(it, merchant) } >= HABIT_MIN_COUNT
    }

    /**
     * Se la spesa è molto più alta del solito restituisce il motivo da mostrare, altrimenti null.
     * Prima confronta con lo stesso esercente, poi con la categoria.
     */
    fun unusualReason(
        merchant: String,
        category: String,
        amount: Double,
        history: List<Transaction>,
        today: LocalDate = LocalDate.now(),
    ): String? {
        if (amount >= 0 || Categories.isExcluded(category)) return null
        val spent = abs(amount)

        val sameMerchant = history.filter { spendable(it) && !it.parsedDate!!.isBefore(today.minusDays(365)) && isFromMerchant(it, merchant) }
            .map { abs(it.amount) }
        if (sameMerchant.size >= 3) {
            val usual = median(sameMerchant)
            return if (spent >= maxOf(usual * 3, usual + 15)) "Di solito qui spendi circa ${FinancialAnalysis.euro(usual)}" else null
        }

        val sameCategory = history.filter {
            spendable(it) && it.category == category && it.category != "Contanti" && !it.parsedDate!!.isBefore(today.minusDays(90))
        }.map { abs(it.amount) }
        if (sameCategory.size >= 8) {
            val usual = median(sameCategory)
            val p90 = percentile(sameCategory, 0.9)
            if (spent >= maxOf(p90 * 2, usual + 30)) return "Molto più del solito per $category (di solito ${FinancialAnalysis.euro(usual)})"
        }
        return null
    }

    fun median(values: List<Double>): Double = percentile(values, 0.5)

    private fun percentile(values: List<Double>, p: Double): Double {
        val sorted = values.sorted()
        if (sorted.isEmpty()) return 0.0
        val pos = p * (sorted.size - 1)
        val lo = sorted[pos.toInt()]
        val hi = sorted[minOf(pos.toInt() + 1, sorted.size - 1)]
        return lo + (hi - lo) * (pos - pos.toInt())
    }
}
