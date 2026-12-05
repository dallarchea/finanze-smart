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
import com.appgestionesoldi.data.database.learn
import com.appgestionesoldi.payments.PaymentInbox
import com.appgestionesoldi.utils.Categories
import com.appgestionesoldi.utils.Categorizer
import com.appgestionesoldi.utils.ImportedRow
import com.appgestionesoldi.utils.ProvisionalReconciler
import com.appgestionesoldi.utils.parseDate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import com.appgestionesoldi.ui.theme.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.appgestionesoldi.utils.CyclePace
import com.appgestionesoldi.utils.CyclePaceCalculator
import com.appgestionesoldi.utils.FinancialAnalysis
import kotlinx.coroutines.flow.shareIn
import com.appgestionesoldi.utils.FinancialReport
import kotlinx.coroutines.flow.debounce
import com.appgestionesoldi.widget.FinanceWidgets
import com.appgestionesoldi.data.database.SavingsGoal
import com.appgestionesoldi.planner.PlannerAlerts
import com.appgestionesoldi.utils.BudgetSuggestion
import com.appgestionesoldi.utils.GoalPlan
import com.appgestionesoldi.utils.GoalPlanner
import com.appgestionesoldi.utils.PlanSummary
import com.appgestionesoldi.utils.UpcomingForecast
import com.appgestionesoldi.utils.UpcomingPlanner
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

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class FinanceViewModel(
    private val db: AppDatabase,
    private val settingsStore: SettingsStore,
    private val appContext: android.content.Context,
) : ViewModel() {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    private val _undo = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 2)
    /** Azioni annullabili: lo snackbar mostra "Annulla". */
    val undoEvents: SharedFlow<UndoEvent> = _undo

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

    /**
     * Analisi di bilancio e ritmo di spesa dalla stessa sottoscrizione: i 12 cicli chiusi più quello attuale.
     * Il ritmo usa la stessa soglia di spesa straordinaria del report.
     */
    private val statistics: Flow<Pair<FinancialReport, CyclePace?>> = cycle.flatMapLatest { currentCycle ->
        db.transactionDao().getTransactionsFrom(currentCycle.getPeriodStart(-12))
            .map { transactions ->
                val report = FinancialAnalysis.analyze(transactions, currentCycle, cyclesBack = 13)
                val pace = CyclePaceCalculator.compute(
                    transactions, currentCycle,
                    oneOffThreshold = FinancialAnalysis.oneOffThreshold(report.avgExpenses),
                    categoryMonthlyAvg = report.categories.associate { it.name to it.average },
                )
                report to pace
            }
    }.flowOn(Dispatchers.Default)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    val financialReport: Flow<FinancialReport> = statistics.map { it.first }

    /** Ritmo di spesa del ciclo in corso rispetto al solito. */
    val cyclePace: Flow<CyclePace?> = statistics.map { it.second }

    /** Uscite attese fino al prossimo stipendio e quanto resta da spendere. */
    val upcoming: Flow<UpcomingForecast> = cycle.flatMapLatest { c ->
        combine(db.transactionDao().getTransactionsFrom(c.getPeriodStart(-6)), db.savingsGoalDao().observeAll()) { t, g ->
            UpcomingPlanner.forecast(t, c, g)
        }
    }.flowOn(Dispatchers.Default)

    /** Pagamenti ricorrenti aumentati di recente. */
    val priceChanges: Flow<List<com.appgestionesoldi.utils.PriceChange>> = db.transactionDao()
        .getTransactionsFrom(LocalDate.now().minusMonths(13))
        .map { com.appgestionesoldi.utils.PriceChanges.detect(it) }
        .flowOn(Dispatchers.Default)

    /** Tutti i movimenti, dal più recente: per cercare oltre il ciclo in corso. */
    val allTransactions: Flow<List<Transaction>> = db.transactionDao().observeAllNewestFirst()

    /** Spese divise di cui aspetti ancora la quota degli altri. */
    val openCredits: Flow<List<Transaction>> = allTransactions.map { list -> list.filter { it.isOpenCredit } }

    /** Pagamenti rilevati dalle notifiche in attesa di conferma. */
    val pendingPayments: Flow<List<PendingPayment>> = db.pendingPaymentDao().observeAll()

    /** Obiettivi di risparmio e spese previste, con quota mensile e stato. */
    val goalPlans: Flow<List<GoalPlan>> = db.savingsGoalDao().observeAll()
        .map { goals -> val today = LocalDate.now(); goals.map { GoalPlanner.plan(it, today) } }

    /** Totale delle quote mensili confrontato con il margine medio degli ultimi cicli. */
    val planSummary: Flow<PlanSummary> = combine(goalPlans, financialReport) { plans, report ->
        GoalPlanner.summary(plans, if (report.monthsAnalyzed > 0) report.avgIncome - report.avgExpenses else null)
    }

    val budgetSuggestions: Flow<List<BudgetSuggestion>> = financialReport.map { GoalPlanner.suggestBudgets(it) }

    /** Spesa media mensile per le necessità: base per il fondo emergenza (3 mesi). */
    val essentialMonthly: Flow<Double> = financialReport.map { r ->
        r.categories.filter { it.name in FinancialAnalysis.NEEDS_CATEGORIES }.sumOf { it.average }
    }

    init {
        // Tiene allineati i widget della Home con quello che succede nell'app
        viewModelScope.launch {
            combine(db.transactionDao().observeAll(), db.pendingPaymentDao().observeAll(), settings) { _, _, _ -> }
                .debounce(800)
                .collect { FinanceWidgets.refresh(appContext) }
        }
        // Avvisi sui budget quando cambiano movimenti o budget
        viewModelScope.launch {
            combine(db.transactionDao().observeAll(), db.categoryDao().getAllCategories(), settings) { _, _, _ -> }
                .debounce(1500)
                .collect {
                    PlannerAlerts.checkBudgets(appContext)
                    PlannerAlerts.checkPriceChanges(appContext)
                }
        }
        PlannerAlerts.schedule(appContext)
        com.appgestionesoldi.payments.ListenerWatchdog.schedule(appContext)
    }

    fun saveGoal(goal: SavingsGoal) {
        viewModelScope.launch {
            if (goal.id == 0) db.savingsGoalDao().insert(goal) else db.savingsGoalDao().update(goal)
            PlannerAlerts.checkDueDates(appContext)
        }
    }

    fun deleteGoal(goal: SavingsGoal) {
        viewModelScope.launch { db.savingsGoalDao().delete(goal) }
    }

    /** Aggiunge (o toglie, con importo negativo) soldi accantonati. */
    fun addToGoal(goal: SavingsGoal, amount: Double) {
        viewModelScope.launch {
            val updated = goal.copy(saved = (goal.saved + amount).coerceAtLeast(0.0))
            db.savingsGoalDao().update(updated)
            if (updated.saved >= updated.target && goal.saved < goal.target) {
                _messages.emit(if (goal.isPlannedExpense) "${goal.name}: accantonato tutto" else "Obiettivo ${goal.name} raggiunto!")
            }
        }
    }

    /** Spesa prevista pagata: le annuali ripartono per l'anno dopo, le altre si chiudono. */
    fun markPlannedPaid(goal: SavingsGoal) {
        viewModelScope.launch {
            val next = GoalPlanner.afterPayment(goal)
            if (next != null) {
                db.savingsGoalDao().update(next)
                _messages.emit("${goal.name} pagata · prossima scadenza ${next.dueDate!!.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN))}")
            } else {
                db.savingsGoalDao().delete(goal)
                _messages.emit("${goal.name} pagata")
            }
        }
    }

    fun exportBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            _messages.emit(
                runCatching { com.appgestionesoldi.data.Backup.export(appContext, uri) }.fold(
                    { "Backup salvato: ${it.transactions} movimenti, ${it.categories} categorie, ${it.goals} obiettivi" },
                    { "Backup non riuscito: ${it.message}" }
                )
            )
        }
    }

    fun restoreBackup(root: org.json.JSONObject, summary: com.appgestionesoldi.data.BackupSummary) {
        viewModelScope.launch {
            _messages.emit(
                runCatching { com.appgestionesoldi.data.Backup.restore(appContext, root) }.fold(
                    { "Ripristinati ${summary.transactions} movimenti e ${summary.goals} obiettivi" },
                    { "Ripristino non riuscito: ${it.message}" }
                )
            )
        }
    }

    fun applyBudgets(suggestions: List<BudgetSuggestion>) {
        viewModelScope.launch {
            val byName = db.categoryDao().getAllOnce().associateBy { it.name }
            suggestions.forEach { s ->
                val existing = byName[s.category]
                if (existing != null) db.categoryDao().update(existing.copy(budget = s.suggested))
                else db.categoryDao().insert(Category(name = s.category, budget = s.suggested))
            }
            _messages.emit("Budget impostati su ${suggestions.size} categorie")
        }
    }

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

    fun setAppLock(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAppLock(enabled) }
    }

    fun setAutoRegisterHabitual(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoRegisterHabitual(enabled) }
    }

    /** Salva i movimenti indicati in un CSV (separatore ";", si apre con Excel). */
    fun exportCsv(uri: android.net.Uri, transactions: List<Transaction>? = null) {
        viewModelScope.launch {
            _messages.emit(
                runCatching {
                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                        val list = transactions ?: db.transactionDao().getAll()
                        val bytes = "﻿".toByteArray() + com.appgestionesoldi.utils.CsvExport.build(list).toByteArray()
                        appContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: error("Impossibile scrivere il file")
                        list.size
                    }
                }.fold({ "Esportati $it movimenti" }, { "Esportazione non riuscita: ${it.message}" })
            )
        }
    }

    /**
     * Gli altri ti hanno restituito la loro quota. Se il rimborso è arrivato come bonifico
     * (stesso importo, nome nella descrizione) lo segna come giroconto, così non conta come entrata.
     */
    fun settleCredit(transaction: Transaction) {
        viewModelScope.launch {
            db.transactionDao().update(transaction.copy(sharedSettled = true))
            val person = transaction.sharedWith?.trim()?.split(" ")?.firstOrNull()?.lowercase()?.takeIf { it.length >= 3 }
            val since = transaction.parsedDate ?: LocalDate.MIN
            val refund = person?.let { p ->
                db.transactionDao().getAll().firstOrNull {
                    it.amount > 0 && it.category == Categories.INCOME && kotlin.math.abs(it.amount - transaction.sharedAmount) < 0.005 &&
                        it.parsedDate?.isBefore(since) == false && it.description.lowercase().contains(p)
                }
            }
            if (refund != null) {
                db.transactionDao().update(refund.copy(category = Categories.TRANSFERS))
                _messages.emit("Saldato · il bonifico di ${transaction.sharedWith} non conta come entrata")
            } else {
                _messages.emit("${transaction.sharedWith ?: "Quota"} saldata")
            }
        }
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
            val saved = db.transactionDao().getAll()
            // Provvisori: quelli contabilizzati nel file diventano il movimento vero, quelli annullati si tolgono
            val reconciliation = ProvisionalReconciler.reconcile(saved, rows)
            val confirmedProvisional = reconciliation.confirmed.map { (p, r) ->
                // l'importo della banca è il totale: per una spesa divisa la tua quota resta il totale meno la parte degli altri
                p.copy(
                    date = r.date,
                    parsedDate = parseDate(r.date),
                    description = r.description,
                    amount = if (r.amount < 0) r.amount + p.sharedAmount else r.amount,
                    source = Transaction.SOURCE_IMPORT,
                )
            }
            val settled = (reconciliation.confirmed.map { it.first.id } + reconciliation.removed.map { it.id }).toSet()
            val all = saved.filter { it.id !in settled }
            val remainingRows = reconciliation.remainingRows
            // Movimenti già registrati da una notifica (wallet o banca): la riga dell'estratto conto li conferma, non li duplica
            val walletUnmatched = all.filter { it.source == Transaction.SOURCE_WALLET && it.parsedDate != null }.toMutableList()
            val confirmedByBank = mutableListOf<Transaction>()
            // per le spese divise l'estratto conto riporta il totale, non la tua quota
            val existing = all
                .groupingBy { dedupKey(it.parsedDate, com.appgestionesoldi.utils.MovementSearch.totalAmount(it), it.description) }
                .eachCount().toMutableMap()

            val fresh = remainingRows.mapNotNull { r ->
                val parsed = parseDate(r.date)
                val key = dedupKey(parsed, r.amount, r.description)
                val already = existing[key] ?: 0
                if (already > 0) {
                    existing[key] = already - 1
                    return@mapNotNull null
                }
                if (parsed != null) {
                    // la banca contabilizza il movimento fino a qualche giorno dopo la notifica
                    val match = walletUnmatched.firstOrNull {
                        kotlin.math.abs(com.appgestionesoldi.utils.MovementSearch.totalAmount(it) - r.amount) < 0.005 &&
                            !parsed.isBefore(it.parsedDate) && !parsed.isAfter(it.parsedDate!!.plusDays(4))
                    }
                    if (match != null) {
                        // un provvisorio non conferma la notifica: resta "Notifica" finché arriva la riga contabilizzata
                        if (!r.pending) {
                            walletUnmatched.remove(match)
                            confirmedByBank += match.copy(source = Transaction.SOURCE_IMPORT)
                        }
                        return@mapNotNull null
                    }
                }
                Transaction(
                    date = r.date,
                    amount = r.amount,
                    description = r.description,
                    category = Categorizer.categorize(r.description, r.amount, r.bankCategory, rules, categoryNames),
                    parsedDate = parsed,
                    source = if (r.pending) Transaction.SOURCE_PROVISIONAL else Transaction.SOURCE_IMPORT
                )
            }
            ensureCategories(fresh.map { it.category }.toSet() - categoryNames.toSet())
            reconciliation.removed.forEach { db.transactionDao().delete(it) }
            db.transactionDao().insertAll(fresh)
            db.transactionDao().updateAll(confirmedByBank + confirmedProvisional)

            val skipped = remainingRows.size - fresh.size
            val provisionalNew = fresh.count { it.source == Transaction.SOURCE_PROVISIONAL }
            val base = when {
                fresh.isEmpty() && confirmedByBank.isEmpty() && confirmedProvisional.isEmpty() && reconciliation.removed.isEmpty() ->
                    "Tutti i movimenti erano già stati importati"
                confirmedByBank.isNotEmpty() -> "Importati ${fresh.size} movimenti · ${confirmedByBank.size} già registrati dalle notifiche"
                skipped > 0 -> "Importati ${fresh.size} movimenti · $skipped già presenti"
                else -> "Importati ${fresh.size} movimenti"
            }
            val extras = buildList {
                if (provisionalNew > 0) add(if (provisionalNew == 1) "1 provvisorio" else "$provisionalNew provvisori")
                if (confirmedProvisional.isNotEmpty()) add(if (confirmedProvisional.size == 1) "1 provvisorio confermato" else "${confirmedProvisional.size} provvisori confermati")
                if (reconciliation.removed.isNotEmpty()) add(if (reconciliation.removed.size == 1) "1 provvisorio tolto" else "${reconciliation.removed.size} provvisori tolti")
            }
            _messages.emit((listOf(base) + extras).joinToString(" · "))
        }
    }

    private fun dedupKey(date: LocalDate?, amount: Double, description: String) =
        "$date|${"%.2f".format(Locale.ROOT, amount)}|${description.trim().lowercase()}"

    private suspend fun ensureCategories(names: Set<String>) {
        names.filter { it.isNotBlank() }.forEach { db.categoryDao().insert(Category(name = it)) }
    }

    /** [amount] è la tua quota (con segno); [sharedAmount] la parte che ti devono gli altri. */
    fun addManualTransaction(description: String, amount: Double, category: String, date: LocalDate, sharedAmount: Double = 0.0, sharedWith: String? = null) {
        viewModelScope.launch {
            db.transactionDao().insertAll(
                listOf(
                    Transaction(
                        date = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                        amount = amount,
                        description = description.trim(),
                        category = category,
                        parsedDate = date,
                        source = Transaction.SOURCE_MANUAL,
                        sharedAmount = sharedAmount,
                        sharedWith = sharedWith?.trim()?.takeIf { sharedAmount > 0 && it.isNotBlank() },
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
            _undo.emit(UndoEvent("Movimento eliminato") { viewModelScope.launch { db.transactionDao().insert(transaction) } })
        }
    }

    /** Salva le modifiche; se cambia la categoria la ricorda per i movimenti simili, come dal menu. */
    fun updateTransaction(
        original: Transaction, description: String, amount: Double, category: String, date: LocalDate,
        sharedAmount: Double = original.sharedAmount, sharedWith: String? = original.sharedWith,
    ) {
        viewModelScope.launch {
            val shared = sharedAmount.coerceAtLeast(0.0)
            val updated = original.copy(
                description = description.trim().ifBlank { original.description },
                amount = amount,
                parsedDate = date,
                date = if (date == original.parsedDate) original.date else date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                sharedAmount = shared,
                sharedWith = sharedWith?.trim()?.takeIf { shared > 0 && it.isNotBlank() },
                sharedSettled = original.sharedSettled && shared > 0,
            )
            db.transactionDao().update(updated)
            // Nome di un pagamento rilevato corretto a mano: lo ricordiamo per i prossimi e per quelli già registrati
            if (original.source == Transaction.SOURCE_WALLET && updated.description != original.description) {
                db.merchantAliasDao().learn(original.description, updated.description)
                val same = db.transactionDao().getAll().filter {
                    it.id != original.id && it.source == Transaction.SOURCE_WALLET && it.description.trim().equals(original.description.trim(), ignoreCase = true)
                }
                db.transactionDao().updateAll(same.map { it.copy(description = updated.description) })
                if (same.isNotEmpty()) _messages.emit("Rinominati anche ${same.size} pagamenti di ${original.description}")
            }
            if (category != original.category) updateTransactionCategory(updated, category)
            else _messages.emit("Movimento aggiornato")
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

/** Un'azione appena fatta che si può annullare dallo snackbar. */
class UndoEvent(val message: String, val undo: () -> Unit)
