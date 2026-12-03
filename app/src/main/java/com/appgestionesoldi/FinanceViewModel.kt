package com.appgestionesoldi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appgestionesoldi.data.AppSettings
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.SettingsStore
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.data.database.CategoryRule
import com.appgestionesoldi.data.database.PendingPayment
import com.appgestionesoldi.payments.PaymentInbox
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.utils.Categorizer
import com.appgestionesoldi.utils.ImportedRow
import com.appgestionesoldi.utils.parseDate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import com.appgestionesoldi.ui.theme.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(
    private val db: AppDatabase,
    private val settingsStore: SettingsStore,
    private val appContext: android.content.Context,
) : ViewModel() {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Messaggi brevi da mostrare in uno snackbar. */
    val messages: SharedFlow<String> = _messages

    private val _periodOffset = MutableStateFlow(0)
    val periodOffset: StateFlow<Int> = _periodOffset

    val settings: StateFlow<AppSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val cycle: StateFlow<FinanceCycle> = settings
        .map { FinanceCycle(salaryDay = it.salaryDay) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, FinanceCycle(salaryDay = 27))

    val currentPeriodTransactions: Flow<List<Transaction>> = combine(_periodOffset, cycle) { offset, cycle ->
        Pair(cycle.getPeriodStart(offset), cycle.getPeriodEnd(offset))
    }.flatMapLatest { (start, end) ->
        db.transactionDao().getTransactionsForPeriod(start, end)
    }

    val allCategories: Flow<List<Category>> = db.categoryDao().getAllCategories()

    /** Spese totali degli ultimi 6 cicli, etichettate con il mese di inizio ciclo. */
    val historicalExpenses: Flow<List<Pair<String, Double>>> = cycle.flatMapLatest { currentCycle ->
        val sixMonthsAgo = currentCycle.getPeriodStart(-5)
        db.transactionDao().getTransactionsFrom(sixMonthsAgo).map { transactions ->
            (-5..0).map { offset ->
                val start = currentCycle.getPeriodStart(offset)
                val end = currentCycle.getPeriodEnd(offset)
                val total = transactions
                    .filter { it.parsedDate != null && !it.parsedDate.isBefore(start) && !it.parsedDate.isAfter(end) && it.amount < 0 && !Categories.isExcluded(it.category) }
                    .sumOf { kotlin.math.abs(it.amount) }
                val label = start.format(DateTimeFormatter.ofPattern("MMM", Locale.ITALIAN))
                    .replaceFirstChar { it.uppercase() }
                label to total
            }
        }
    }

    /** Pagamenti rilevati dalle notifiche in attesa di conferma. */
    val pendingPayments: Flow<List<PendingPayment>> = db.pendingPaymentDao().observeAll()

    fun confirmPending(payment: PendingPayment, category: String) {
        viewModelScope.launch {
            PaymentInbox.confirm(appContext, payment.id, category)
            _messages.emit("Registrato: ${payment.merchant}")
        }
    }

    fun dismissPending(payment: PendingPayment) {
        viewModelScope.launch { PaymentInbox.dismiss(appContext, payment.id) }
    }

    fun dismissPaymentTip() {
        viewModelScope.launch { settingsStore.dismissPaymentTip() }
    }

    fun changePeriod(delta: Int) {
        _periodOffset.value += delta
    }

    fun resetPeriod() {
        _periodOffset.value = 0
    }

    fun setSalaryDay(day: Int) {
        viewModelScope.launch { settingsStore.setSalaryDay(day) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    /**
     * Importa i movimenti letti da un file: assegna la categoria (regole apprese,
     * categoria della banca, parole chiave) e salta quelli già presenti.
     */
    fun importRows(rows: List<ImportedRow>) {
        viewModelScope.launch {
            if (rows.isEmpty()) {
                _messages.emit("Nessun movimento trovato nel file")
                return@launch
            }
            val rules = db.categoryRuleDao().getAll()
            val categoryNames = db.categoryDao().getAllOnce().map { it.name }
            // Conteggio per chiave: due movimenti identici nello stesso file sono legittimi,
            // ma reimportando lo stesso file non vanno duplicati.
            val all = db.transactionDao().getAll()
            // Pagamenti già registrati dal wallet: la riga della banca li conferma, non li duplica
            val walletUnmatched = all.filter { it.source == Transaction.SOURCE_WALLET && it.parsedDate != null }.toMutableList()
            val confirmedByBank = mutableListOf<Transaction>()
            val existing = all
                .groupingBy { dedupKey(it.parsedDate, it.amount, it.description) }
                .eachCount().toMutableMap()

            val fresh = rows.mapNotNull { r ->
                val parsed = parseDate(r.date)
                val key = dedupKey(parsed, r.amount, r.description)
                val already = existing[key] ?: 0
                if (already > 0) {
                    existing[key] = already - 1
                    return@mapNotNull null
                }
                if (parsed != null && r.amount < 0) {
                    // la banca contabilizza la spesa fino a qualche giorno dopo il pagamento
                    val match = walletUnmatched.firstOrNull {
                        kotlin.math.abs(it.amount - r.amount) < 0.005 &&
                            !parsed.isBefore(it.parsedDate) && !parsed.isAfter(it.parsedDate!!.plusDays(4))
                    }
                    if (match != null) {
                        walletUnmatched.remove(match)
                        confirmedByBank += match.copy(source = Transaction.SOURCE_IMPORT)
                        return@mapNotNull null
                    }
                }
                Transaction(
                    date = r.date,
                    amount = r.amount,
                    description = r.description,
                    category = Categorizer.categorize(r.description, r.amount, r.bankCategory, rules, categoryNames),
                    parsedDate = parsed
                )
            }
            ensureCategories(fresh.map { it.category }.toSet() - categoryNames.toSet())
            db.transactionDao().insertAll(fresh)
            db.transactionDao().updateAll(confirmedByBank)

            val skipped = rows.size - fresh.size
            _messages.emit(
                when {
                    fresh.isEmpty() && confirmedByBank.isEmpty() -> "Tutti i movimenti erano già stati importati"
                    confirmedByBank.isNotEmpty() -> "Importati ${fresh.size} movimenti · ${confirmedByBank.size} pagamenti wallet confermati"
                    skipped > 0 -> "Importati ${fresh.size} movimenti · $skipped già presenti"
                    else -> "Importati ${fresh.size} movimenti"
                }
            )
        }
    }

    private fun dedupKey(date: LocalDate?, amount: Double, description: String) =
        "$date|${"%.2f".format(Locale.ROOT, amount)}|${description.trim().lowercase()}"

    private suspend fun ensureCategories(names: Set<String>) {
        names.filter { it.isNotBlank() }.forEach { db.categoryDao().insert(Category(name = it)) }
    }

    fun addManualTransaction(description: String, amount: Double, category: String, date: LocalDate) {
        viewModelScope.launch {
            db.transactionDao().insertAll(
                listOf(
                    Transaction(
                        date = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                        amount = amount,
                        description = description.trim(),
                        category = category,
                        parsedDate = date,
                        source = Transaction.SOURCE_MANUAL
                    )
                )
            )
        }
    }

    /**
     * Cambia categoria e la ricorda: i movimenti dello stesso esercente (già presenti
     * e importati in futuro) finiscono nella stessa categoria.
     */
    fun updateTransactionCategory(transaction: Transaction, newCategory: String) {
        viewModelScope.launch {
            val key = Categorizer.merchantKey(transaction.description)
            if (key.isBlank()) {
                db.transactionDao().update(transaction.copy(category = newCategory))
                return@launch
            }
            db.categoryRuleDao().upsert(CategoryRule(merchantKey = key, category = newCategory))
            val similar = db.transactionDao().getAll().filter {
                Categorizer.merchantKey(it.description) == key && it.category != newCategory &&
                    // un rimborso non diventa una spesa e viceversa
                    (it.amount > 0) == (transaction.amount > 0)
            }
            db.transactionDao().updateAll(similar.map { it.copy(category = newCategory) })
            val others = similar.count { it.id != transaction.id }
            if (others > 0) _messages.emit("Spostati in $newCategory anche $others movimenti simili")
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
