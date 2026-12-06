package com.appgestionesoldi.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appgestionesoldi.Account
import com.appgestionesoldi.FinanceViewModel
import com.appgestionesoldi.utils.parseAmountOrNull
import com.appgestionesoldi.ui.components.FlatCard
import com.appgestionesoldi.ui.formatEuro
import com.appgestionesoldi.utils.OpenAccount
import java.time.LocalDate

/**
 * Scelta del conto: una scheda per conto ("Fino allo stipendio" per il principale, "Saldo" per gli altri)
 * e "Aggiungi un conto". [onBack] non null quando si arriva da dentro un conto.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerScreen(
    viewModel: FinanceViewModel,
    onOpen: (Account) -> Unit,
    onBack: (() -> Unit)?,
) {
    val accounts by viewModel.accounts.collectAsState()
    val upcoming by viewModel.upcoming.collectAsState(initial = null)
    val balances by viewModel.savingsBalances.collectAsState(initial = emptyMap())
    val deletable by viewModel.deletableAccountIds.collectAsState(initial = emptySet())
    val snackbar = remember { SnackbarHostState() }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Account?>(null) }

    LaunchedEffect(Unit) { viewModel.messages.collect { snackbar.showSnackbar(it) } }
    if (onBack != null) BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Finanze Smart", style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp)
        ) {
            items(accounts, key = { it.id }) { account ->
                val status = if (account.isSavings) {
                    balances[account.id]?.let { "Saldo ${signedEuro(it)}" }
                } else {
                    upcoming?.let { "Fino allo stipendio: ${signedEuro(it.freeToSpend)}" }
                }
                AccountCard(
                    account = account,
                    status = status,
                    onClick = { onOpen(account) },
                    onSettings = { editing = account },
                    modifier = Modifier.widthIn(max = 600.dp)
                )
            }
            item {
                TextButton(onClick = { adding = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Aggiungi un conto")
                }
            }
        }
    }

    if (adding) {
        ModalBottomSheet(
            onDismissRequest = { adding = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            AccountForm(
                initial = null,
                onSave = { viewModel.addAccount(it); adding = false },
                onCancel = { adding = false },
            )
        }
    }

    editing?.let { account ->
        ModalBottomSheet(
            onDismissRequest = { editing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            AccountForm(
                initial = account,
                onSave = { viewModel.updateAccount(it); editing = null },
                onCancel = { editing = null },
                onCorrectBalance = if (account.isSavings) ({ balance -> viewModel.correctBalance(account, balance); editing = null }) else null,
                // solo conti senza movimenti né pagamenti da confermare (il ViewModel ricontrolla)
                onDelete = if (account.id in deletable) ({ viewModel.deleteAccount(account); editing = null }) else null,
            )
        }
    }
}

@Composable
private fun AccountCard(account: Account, status: String?, onClick: () -> Unit, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val details = listOfNotNull(
        OpenAccount.shortNumber(account.number),
        account.cardList.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "carta ") { "•$it" },
    ).joinToString(" · ")
    FlatCard(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(start = 20.dp, top = 16.dp, bottom = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(account.displayName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (status != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(status, style = MaterialTheme.typography.bodyLarge)
                }
            }
            IconButton(onClick = onSettings) { Icon(Icons.Default.Tune, contentDescription = "Impostazioni del conto") }
        }
    }
}

private fun signedEuro(amount: Double) = (if (amount < -0.005) "−" else "") + formatEuro(amount)

/**
 * Modulo di un conto. Senza [initial] aggiunge un conto (con saldo di oggi); con [initial] lo modifica:
 * per i conti di risparmio anche "Correggi saldo" ed "Elimina conto".
 */
@Composable
private fun AccountForm(
    initial: Account?,
    onSave: (Account) -> Unit,
    onCancel: () -> Unit,
    onCorrectBalance: ((Double) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val isMain = initial != null && !initial.isSavings
    var number by remember { mutableStateOf(initial?.number ?: "") }
    var alias by remember { mutableStateOf(initial?.alias ?: "") }
    var cards by remember { mutableStateOf(initial?.cardList?.joinToString(", ") ?: "") }
    var balanceText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf(initial?.annualRatePercent?.takeIf { it > 0 }?.let { formatRate(it) } ?: "") }
    var correcting by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val normalizedCards = OpenAccount.normalizeCards(cards)
    val rate = if (rateText.isBlank()) 0.0 else rateText.replace(',', '.').toDoubleOrNull()
    val balance = if (balanceText.isBlank()) 0.0 else parseAmountOrNull(balanceText)
    val valid = normalizedCards != null && rate != null && rate >= 0 && (initial != null || balance != null)

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(if (initial == null) "Aggiungi un conto" else initial.displayName, style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = number,
            onValueChange = { number = it },
            label = { Text("Numero del conto") },
            supportingText = { Text("IBAN o numero: serve a riconoscere i giroconti fra i tuoi conti") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = alias,
            onValueChange = { alias = it },
            label = { Text("Nome (facoltativo)") },
            supportingText = {
                val digits = number.filter { it.isDigit() }
                Text(
                    when {
                        isMain -> "Senza nome: Conto principale"
                        digits.length >= 4 -> "Senza nome: Conto ••${digits.takeLast(4)}"
                        else -> "Senza nome si usano le ultime 4 cifre del numero"
                    }
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = cards,
            onValueChange = { v -> cards = v.filter { it.isDigit() || it == ',' || it == ' ' } },
            label = { Text("Cifre delle carte") },
            supportingText = {
                Text(
                    if (normalizedCards == null) "Scrivi 4 cifre per ogni carta, separate da una virgola"
                    else "Le ultime 4 cifre che compaiono nella notifica di Google Wallet (possono essere diverse da quelle stampate sulla carta). Più carte: separale con una virgola."
                )
            },
            isError = normalizedCards == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (initial == null) {
            OutlinedTextField(
                value = balanceText,
                onValueChange = { v -> balanceText = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' } },
                label = { Text("Saldo attuale") },
                suffix = { Text("€") },
                supportingText = { Text("Il saldo di oggi: contano i movimenti da domani") },
                isError = balance == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (!isMain) {
            OutlinedTextField(
                value = rateText,
                onValueChange = { v -> rateText = v.filter { it.isDigit() || it == ',' || it == '.' } },
                label = { Text("Tasso di interesse annuo (facoltativo)") },
                suffix = { Text("%") },
                supportingText = { Text("Lordo. Lascia vuoto se il conto non rende: niente previsione.") },
                isError = rate == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(52.dp)) { Text("Annulla") }
            Button(
                onClick = {
                    val base = initial ?: Account(
                        number = "", alias = "", type = Account.TYPE_SAVINGS,
                        startBalance = balance ?: 0.0, startBalanceDate = LocalDate.now(),
                    )
                    onSave(
                        base.copy(
                            number = number.trim(),
                            alias = alias.trim(),
                            cards = normalizedCards ?: "",
                            annualRatePercent = if (isMain) base.annualRatePercent else rate ?: 0.0,
                        )
                    )
                },
                enabled = valid,
                modifier = Modifier.weight(1f).height(52.dp)
            ) { Text(if (initial == null) "Aggiungi" else "Salva") }
        }

        if (onCorrectBalance != null) {
            TextButton(onClick = { correcting = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Correggi saldo")
            }
        }
        if (onDelete != null) {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text("Elimina conto", color = MaterialTheme.colorScheme.error)
            }
        } else if (initial != null && initial.isSavings) {
            Text(
                "Si può eliminare solo un conto senza movimenti né pagamenti da confermare.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (correcting && onCorrectBalance != null) {
        var text by remember { mutableStateOf("") }
        val value = parseAmountOrNull(text)
        AlertDialog(
            onDismissRequest = { correcting = false },
            title = { Text("Correggi saldo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Scrivi il saldo di oggi: diventa il nuovo punto di partenza. I movimenti già registrati restano.")
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' } },
                        label = { Text("Saldo di oggi") },
                        suffix = { Text("€") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { correcting = false; onCorrectBalance(value!!) }, enabled = value != null) { Text("Salva") }
            },
            dismissButton = { TextButton(onClick = { correcting = false }) { Text("Annulla") } }
        )
    }

    if (confirmDelete && onDelete != null && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminare ${initial.displayName}?") },
            text = { Text("Il conto non ha movimenti. Non si può annullare.") },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } }
        )
    }
}
