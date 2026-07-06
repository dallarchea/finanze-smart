package com.appgestionesoldi

import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.text.input.KeyboardType
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.ui.theme.AppGestioneSoldiTheme
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import java.text.SimpleDateFormat
import java.util.Locale
import android.provider.OpenableColumns
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.IconButton
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.Category
import androidx.lifecycle.ViewModel
import androidx.navigation.compose.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceApp() {
    val context = LocalContext.current
    val viewModel: FinanceViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FinanceViewModel(AppDatabase.getDatabase(context)) as T
            }
        }
    )

    val cycle by viewModel.cycle.collectAsState()
    val periodOffset by viewModel.periodOffset.collectAsState()
    val currentPeriodTransactions by viewModel.currentPeriodTransactions.collectAsState(initial = emptyList())
    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val navController = rememberNavController()

    val insights = listOf(
        "Budget residuo: € 820,00",
        "Spesa maggiore: Ristoranti 24%",
        "Suggerimento IA: riduci i piccoli pagamenti ricorrenti del 10%"
    )
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var showMappingDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    var csvHeaders by remember { mutableStateOf<List<String>>(emptyList()) }
    
    val categories = remember(currentPeriodTransactions) {
        currentPeriodTransactions.groupBy { it.category }
            .map { it.key to it.value.sumOf { t -> t.amount } }
            .sortedByDescending { kotlin.math.abs(it.second) }
    }

    val coroutineScope = rememberCoroutineScope()

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedFileUri = uri
            coroutineScope.launch {
                val headers = extractCsvHeaders(context, uri)
                if (headers.isNotEmpty()) {
                    csvHeaders = headers
                    showMappingDialog = true
                }
            }
        }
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
                listOf("Dashboard", "Spese", "Analisi").forEachIndexed { index, label ->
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
        NavHost(navController = navController, startDestination = "dashboard", modifier = Modifier.padding(paddingValues)) {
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

        // Dialogs remain at the top level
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
                                parseExcelData(context, uri, dateCol, amountCol, descCol, csvHeaders)
                            } else {
                                parseCsvData(context, uri, dateCol, amountCol, descCol)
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

@Composable
fun DashboardScreen(
    viewModel: FinanceViewModel,
    cycle: FinanceCycle,
    periodOffset: Int,
    currentPeriodTransactions: List<Transaction>,
    categories: List<Pair<String, Double>>
) {
    val insights = listOf(
        "Budget residuo: € 820,00",
        "Spesa maggiore: Ristoranti 24%",
        "Suggerimento IA: riduci i piccoli pagamenti ricorrenti del 10%"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Periodo finanziario corrente", style = MaterialTheme.typography.labelMedium)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(onClick = { viewModel.changePeriod(-1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Precedente")
                        }
                        Text(
                            cycle.currentPeriodLabel(periodOffset),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        IconButton(onClick = { viewModel.changePeriod(1) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Successivo")
                        }
                    }

                    val expenses = currentPeriodTransactions.filter { it.amount < 0 }.sumOf { kotlin.math.abs(it.amount) }
                    val income = currentPeriodTransactions.filter { it.amount > 0 }.sumOf { it.amount }
                    val remaining = income - expenses
                    Text("Entrate totali: € ${String.format("%.2f", income)} | Residuo: € ${String.format("%.2f", remaining)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            val expenses = currentPeriodTransactions.filter { it.amount < 0 }.sumOf { kotlin.math.abs(it.amount) }
            val income = currentPeriodTransactions.filter { it.amount > 0 }.sumOf { it.amount }
            val remaining = income - expenses
            val percentage = if (income > 0) ((expenses / income) * 100).toInt() else 0

            DashboardCard(
                title = "Budget Residuo",
                value = "€ ${String.format("%.2f", remaining)}",
                subtitle = "Hai speso il $percentage% delle tue entrate"
            )
        }

        item {
            DashboardCard(title = "Info Ciclo", value = "${currentPeriodTransactions.size} Transazioni", subtitle = "Nel periodo selezionato")
        }

        item {
            Text("Insight IA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            insights.forEach { insight ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("  $insight", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        item {
            Text("Distribuzione categorie", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val expenseCategories = categories.filter { it.second < 0 }.map { it.first to kotlin.math.abs(it.second) }
            if (expenseCategories.isNotEmpty()) {
                PieChartCard(data = expenseCategories)
            } else {
                Card(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("Nessuna spesa registrata in questo periodo.", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        items(categories) { (label, amount) ->
            CategoryCard(label = label, amount = amount, transactions = currentPeriodTransactions.filter { it.category == label }, viewModel = viewModel)
        }
    }
}

@Composable
fun DashboardCard(title: String, value: String, subtitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PieChartCard(data: List<Pair<String, Double>>) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PieChart(
                data = data,
                modifier = Modifier.size(120.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Legend(data = data, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun AnalysisScreen(viewModel: FinanceViewModel) {
    val historicalExpenses by viewModel.historicalExpenses.collectAsState(initial = emptyMap())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Andamento Spese", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Spese totali negli ultimi 6 cicli finanziari.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            if (historicalExpenses.values.all { it == 0.0 }) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text("Dati non sufficienti per generare un'analisi. Importa più transazioni.", modifier = Modifier.padding(16.dp))
                }
            } else {
                BarChartCard(data = historicalExpenses)
            }
        }
    }
}

@Composable
fun BarChartCard(data: Map<String, Double>) {
    Card(
        modifier = Modifier.fillMaxWidth().height(300.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Spese Mensili", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(16.dp))
            BarChart(data = data.toList(), modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun BarChart(data: List<Pair<String, Double>>, modifier: Modifier = Modifier) {
    val maxAmount = data.maxOfOrNull { it.second } ?: 1.0
    val barColor = MaterialTheme.colorScheme.primary

    Row(modifier = modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        data.forEach { (label, amount) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.weight(1f)
            ) {
                val barHeight = (amount / maxAmount).toFloat()
                Text(
                    text = "€${amount.toInt()}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .fillMaxHeight(barHeight)
                        .background(barColor, shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun PieChart(
    data: List<Pair<String, Double>>,
    modifier: Modifier = Modifier
) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFFF48FB1), // rosa
        Color(0xFF81D4FA), // azzurro
        Color(0xFFA5D6A7), // verde chiaro
        Color(0xFFFFCC80)  // arancione
    )

    val total = data.sumOf { it.second }
    var startAngle = -90f

    Canvas(modifier = modifier) {
        data.forEachIndexed { index, item ->
            val sweepAngle = (item.second / total * 360).toFloat()
            drawArc(
                color = colors[index % colors.size],
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                style = Stroke(width = 35f)
            )
            startAngle += sweepAngle
        }
    }
}

@Composable
fun Legend(data: List<Pair<String, Double>>, modifier: Modifier = Modifier) {
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFFF48FB1),
        Color(0xFF81D4FA),
        Color(0xFFA5D6A7),
        Color(0xFFFFCC80)
    )
    val total = data.sumOf { it.second }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        data.forEachIndexed { index, item ->
            val percentage = (item.second / total * 100).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(10.dp).padding(end = 4.dp).height(10.dp).width(10.dp).align(Alignment.CenterVertically).offset(y = 2.dp),
                    ) { drawArc(color = colors[index % colors.size], startAngle = 0f, sweepAngle = 360f, useCenter = true) }
                Text(" ${item.first} ($percentage%)", style = MaterialTheme.typography.bodySmall, fontSize = 12.sp)
            }
        }
    }
}

fun getFileName(context: android.content.Context, uri: Uri): String {
    var result = ""
    if (uri.scheme == "content") {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index != -1) result = cursor.getString(index)
            }
        }
    }
    if (result.isEmpty()) result = uri.path ?: ""
    return result.lowercase()
}

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String, // Data originale dal file
    val amount: Double,
    val description: String,
    val category: String,
    val parsedDate: LocalDate?
)

fun parseDate(dateStr: String): LocalDate? {
    // Rimuove eventuali zeri e orari per normalizzare (es. "01/05/2026 12:00" -> "01/05/2026")
    val clean = dateStr.split(" ").firstOrNull()?.trim() ?: return null
    val formats = listOf("dd/MM/yyyy", "dd/MM/yy", "yyyy-MM-dd", "MM/dd/yyyy", "d/M/yyyy", "dd-MM-yyyy", "dd-MMM-yyyy", "M/d/yy")
    for (format in formats) {
        try {
            return LocalDate.parse(clean, DateTimeFormatter.ofPattern(format, Locale.US))
        } catch (e: DateTimeParseException) {
            try {
                return LocalDate.parse(clean, DateTimeFormatter.ofPattern(format, Locale.ITALY))
            } catch (e2: DateTimeParseException) {
                // prova il prossimo
            }
        }
    }
    return null
}

suspend fun parseCsvData(context: android.content.Context, uri: Uri, dateCol: String, amountCol: String, descCol: String): List<Transaction> {
    return withContext(Dispatchers.IO) {
        val list = mutableListOf<Transaction>()
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val rows = csvReader().readAll(stream)
                if (rows.isEmpty()) return@withContext emptyList()
                
                val headerIdx = findHeaderRowIndex(rows.take(50))
                val headers = rows[headerIdx].mapIndexed { index, name -> if (name.isNotBlank()) name else "Colonna $index" }
                
                val dateIdx = headers.indexOf(dateCol)
                val amountIdx = headers.indexOf(amountCol)
                val descIdx = headers.indexOf(descCol)
                
                if (dateIdx == -1 || amountIdx == -1 || descIdx == -1) return@withContext emptyList()
                
                for (i in (headerIdx + 1) until rows.size) {
                    val row = rows[i]
                    if (row.size <= maxOf(dateIdx, amountIdx, descIdx)) continue
                    
                    val date = row[dateIdx]
                    val amountStr = row[amountIdx]
                    
                    if (date.isBlank() && amountStr.isBlank()) continue
                    
                    val amount = parseAmount(amountStr)
                    val desc = row[descIdx]
                    
                    val cat = categorize(desc, amount) // La categoria viene assegnata qui
                    list.add(Transaction(date = date, amount = amount, description = desc, category = cat, parsedDate = parseDate(date)))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list
    }
}

@Composable
fun SettingsDialog(
    currentCycle: FinanceCycle,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSaveCycle: (FinanceCycle) -> Unit,
    onDeleteAll: () -> Unit,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit
) {
    var salaryDay by remember { mutableStateOf(currentCycle.salaryDay.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impostazioni Finanziarie") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Giorno accredito stipendio (1-31):", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = salaryDay,
                            onValueChange = { salaryDay = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Il Budget viene calcolato in automatico in base alle Entrate caricate nel periodo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Button(
                            onClick = onDeleteAll,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Elimina tutte le transazioni")
                        }
                    }
                }

                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    CategoryManager(
                        categories = categories,
                        onAddCategory = onAddCategory,
                        onDeleteCategory = onDeleteCategory,
                        onUpdateCategoryBudget = onUpdateCategoryBudget
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val day = salaryDay.toIntOrNull()?.coerceIn(1, 31) ?: currentCycle.salaryDay
                onSaveCycle(currentCycle.copy(salaryDay = day))
            }) {
                Text("Salva")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun CategoryManager(
    categories: List<Category>,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit
) {
    var newCategoryName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Gestione Categorie", style = MaterialTheme.typography.titleMedium)

        // Input per nuova categoria
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                label = { Text("Nuova categoria") },
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                onAddCategory(newCategoryName)
                newCategoryName = ""
            }) {
                Icon(Icons.Default.AddCircle, contentDescription = "Aggiungi Categoria")
            }
        }

        // Lista categorie esistenti
        Text("Categorie esistenti:", style = MaterialTheme.typography.labelMedium)
        Box(modifier = Modifier.heightIn(max = 200.dp)) {
            LazyColumn {
                items(categories) { category ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(category.name, modifier = Modifier.weight(1f))
                        if (category.name != "Entrate") {
                            var budget by remember { mutableStateOf(if (category.budget > 0) category.budget.toString() else "") }
                            OutlinedTextField(
                                value = budget,
                                onValueChange = {
                                    budget = it
                                    onUpdateCategoryBudget(category, it.toDoubleOrNull() ?: 0.0)
                                },
                                label = { Text("Budget €") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(100.dp).padding(horizontal = 8.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteCategory(category) }) { Icon(Icons.Default.Delete, contentDescription = "Elimina ${category.name}", tint = MaterialTheme.colorScheme.error) }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

fun parseAmount(amountStr: String): Double {
    var clean = amountStr.replace("€", "").replace(" ", "").trim()
    if (clean.contains(",") && clean.indexOf(",") > clean.lastIndexOf(".")) {
        clean = clean.replace(".", "").replace(",", ".")
    } else if (clean.contains(",") && clean.indexOf(".") > clean.lastIndexOf(",")) {
        clean = clean.replace(",", "")
    } else if (clean.contains(",")) {
        clean = clean.replace(",", ".")
    }
    return clean.toDoubleOrNull() ?: 0.0
}

fun findHeaderRowIndex(rows: List<List<String>>): Int {
    val keywords = listOf("data", "date", "importo", "amount", "descrizione", "description", "causale", "operazione", "dettagli", "valuta", "movimento")
    for ((index, row) in rows.withIndex()) {
        val matchCount = row.count { cell ->
            val lower = cell.lowercase()
            keywords.any { lower.contains(it) }
        }
        if (matchCount >= 2) return index
    }
    for ((index, row) in rows.withIndex()) {
        if (row.count { it.isNotBlank() } >= 3) return index
    }
    return 0
}

suspend fun parseExcelData(context: android.content.Context, uri: Uri, dateCol: String, amountCol: String, descCol: String, headers: List<String>): List<Transaction> {
    return withContext(Dispatchers.IO) {
        val list = mutableListOf<Transaction>()
        try {
            val dateIdx = headers.indexOf(dateCol)
            val amountIdx = headers.indexOf(amountCol)
            val descIdx = headers.indexOf(descCol)
            
            if (dateIdx == -1 || amountIdx == -1 || descIdx == -1) return@withContext emptyList()

            context.contentResolver.openInputStream(uri)?.use { stream ->
                val workbook = WorkbookFactory.create(stream)
                val sheet = workbook.getSheetAt(0)
                val formatter = DataFormatter()
                
                // Ricrea le preview per ritrovare l'indice dell'header
                val previewRows = mutableListOf<List<String>>()
                for (i in 0..Math.min(50, sheet.lastRowNum)) {
                    val row = sheet.getRow(i)
                    if (row == null) { previewRows.add(emptyList()); continue }
                    val rowData = mutableListOf<String>()
                    val lastCell = row.lastCellNum.toInt()
                    if (lastCell > 0) {
                        for (j in 0 until lastCell) {
                            rowData.add(row.getCell(j)?.let { formatter.formatCellValue(it) }?.trim() ?: "")
                        }
                    }
                    previewRows.add(rowData)
                }
                val headerIdx = findHeaderRowIndex(previewRows)
                
                // Inizia a leggere i dati DALLA RIGA DOPO l'header
                for (i in (headerIdx + 1)..sheet.lastRowNum) {
                    val row = sheet.getRow(i) ?: continue
                    
                    val dateCell = row.getCell(dateIdx)
                    val date = if (dateCell != null && DateUtil.isCellDateFormatted(dateCell)) {
                        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(dateCell.dateCellValue)
                    } else {
                        dateCell?.let { formatter.formatCellValue(it) } ?: ""
                    }
                    
                    val amountCell = row.getCell(amountIdx)
                    val amountStr = amountCell?.let { formatter.formatCellValue(it) } ?: "0"
                    
                    if (date.isBlank() && amountStr.isBlank()) continue
                    
                    val amount = parseAmount(amountStr)
                    val desc = row.getCell(descIdx)?.let { formatter.formatCellValue(it) } ?: ""
                    
                    val parsedD = parseDate(date)
                    Log.d("CSV_MAP", "Importato: data_str='$date' -> parsed=$parsedD, amount=$amount, desc='$desc'")
                    
                    val cat = categorize(desc, amount)
                    list.add(Transaction(date = date, amount = amount, description = desc, category = cat, parsedDate = parsedD))
                }
                workbook.close()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        list
    }
}

fun categorize(desc: String, amount: Double): String {
    if (amount > 0) return "Entrate"
    
    return desc.lowercase().let {
        when {
            it.contains("ristorant") || it.contains("pizza") || it.contains("bar") || it.contains("caff") -> "Ristoranti"
            it.contains("spesa") || it.contains("supermercat") || it.contains("affitto") || it.contains("bollett") || it.contains("luce") -> "Casa"
            it.contains("tren") || it.contains("benzina") || it.contains("taxi") || it.contains("carburant") -> "Trasporti"
            it.contains("farmacia") || it.contains("medico") || it.contains("palestra") -> "Benessere"
            else -> "Altre Uscite"
        }
    }
}

suspend fun extractCsvHeaders(context: android.content.Context, uri: Uri): List<String> {
    return withContext(Dispatchers.IO) {
        try {
            val fileName = getFileName(context, uri)
            val isExcel = fileName.endsWith(".xls") || fileName.endsWith(".xlsx")
            
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (isExcel) {
                    val workbook = WorkbookFactory.create(stream)
                    val sheet = workbook.getSheetAt(0)
                    val formatter = DataFormatter()
                    
                    val previewRows = mutableListOf<List<String>>()
                    for (i in 0..Math.min(50, sheet.lastRowNum)) {
                        val row = sheet.getRow(i)
                        if (row == null) { previewRows.add(emptyList()); continue }
                        val rowData = mutableListOf<String>()
                        val lastCell = row.lastCellNum.toInt()
                        if (lastCell > 0) {
                            for (j in 0 until lastCell) {
                                rowData.add(row.getCell(j)?.let { formatter.formatCellValue(it) }?.trim() ?: "")
                            }
                        }
                        previewRows.add(rowData)
                    }
                    
                    val headerIdx = findHeaderRowIndex(previewRows)
                    val headers = previewRows[headerIdx].mapIndexed { index, name -> 
                        if (name.isNotBlank()) name else "Colonna $index"
                    }
                    workbook.close()
                    headers
                } else {
                    val rows = csvReader().readAll(stream)
                    if (rows.isNotEmpty()) {
                        val headerIdx = findHeaderRowIndex(rows.take(50))
                        rows[headerIdx].mapIndexed { index, name -> 
                            if (name.isNotBlank()) name else "Colonna $index"
                        }
                    } else emptyList()
                }
            } ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}

@Composable
fun CsvMappingDialog(
    headers: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var dateSelection by remember { mutableStateOf(headers.firstOrNull() ?: "") }
    var amountSelection by remember { mutableStateOf(headers.getOrNull(1) ?: "") }
    var descSelection by remember { mutableStateOf(headers.getOrNull(2) ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mappatura Colonne Banca") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Associa i campi della tua banca ai nostri:")
                Spacer(modifier = Modifier.padding(4.dp))
                MappingDropdown(label = "Colonna Data", options = headers, selected = dateSelection) { dateSelection = it }
                MappingDropdown(label = "Colonna Importo", options = headers, selected = amountSelection) { amountSelection = it }
                MappingDropdown(label = "Colonna Descrizione", options = headers, selected = descSelection) { descSelection = it }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(dateSelection, amountSelection, descSelection) }) {
                Text("Importa Dati")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun MappingDropdown(label: String, options: List<String>, selected: String, onSelectionChanged: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(selected.ifEmpty { "Seleziona..." })
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onSelectionChanged(option)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryCard(label: String, amount: Double, transactions: List<Transaction>, viewModel: FinanceViewModel) {
    var expanded by remember { mutableStateOf(false) }
    var showTransactions by remember { mutableStateOf(false) }

    val icon = when (label) {
        "Casa", "Affitto" -> Icons.Default.Home
        "Ristoranti" -> Icons.Default.Restaurant
        "Trasporti" -> Icons.Default.DirectionsCar
        "Benessere" -> Icons.Default.Favorite
        "Entrate" -> Icons.Default.Add
        else -> Icons.Default.Category
    }

    val isPositive = amount > 0
    val amountColor = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val amountText = if (isPositive) "+ € ${String.format("%.2f", amount)}" else "- € ${String.format("%.2f", kotlin.math.abs(amount))}"

    val allCategories by viewModel.allCategories.collectAsState(initial = emptyList())
    val categoryInfo = allCategories.find { it.name == label }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .animateContentSize(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = label,
                    modifier = Modifier
                        .padding(start = 16.dp)
                        .weight(1f),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = amountColor
                )
            }
            if (categoryInfo?.budget != null && categoryInfo.budget > 0 && !isPositive) {
                val spent = kotlin.math.abs(amount)
                val progress = (spent / categoryInfo.budget).toFloat().coerceIn(0f, 1f)
                val progressColor = when {
                    progress > 0.9 -> MaterialTheme.colorScheme.error
                    progress > 0.7 -> Color(0xFFFFA726) // Amber
                    else -> MaterialTheme.colorScheme.primary
                }

                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = progressColor
                )
                Text("Speso ${String.format("%.2f", spent)} di ${String.format("%.2f", categoryInfo.budget)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (expanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text(
                    text = "Dettagli spesa per $label.\nQui potrai visualizzare le transazioni recenti o impostare un budget.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.padding(4.dp))
                Button(
                    onClick = { showTransactions = true },
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text("Vedi transazioni")
                }
            }
        }
    }

    if (showTransactions) {
        ModalBottomSheet(
            onDismissRequest = { showTransactions = false }
        ) {
            TransactionList(category = label, transactions = transactions, viewModel = viewModel, allCategories = allCategories)
        }
    }
}

@Composable
fun TransactionList(category: String, transactions: List<Transaction>, viewModel: FinanceViewModel, allCategories: List<Category>) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text( // Titolo
            text = "Ultime Transazioni: $category",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        if (transactions.isEmpty()) {
            Text("Nessuna transazione in questo periodo.", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn {
                items(transactions) { t ->
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded = true }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.description, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                Text(t.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val isPositive = t.amount > 0
                            val amountColor = if (isPositive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            val amountText = if (isPositive) "+ € ${String.format("%.2f", t.amount)}" else "- € ${String.format("%.2f", kotlin.math.abs(t.amount))}"

                            Text(amountText, style = MaterialTheme.typography.bodyLarge, color = amountColor, modifier = Modifier.padding(start = 8.dp))
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            allCategories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.name) },
                                    onClick = {
                                        viewModel.updateTransactionCategory(t, cat.name)
                                        expanded = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Elimina", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    viewModel.deleteTransaction(t)
                                    expanded = false
                                },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = "Elimina", tint = MaterialTheme.colorScheme.error) }
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
                item { Spacer(modifier = Modifier.height(40.dp)) }
            }
        }
    }
}
