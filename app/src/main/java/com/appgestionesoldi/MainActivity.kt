package com.appgestionesoldi

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import android.os.SystemClock
import com.appgestionesoldi.security.LockScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.appgestionesoldi.ui.screens.AccountPickerScreen
import com.appgestionesoldi.ui.screens.SavingsHomeScreen
import com.appgestionesoldi.ui.screens.savingsCategoryLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.appgestionesoldi.data.SettingsRepository
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.ui.dialogs.AddActionChooser
import com.appgestionesoldi.ui.dialogs.AddTransactionForm
import com.appgestionesoldi.ui.dialogs.CsvMappingDialog
import com.appgestionesoldi.ui.dialogs.SettingsScreen
import com.appgestionesoldi.ui.screens.AnalysisScreen
import com.appgestionesoldi.ui.screens.DashboardScreen
import com.appgestionesoldi.ui.screens.GoalsScreen
import com.appgestionesoldi.ui.screens.SpeseScreen
import com.appgestionesoldi.ui.theme.AppGestioneSoldiTheme
import com.appgestionesoldi.ui.theme.ThemeMode
import com.appgestionesoldi.utils.ColumnDetector
import com.appgestionesoldi.utils.ColumnMapping
import com.appgestionesoldi.utils.StatementTable
import com.appgestionesoldi.utils.readStatement
import com.appgestionesoldi.utils.SavedFormat
import com.appgestionesoldi.utils.toImportedRows
import com.appgestionesoldi.utils.getFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    /** App bloccata finché l'utente non si autentica (se il blocco è attivo). */
    private val locked = mutableStateOf(false)
    private var lockEnabled = false
    private var backgroundSince = 0L
    /** Richiesta dal widget di aprire subito il modulo "nuovo movimento". */
    private val openAddForm = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        // Letto subito, non dal flow: altrimenti i conti si vedrebbero per un attimo prima del blocco
        lockEnabled = runBlocking { SettingsRepository(applicationContext).settings.first().appLock }
        if (savedInstanceState == null || savedInstanceState.getBoolean(STATE_LOCKED, lockEnabled)) locked.value = lockEnabled
        enableEdgeToEdge()
        setContent {
            val viewModel: FinanceViewModel = viewModel(factory = FinanceViewModelFactory(applicationContext))
            val settings by viewModel.settings.collectAsState()
            val dark = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Icone della status bar coerenti con il tema scelto nell'app
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            LaunchedEffect(settings.appLock) { lockEnabled = settings.appLock }
            AppGestioneSoldiTheme(themeMode = settings.themeMode) {
                if (locked.value) LockScreen(onUnlocked = { locked.value = false })
                else FinanceApp(viewModel, openAddForm = openAddForm.value, onAddFormOpened = { openAddForm.value = false })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        backgroundSince = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        com.appgestionesoldi.payments.PaymentListenerService.ensureConnected(this)
        if (lockEnabled && backgroundSince > 0 && SystemClock.elapsedRealtime() - backgroundSince > com.appgestionesoldi.security.AppLock.RELOCK_AFTER_MS) {
            locked.value = true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_LOCKED, locked.value)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_ADD_MOVEMENT) openAddForm.value = true
    }

    companion object {
        const val ACTION_ADD_MOVEMENT = "com.appgestionesoldi.action.ADD_MOVEMENT"
        private const val STATE_LOCKED = "locked"
    }
}

class FinanceViewModelFactory(private val context: android.content.Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        if (modelClass.isAssignableFrom(FinanceViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return FinanceViewModel(AppDatabase.getDatabase(context), SettingsRepository(context), context.applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

private enum class Tab(val route: String, val label: String, val title: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME("dashboard", "Home", "Panoramica", Icons.Outlined.Home, Icons.Filled.Home),
    MOVEMENTS("spese", "Movimenti", "Movimenti", Icons.Outlined.ReceiptLong, Icons.Filled.ReceiptLong),
    GOALS("obiettivi", "Obiettivi", "Obiettivi", Icons.Outlined.Flag, Icons.Filled.Flag),
    ANALYSIS("analisi", "Statistiche", "Statistiche", Icons.Outlined.Insights, Icons.Filled.Insights),
}

private const val SETTINGS_ROUTE = "impostazioni"

/** Nome del conto aperto (un tocco riporta alla scelta del conto) e, sotto, la schermata. */
@Composable
private fun AccountTitle(accountName: String, screen: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = "Cambia conto", onClick = onClick)
            // margine dentro gli angoli arrotondati, che altrimenti tagliano le lettere
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                accountName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        Text(
            screen,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/**
 * All'avvio, con più di un conto, si sceglie il conto; con uno solo si entra nel principale.
 * Il nome del conto in alto riporta alla scelta.
 */
@Composable
fun FinanceApp(viewModel: FinanceViewModel, openAddForm: Boolean = false, onAddFormOpened: () -> Unit = {}) {
    // null finché i conti e l'ultimo conto aperto non sono letti: niente conto sbagliato per un attimo
    val resolved by viewModel.resolvedOpenAccount.collectAsState()
    var showPicker by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var pickerFromAccount by rememberSaveable { mutableStateOf(false) }
    // "nuovo movimento" dal widget: il widget è del conto principale, il modulo si apre lì
    var addFormRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openAddForm) {
        if (openAddForm) {
            viewModel.openAccount(Account.MAIN_ID)
            addFormRequested = true
            showPicker = false
            onAddFormOpened()
        }
    }
    LaunchedEffect(Unit) {
        val list = viewModel.accounts.first { it.isNotEmpty() }
        if (showPicker == null) showPicker = list.size > 1
    }

    val account = resolved
    when {
        showPicker == null || account == null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        showPicker == true -> AccountPickerScreen(
            viewModel = viewModel,
            onOpen = { viewModel.openAccount(it.id); showPicker = false },
            onBack = if (pickerFromAccount) ({ showPicker = false }) else null,
        )
        else -> {
            // conto nuovo, navigazione nuova: si riparte dalla sua Home
            key(account.id) {
                AccountShell(
                    viewModel = viewModel,
                    openAccount = account,
                    // solo quando il principale è davvero aperto, così il modulo non sparisce cambiando conto
                    openAddForm = addFormRequested && account.id == Account.MAIN_ID,
                    onAddFormOpened = { addFormRequested = false },
                    onShowAccounts = { pickerFromAccount = true; showPicker = true },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountShell(
    viewModel: FinanceViewModel,
    openAccount: Account,
    openAddForm: Boolean,
    onAddFormOpened: () -> Unit,
    onShowAccounts: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

    val settings by viewModel.settings.collectAsState()
    val cycle by viewModel.cycle.collectAsState()
    val periodOffset by viewModel.periodOffset.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    // conto di risparmio: solo Home e Movimenti
    val tabs = if (openAccount.isSavings) listOf(Tab.HOME, Tab.MOVEMENTS) else Tab.entries
    val currentPeriodTransactions by viewModel.currentPeriodTransactions.collectAsState(initial = emptyList())
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val budgetSuggestions by viewModel.budgetSuggestions.collectAsState(initial = emptyList())

    var pendingTable by remember { mutableStateOf<StatementTable?>(null) }
    var pendingGuess by remember { mutableStateOf<ColumnMapping?>(null) }
    var showAddChooser by remember { mutableStateOf(false) }
    var showAddForm by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(openAddForm) {
        if (openAddForm) {
            showAddChooser = false
            showAddForm = true
            onAddFormOpened()
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val table = readStatement(context, uri)
                if (table == null || table.headers.isEmpty()) {
                    snackbar.showSnackbar("Impossibile leggere il file. Usa un CSV o un Excel.")
                    return@launch
                }
                val saved = viewModel.savedFormat(ColumnDetector.signature(table.headers))
                val savedRows = saved?.let { withContext(Dispatchers.Default) { table.toImportedRows(it.mapping) } }
                if (saved != null && !savedRows.isNullOrEmpty()) {
                    val known = viewModel.accounts.value.any { it.id == saved.accountId }
                    viewModel.importRows(savedRows, if (known) saved.accountId else openAccount.id)
                } else {
                    pendingGuess = withContext(Dispatchers.Default) { ColumnDetector.detect(table.headers, table.rows).mapping }
                    pendingTable = table
                }
            }
        }
    }
    val launchImport = { filePicker.launch("*/*") }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        viewModel.undoEvents.collect { e ->
            val result = snackbar.showSnackbar(e.message, actionLabel = "Annulla", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) e.undo()
        }
    }

    val categories = remember(currentPeriodTransactions) {
        currentPeriodTransactions.groupBy { it.category }
            .map { it.key to it.value.sumOf { t -> t.amount } }
            .sortedByDescending { kotlin.math.abs(it.second) }
    }

    val isSettings = currentRoute == SETTINGS_ROUTE
    val tabTitle = Tab.entries.firstOrNull { it.route == currentRoute }?.title ?: "Panoramica"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    if (isSettings) Text("Impostazioni", style = MaterialTheme.typography.headlineMedium)
                    else AccountTitle(openAccount.displayName, tabTitle, onClick = onShowAccounts)
                },
                navigationIcon = {
                    if (isSettings) IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                    }
                },
                actions = {
                    if (!isSettings) IconButton(onClick = { navController.navigate(SETTINGS_ROUTE) { launchSingleTop = true } }) {
                        Icon(Icons.Default.Settings, contentDescription = "Impostazioni")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            if (!isSettings) FloatingActionButton(
                onClick = { showAddChooser = true },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                shape = MaterialTheme.shapes.large
            ) { Icon(Icons.Default.Add, contentDescription = "Aggiungi") }
        },
        bottomBar = {
            if (!isSettings) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.secondary,
                            selectedIconColor = MaterialTheme.colorScheme.onSecondary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        )
                    )
                }
            }
        }
    ) { padding ->
        // Su schermi larghi (orizzontale, tablet) il contenuto resta centrato e leggibile,
        // lasciando libero il lato destro per il pulsante +
        Box(modifier = Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            NavHost(
                navController = navController,
                startDestination = Tab.HOME.route,
                modifier = Modifier.widthIn(max = 600.dp)
            ) {
                composable(Tab.HOME.route) {
                    val seeAll = {
                        navController.navigate(Tab.MOVEMENTS.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                    if (openAccount.isSavings) {
                        SavingsHomeScreen(viewModel = viewModel, account = openAccount, onImport = launchImport, onSeeAll = seeAll)
                    } else {
                        DashboardScreen(
                            viewModel = viewModel,
                            cycle = cycle,
                            periodOffset = periodOffset,
                            currentPeriodTransactions = currentPeriodTransactions,
                            categories = categories,
                            onImport = launchImport,
                            onSeeAll = seeAll
                        )
                    }
                }
                composable(Tab.MOVEMENTS.route) {
                    val allTransactions by viewModel.allTransactions.collectAsState(initial = emptyList())
                    if (openAccount.isSavings) {
                        // conto di risparmio: il mese di calendario, giroconti come "Versato"/"Prelevato"
                        val partners by viewModel.transferPartners.collectAsState(initial = emptyMap())
                        val today = LocalDate.now()
                        val thisMonth = remember(allTransactions) {
                            allTransactions.filter { it.parsedDate?.let { d -> d.year == today.year && d.month == today.month } == true }
                        }
                        SpeseScreen(
                            viewModel, thisMonth,
                            today.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ITALIAN)).replaceFirstChar { it.uppercase() },
                            allTransactions,
                            currentRangeLabel = "Questo mese",
                            categoryLabel = { savingsCategoryLabel(it, partners) },
                        )
                    } else {
                        SpeseScreen(viewModel, currentPeriodTransactions, cycle.currentPeriodLabel(periodOffset), allTransactions)
                    }
                }
                composable(Tab.GOALS.route) { GoalsScreen(viewModel) }
                composable(Tab.ANALYSIS.route) { AnalysisScreen(viewModel) }
                composable(SETTINGS_ROUTE) {
                    SettingsScreen(
                        salaryDay = settings.salaryDay,
                        themeMode = settings.themeMode,
                        categories = allCategories,
                        onSalaryDayChange = viewModel::setSalaryDay,
                        onThemeModeChange = viewModel::setThemeMode,
                        onDeleteAll = { showDeleteConfirmation = true },
                        onAddCategory = viewModel::addCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onUpdateCategoryBudget = viewModel::updateCategoryBudget,
                        budgetSuggestions = budgetSuggestions,
                        onApplyBudgets = viewModel::applyBudgets,
                        onExport = viewModel::exportBackup,
                        onRestoreBackup = viewModel::restoreBackup,
                        appLock = settings.appLock,
                        onAppLockChange = viewModel::setAppLock,
                        autoRegisterHabitual = settings.autoRegisterHabitual,
                        onAutoRegisterHabitualChange = viewModel::setAutoRegisterHabitual,
                        onExportCsv = { uri -> viewModel.exportCsv(uri) },
                        onForgetFormats = viewModel::forgetMappings,
                    )
                }
            }
        }
    }

    if (showAddChooser) {
        ModalBottomSheet(onDismissRequest = { showAddChooser = false }) {
            AddActionChooser(
                onManual = { showAddChooser = false; showAddForm = true },
                onImport = { showAddChooser = false; launchImport() }
            )
        }
    }

    if (showAddForm) {
        ModalBottomSheet(
            onDismissRequest = { showAddForm = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            AddTransactionForm(
                categories = allCategories,
                onSave = { desc, amount, cat, date, shared, sharedWith ->
                    viewModel.addManualTransaction(desc, amount, cat, date, shared, sharedWith, accountId = openAccount.id)
                    showAddForm = false
                    scope.launch { snackbar.showSnackbar("Movimento salvato") }
                },
                onCancel = { showAddForm = false }
            )
        }
    }

    pendingTable?.let { table ->
        CsvMappingDialog(
            table = table,
            initial = pendingGuess,
            accounts = accounts,
            defaultAccountId = openAccount.id,
            onDismiss = { pendingTable = null },
            onConfirm = { mapping, accountId ->
                pendingTable = null
                scope.launch {
                    val rows = withContext(Dispatchers.Default) { table.toImportedRows(mapping) }
                    if (rows.isNotEmpty()) viewModel.saveFormat(ColumnDetector.signature(table.headers), SavedFormat(mapping, accountId))
                    viewModel.importRows(rows, accountId)
                }
            }
        )
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Eliminare tutto?") },
            text = { Text("Tutti i movimenti di tutti i conti verranno eliminati definitivamente. Conti, categorie e impostazioni restano.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAllTransactions()
                        showDeleteConfirmation = false
                        scope.launch { snackbar.showSnackbar("Movimenti eliminati") }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text("Annulla") } }
        )
    }
}
