package com.appgestionesoldi

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.appgestionesoldi.ui.theme.AppGestioneSoldiTheme
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.ViewModelProvider
import com.appgestionesoldi.data.database.AppDatabase
import androidx.navigation.compose.*
import com.appgestionesoldi.ui.dialogs.CsvMappingDialog
import com.appgestionesoldi.ui.dialogs.SettingsDialog
import com.appgestionesoldi.ui.screens.AnalysisScreen
import com.appgestionesoldi.ui.screens.DashboardScreen
import com.appgestionesoldi.utils.extractHeaders
import com.appgestionesoldi.utils.getFileName
import com.appgestionesoldi.utils.parseCsvData
import com.appgestionesoldi.utils.parseExcelData

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppGestioneSoldiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FinanceApp()
                }
            }
        }
    }
}

class FinanceViewModelFactory(private val context: android.content.Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        if (modelClass.isAssignableFrom(FinanceViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return FinanceViewModel(AppDatabase.getDatabase(context)) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceApp() {
    val viewModel: FinanceViewModel = viewModel(factory = FinanceViewModelFactory(LocalContext.current))
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var showMappingDialog by remember { mutableStateOf(false) }
    var csvHeaders by remember { mutableStateOf<List<String>>(emptyList()) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedFileUri = uri
            showMappingDialog = true // We will extract headers inside the dialog logic
        }
    }

    val cycle by viewModel.cycle.collectAsState()
    val periodOffset by viewModel.periodOffset.collectAsState()
    val currentPeriodTransactions by viewModel.currentPeriodTransactions.collectAsState(initial = emptyList())
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val navController = rememberNavController()

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    
    val categories = remember(currentPeriodTransactions) {
        currentPeriodTransactions.groupBy { it.category }
            .map { it.key to it.value.sumOf { t -> t.amount } }
            .sortedByDescending { kotlin.math.abs(it.second) }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { filePickerLauncher.launch("*/*") }) {
                Icon(Icons.Default.Add, contentDescription = "Importa file")
            }
        },
        topBar = {
            TopAppBar(
                title = { Text("Finanze Smart") },
                actions = {
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Impostazioni")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                listOf("Dashboard", "Spese", "Analisi").forEach { label ->
                    NavigationBarItem(
                        selected = navController.currentBackStackEntryAsState().value?.destination?.route == label.lowercase(),
                        onClick = { navController.navigate(label.lowercase()) { launchSingleTop = true } },
                        icon = {
                            Icon(
                                when (label) {
                                    "Dashboard" -> Icons.Default.PieChart
                                    "Spese" -> Icons.Default.CalendarToday
                                    else -> Icons.Default.Analytics
                                },
                                contentDescription = null
                            )
                        },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.padding(paddingValues)) {
            NavHost(navController = navController, startDestination = "dashboard") {
                 composable("dashboard") {
                    DashboardScreen(
                        viewModel = viewModel,
                        cycle = cycle,
                        periodOffset = periodOffset,
                        currentPeriodTransactions = currentPeriodTransactions,
                        categories = categories
                    )
                }
                composable("analisi") {
                    AnalysisScreen(viewModel = viewModel)
                }
                composable("spese") {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Schermata Spese (da implementare)")
                    }
                }
            }
            if (showSettingsDialog) {
                SettingsDialog(
                    currentCycle = cycle,
                    categories = allCategories,
                    onDismiss = { showSettingsDialog = false },
                    onDeleteAll = {
                        showDeleteConfirmationDialog = true
                    },
                    onAddCategory = { viewModel.addCategory(it) },
                    onDeleteCategory = { viewModel.deleteCategory(it) },
                    onUpdateCategoryBudget = { category, budget -> viewModel.updateCategoryBudget(category, budget) },
                    onSaveCycle = { newCycle ->
                        viewModel.updateCycle(newCycle)
                        showSettingsDialog = false
                    }
                )
            }

            if (showMappingDialog) {
                val context = LocalContext.current
                val coroutineScope = rememberCoroutineScope()
                LaunchedEffect(selectedFileUri) {
                    selectedFileUri?.let { uri ->
                        val extractedHeaders = extractHeaders(context, uri)
                        if (extractedHeaders.isNotEmpty()) {
                            csvHeaders = extractedHeaders
                        }
                    }
                }
                CsvMappingDialog(
                    headers = csvHeaders,
                    onDismiss = { showMappingDialog = false },
                    onConfirm = { dateCol, amountCol, descCol ->
                        showMappingDialog = false
                        selectedFileUri?.let { uri ->
                            coroutineScope.launch {
                                val fileName = getFileName(context, uri)
                                val isExcel = fileName.endsWith(".xls") || fileName.endsWith(".xlsx")
                                val newTransactions = if (isExcel) {
                                    parseExcelData(context, uri, dateCol, amountCol, descCol, csvHeaders, allCategories)
                                } else {
                                    parseCsvData(context, uri, dateCol, amountCol, descCol, allCategories)
                                }
                                viewModel.addTransactions(newTransactions)
                            }
                        }
                    }
                )
            }

            if (showDeleteConfirmationDialog) {
                AlertDialog(
                    onDismissRequest = { showDeleteConfirmationDialog = false },
                    title = { Text("Conferma Eliminazione") },
                    text = { Text("Sei sicuro di voler eliminare TUTTE le transazioni? Questa azione è irreversibile.") },
                    confirmButton = {
                        Button(onClick = {
                            viewModel.deleteAllTransactions()
                            showDeleteConfirmationDialog = false
                            showSettingsDialog = false
                        }) { Text("Elimina Tutto") }
                    },
                    dismissButton = {
                        Button(onClick = { showDeleteConfirmationDialog = false }) { Text("Annulla") }
                    }
                )
            }
        }
    }
}
