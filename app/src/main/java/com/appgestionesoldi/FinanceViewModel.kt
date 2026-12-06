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
import com.appgestionesoldi.data.TransferLinker
import com.appgestionesoldi.utils.AccountMatcher
import com.appgestionesoldi.utils.Categorizer
import com.appgestionesoldi.utils.ImportedRow
import com.appgestionesoldi.utils.ImportPlanner
import androidx.room.withTransaction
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.appgestionesoldi.utils.OpenAccount
import com.appgestionesoldi.utils.SavingsSummaries
import com.appgestionesoldi.utils.SavingsSummary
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

    val accounts: StateFlow<List<Account>> = db.accountDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Conto scelto in questa sessione: vale subito, senza aspettare il salvataggio. */
    private val chosenAccountId = MutableStateFlow<Int?>(null)

    /**
     * Il conto aperto, null finché conti e ultimo conto salvato non sono letti:
     * l'interfaccia aspetta questo per non mostrare per un attimo il conto sbagliato.
     */
    val resolvedOpenAccount: StateFlow<Account?> = combine(
        db.accountDao().observeAll(), settingsStore.openAccountId, chosenAccountId
    ) { list, saved, chosen ->
        if (list.isEmpty()) return@combine null
        val id = OpenAccount.resolve(chosen ?: saved, list)
        list.firstOrNull { it.id == id }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Il conto aperto nell'app; se l'ultimo aperto non esiste più, il principale. */
    val openAccount: StateFlow<Account> = resolvedOpenAccount.map { it ?: MAIN_PLACEHOLDER }
        .distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, MAIN_PLACEHOLDER)

    /** Id del conto aperto: movimenti, statistiche, ricerca ed esportazione guardano solo questo. */
    val openAccountId: StateFlow<Int> = openAccount.map { it.id }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, Account.MAIN_ID)

    val currentPeriodTransactions: Flow<List<Transaction>> = combine(_periodOffset, cycle, openAccountId) { offset, cycle, id ->
        Triple(id, cycle.getPeriodStart(offset), cycle.getPeriodEnd(offset))
    }.flatMapLatest { (id, start, end) ->
        db.transactionDao().getTransactionsForPeriod(id, start, end)
    }

    val allCategories: Flow<List<Category>> = db.categoryDao().getAllCategories()

    /**
     * Analisi di bilancio e ritmo di spesa dalla stessa sottoscrizione: i 12 cicli chiusi più quello attuale.
     * Il ritmo usa la stessa soglia di spesa straordinaria del report.
     */
    private fun statisticsOf(accountId: Int): Flow<Pair<FinancialReport, CyclePace?>> = cycle.flatMapLatest { currentCycle ->
        db.transactionDao().getTransactionsFrom(accountId, currentCycle.getPeriodStart(-12))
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

    /** Statistiche del principale: obiettivi e budget guardano sempre questo conto. */
    private val mainStatistics: Flow<Pair<FinancialReport, CyclePace?>> = statisticsOf(Account.MAIN_ID)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    private val statistics: Flow<Pair<FinancialReport, CyclePace?>> = openAccountId.flatMapLatest { id ->
        if (id == Account.MAIN_ID) mainStatistics else statisticsOf(id)
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    /** Report del conto aperto (Statistiche). */
    val financialReport: Flow<FinancialReport> = statistics.map { it.first }

    private val mainReport: Flow<FinancialReport> = mainStatistics.map { it.first }

    /** Ritmo di spesa del ciclo in corso rispetto al solito. */
    val cyclePace: Flow<CyclePace?> = statistics.map { it.second }

    /** Uscite attese fino al prossimo stipendio e quanto resta da spendere. */
    val upcoming: Flow<UpcomingForecast> = cycle.flatMapLatest { c ->
        combine(db.transactionDao().getTransactionsFrom(Account.MAIN_ID, c.getPeriodStart(-6)), db.savingsGoalDao().observeAll()) { t, g ->
            UpcomingPlanner.forecast(t, c, g)
        }
    }.flowOn(Dispatchers.Default)

    /** Pagamenti ricorrenti aumentati di recente. */
    val priceChanges: Flow<List<com.appgestionesoldi.utils.PriceChange>> = openAccountId.flatMapLatest { id ->
        db.transactionDao().getTransactionsFrom(id, LocalDate.now().minusMonths(13))
    }.map { com.appgestionesoldi.utils.PriceChanges.detect(it) }
        .flowOn(Dispatchers.Default)

    /** Tutti i movimenti del conto aperto, dal più recente: per cercare oltre il ciclo in corso. */
    val allTransactions: Flow<List<Transaction>> = openAccountId.flatMapLatest { id ->
        db.transactionDao().observeAllNewestFirst(id)
    }

    /** Riepilogo del conto aperto se è un conto di risparmio, altrimenti null. */
    val savingsSummary: Flow<SavingsSummary?> = openAccount.flatMapLatest { acc ->
        if (!acc.isSavings) flowOf(null)
        else db.transactionDao().observeAllNewestFirst(acc.id).map { SavingsSummaries.compute(acc, it, LocalDate.now()) }
    }.flowOn(Dispatchers.Default)

    /**
     * Per i giroconti del conto aperto: id del movimento → nome dell'altro tuo conto coinvolto
     * ("Versato dal Conto principale").
     */
    val transferPartners: Flow<Map<Int, String>> = combine(openAccount, accounts, db.transactionDao().observeAll()) { acc, list, all ->
        if (!acc.isSavings) return@combine emptyMap()
        val others = all.filter { it.accountId != acc.id && it.source != Transaction.SOURCE_WALLET }
        all.filter { it.accountId == acc.id && it.category == Categories.TRANSFERS }
            .mapNotNull { t -> AccountMatcher.transferCounterpartAccount(t, acc, list, others)?.let { t.id to it.displayName } }
            .toMap()
    }.flowOn(Dispatchers.Default)

    /** Conti che si possono eliminare: non il principale, senza movimenti né pagamenti da confermare. */
    val deletableAccountIds: Flow<Set<Int>> = combine(
        accounts, db.transactionDao().observeAll(), db.pendingPaymentDao().observeAll()
    ) { list, all, pending ->
        val used = all.mapTo(HashSet()) { it.accountId } + pending.map { it.accountId }
        list.filter { it.id != Account.MAIN_ID && it.type != Account.TYPE_MAIN && it.id !in used }.mapTo(HashSet()) { it.id }
    }.flowOn(Dispatchers.Default)

    /** Saldo di ogni conto di risparmio, per le schede della scelta del conto. */
    val savingsBalances: Flow<Map<Int, Double>> = combine(accounts, db.transactionDao().observeAll()) { list, all ->
        val byAccount = all.groupBy { it.accountId }
        val today = LocalDate.now()
        list.filter { it.isSavings }.associate { a ->
            a.id to SavingsSummaries.compute(a, byAccount[a.id].orEmpty(), today).balance
        }
    }.flowOn(Dispatchers.Default)

    /** Spese divise di cui aspetti ancora la quota degli altri. */
    val openCredits: Flow<List<Transaction>> = allTransactions.map { list -> list.filter { it.isOpenCredit } }

    /** Pagamenti rilevati dalle notifiche in attesa di conferma. */
    val pendingPayments: Flow<List<PendingPayment>> = db.pendingPaymentDao().observeAll()

    /** Obiettivi di risparmio e spese previste, con quota mensile e stato. */
    val goalPlans: Flow<List<GoalPlan>> = db.savingsGoalDao().observeAll()
        .map { goals -> val today = LocalDate.now(); goals.map { GoalPlanner.plan(it, today) } }

    /** Totale delle quote mensili confrontato con il margine medio degli ultimi cicli. */
    val planSummary: Flow<PlanSummary> = combine(goalPlans, mainReport) { plans, report ->
        GoalPlanner.summary(plans, if (report.monthsAnalyzed > 0) report.avgIncome - report.avgExpenses else null)
    }

    val budgetSuggestions: Flow<List<BudgetSuggestion>> = mainReport.map { GoalPlanner.suggestBudgets(it) }

    /** Spesa media mensile per le necessità: base per il fondo emergenza (3 mesi). */
    val essentialMonthly: Flow<Double> = mainReport.map { r ->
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

    fun confirmPending(payment: PendingPayment, category: String, accountId: Int = payment.accountId) {
        viewModelScope.launch {
            PaymentInbox.confirm(appContext, payment.id, category, accountId)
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

    suspend fun savedFormat(signature: String): com.appgestionesoldi.utils.SavedFormat? = settingsStore.savedFormat(signature)

    suspend fun saveFormat(signature: String, format: com.appgestionesoldi.utils.SavedFormat) =
        settingsStore.saveFormat(signature, format)

    fun forgetMappings() {
        viewModelScope.launch {
            settingsStore.forgetMappings()
            _messages.emit("Formati dimenticati")
        }
    }

    /** Salva i movimenti indicati in un CSV (separatore ";", si apre con Excel). */
    fun exportCsv(uri: android.net.Uri, transactions: List<Transaction>? = null) {
        viewModelScope.launch {
            _messages.emit(
                runCatching {
                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                        val list = transactions ?: db.transactionDao().getAllForAccount(openAccountId.value)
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
                db.transactionDao().getAllForAccount(transaction.accountId).firstOrNull {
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

    /** Apre un conto e lo ricorda per la prossima volta. */
    fun openAccount(id: Int) {
        chosenAccountId.value = id
        _periodOffset.value = 0
        viewModelScope.launch { settingsStore.setOpenAccountId(id) }
    }

    /** Aggiunge un conto (sempre di risparmio: il principale c'è già). */
    fun addAccount(account: Account) {
        viewModelScope.launch {
            val id = db.accountDao().insert(account.copy(id = 0, type = Account.TYPE_SAVINGS)).toInt()
            _messages.emit("Conto aggiunto: ${account.copy(id = id).displayName}")
        }
    }

    fun updateAccount(account: Account) {
        viewModelScope.launch {
            db.accountDao().update(account)
            _messages.emit("Conto aggiornato")
        }
    }

    /** Elimina un conto: mai il principale, né un conto con movimenti o pagamenti da confermare. */
    fun deleteAccount(account: Account) {
        viewModelScope.launch {
            if (account.id == Account.MAIN_ID || account.type == Account.TYPE_MAIN) {
                _messages.emit("Il conto principale non si può eliminare")
                return@launch
            }
            val count = db.accountDao().countTransactions(account.id)
            if (count > 0) {
                _messages.emit("${account.displayName} ha $count ${if (count == 1) "movimento" else "movimenti"}: non si può eliminare")
                return@launch
            }
            if (db.pendingPaymentDao().observeAll().first().any { it.accountId == account.id }) {
                _messages.emit("${account.displayName} ha pagamenti da confermare: non si può eliminare")
                return@launch
            }
            db.accountDao().delete(account)
            _messages.emit("Conto eliminato")
        }
    }

    /** Nuovo saldo di partenza: [balance] a fine giornata di oggi. La storia non cambia. */
    fun correctBalance(account: Account, balance: Double) {
        viewModelScope.launch {
            db.accountDao().update(account.copy(startBalance = balance, startBalanceDate = LocalDate.now()))
            _messages.emit("Saldo corretto")
        }
    }

    /**
     * Importa i movimenti letti da un file: assegna la categoria (regole apprese,
     * categoria della banca, parole chiave) e salta quelli già presenti.
     * Ogni riga va nel conto indicato dalla sua colonna "Conto o carta", altrimenti in [accountId].
     */
    fun importRows(rows: List<ImportedRow>, accountId: Int) {
        viewModelScope.launch {
            if (rows.isEmpty()) {
                _messages.emit("Nessun movimento trovato nel file")
                return@launch
            }
            val rules = db.categoryRuleDao().getAll()
            val categoryNames = db.categoryDao().getAllOnce().map { it.name }
            val accounts = db.accountDao().getAll()
            val byAccount = rows.groupBy { AccountMatcher.accountForCell(it.accountCell, accounts, accountId) }
            // Conteggio per chiave: due movimenti identici nello stesso file sono legittimi,
            // ma reimportando lo stesso file non vanno duplicati.
            val plans = db.withTransaction {
                val newIds = mutableSetOf<Int>()
                val updatedIds = mutableSetOf<Int>()
                val plans = byAccount.map { (id, accountRows) ->
                    val plan = ImportPlanner.plan(db.transactionDao().getAllForAccount(id), accountRows) {
                        Categorizer.categorize(it.description, it.amount, it.bankCategory, rules, categoryNames)
                    }
                    val toInsert = plan.toInsert.map { it.copy(accountId = id) }
                    ensureCategories(toInsert.map { it.category }.toSet() - categoryNames.toSet())
                    plan.toDelete.forEach { db.transactionDao().delete(it) }
                    val inserted = db.transactionDao().insertAll(toInsert)
                    newIds += inserted.map { it.toInt() }
                    newIds += plan.toUpdate.map { it.id }
                    updatedIds += plan.toUpdate.map { it.id }
                    db.transactionDao().updateAll(plan.toUpdate)
                    id to plan
                }
                TransferLinker.relink(db, newIds, updatedIds) {
                    Categorizer.categorize(it.description, it.amount, null, rules, categoryNames)
                }
                plans
            }
            val open = openAccountId.value
            val names = accounts.associate { it.id to it.displayName }
            val text = plans.joinToString("; ") { (id, plan) ->
                val suffix = if (plans.size > 1 || id != open) " in ${names[id] ?: "Conto $id"}" else ""
                plan.message() + suffix
            }
            _messages.emit(text)
        }
    }


    private suspend fun ensureCategories(names: Set<String>) {
        names.filter { it.isNotBlank() }.forEach { db.categoryDao().insert(Category(name = it)) }
    }

    /**
     * [amount] è la tua quota (con segno); [sharedAmount] la parte che ti devono gli altri.
     * Va nel conto [accountId], di solito quello aperto.
     */
    fun addManualTransaction(
        description: String, amount: Double, category: String, date: LocalDate,
        sharedAmount: Double = 0.0, sharedWith: String? = null, accountId: Int = openAccountId.value,
    ) {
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
                        accountId = accountId,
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

    private companion object {
        /** Finché i conti non sono letti dal database. */
        val MAIN_PLACEHOLDER = Account(Account.MAIN_ID, "", "Conto principale", Account.TYPE_MAIN)
    }
}

/** Un'azione appena fatta che si può annullare dallo snackbar. */
class UndoEvent(val message: String, val undo: () -> Unit)
