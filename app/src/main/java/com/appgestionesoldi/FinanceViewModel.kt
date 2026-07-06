package com.appgestionesoldi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

class FinanceViewModel(private val db: AppDatabase) : ViewModel() {
    private val _periodOffset = MutableStateFlow(0)
    val periodOffset: StateFlow<Int> = _periodOffset

    private val _cycle = MutableStateFlow(FinanceCycle(salaryDay = 27, monthlyBudget = 2500.0))
    val cycle: StateFlow<FinanceCycle> = _cycle

    val currentPeriodTransactions: Flow<List<Transaction>> = combine(_periodOffset, _cycle) { offset, cycle ->
        Pair(cycle.getPeriodStart(offset), cycle.getPeriodEnd(offset))
    }.flatMapLatest { (start, end) ->
        db.transactionDao().getTransactionsForPeriod(start, end)
    }

    val allCategories: Flow<List<Category>> = db.categoryDao().getAllCategories()

    val historicalExpenses: Flow<Map<String, Double>> = cycle.flatMapLatest { currentCycle ->
        val sixMonthsAgo = currentCycle.getPeriodStart(-5)
        db.transactionDao().getTransactionsFrom(sixMonthsAgo).map { transactions ->
            (-5..0).associate { offset ->
                val start = currentCycle.getPeriodStart(offset)
                val end = currentCycle.getPeriodEnd(offset)
                val total = transactions
                    .filter { it.parsedDate != null && !it.parsedDate.isBefore(start) && !it.parsedDate.isAfter(end) && it.amount < 0 }
                    .sumOf { kotlin.math.abs(it.amount) }
                val label = start.format(DateTimeFormatter.ofPattern("MMM"))
                Pair(label, total)
            }
        }
    }

    fun changePeriod(delta: Int) {
        _periodOffset.value += delta
    }

    fun updateCycle(newCycle: FinanceCycle) {
        _cycle.value = newCycle
    }

    fun addTransactions(transactions: List<Transaction>) {
        viewModelScope.launch {
            db.transactionDao().insertAll(transactions)
        }
    }

    fun updateTransactionCategory(transaction: Transaction, newCategory: String) {
        viewModelScope.launch {
            db.transactionDao().update(transaction.copy(category = newCategory))
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            db.transactionDao().delete(transaction)
        }
    }

    fun deleteAllTransactions() {
        viewModelScope.launch {
            db.transactionDao().deleteAll()
        }
    }

    fun addCategory(name: String) {
        viewModelScope.launch {
            if (name.isNotBlank()) db.categoryDao().insert(Category(name = name.trim()))
        }
    }

    fun deleteCategory(category: Category) {
        viewModelScope.launch {
            db.categoryDao().delete(category)
        }
    }

    fun updateCategoryBudget(category: Category, budget: Double) {
        viewModelScope.launch {
            db.categoryDao().update(category.copy(budget = budget))
        }
    }
}