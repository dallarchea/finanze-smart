package com.appgestionesoldi.widget

import android.content.Context
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.SettingsRepository
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.utils.Categories
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlin.math.abs

/** Quello che mostrano i widget: il ciclo corrente, calcolato come nella Panoramica. */
data class WidgetSnapshot(
    val periodLabel: String,
    val income: Double,
    val expenses: Double,
    val saved: Double,
    val pendingCount: Int,
    /** Categorie di spesa più pesanti, dalla maggiore. */
    val topCategories: List<Pair<String, Double>>,
    /** Ultimi movimenti, dal più recente. */
    val recent: List<Transaction>,
) {
    val remaining get() = income - expenses
    val spentRatio: Float
        get() = when {
            income > 0 -> (expenses / income).toFloat()
            expenses > 0 -> 1f
            else -> 0f
        }
}

object WidgetData {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(context: Context): Flow<WidgetSnapshot> {
        val app = context.applicationContext
        val db = AppDatabase.getDatabase(app)
        val cycle = SettingsRepository(app).settings
            .map { FinanceCycle(salaryDay = it.salaryDay) }
            .distinctUntilChanged()
        val transactions = cycle.flatMapLatest { c ->
            db.transactionDao().getTransactionsForPeriod(c.getPeriodStart(), c.getPeriodEnd())
                .map { c.currentPeriodLabel() to it }
        }
        return combine(transactions, db.pendingPaymentDao().observeAll()) { (label, list), pending ->
            snapshot(label, list, pending.size)
        }
    }

    fun snapshot(periodLabel: String, transactions: List<Transaction>, pendingCount: Int): WidgetSnapshot {
        val counted = transactions.filter { !Categories.isExcluded(it.category) }
        return WidgetSnapshot(
            periodLabel = periodLabel,
            income = counted.filter { it.amount > 0 }.sumOf { it.amount },
            expenses = counted.filter { it.amount < 0 }.sumOf { abs(it.amount) },
            saved = -transactions.filter { it.category == Categories.SAVINGS }.sumOf { it.amount },
            pendingCount = pendingCount,
            topCategories = counted.filter { it.amount < 0 }
                .groupBy { it.category }
                .map { (name, list) -> name to list.sumOf { abs(it.amount) } }
                .sortedByDescending { it.second },
            recent = transactions.sortedWith(compareByDescending<Transaction> { it.parsedDate }.thenByDescending { it.id }),
        )
    }
}
