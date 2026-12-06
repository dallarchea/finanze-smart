package com.appgestionesoldi.data

import android.content.Context
import android.net.Uri
import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.data.database.CategoryRule
import com.appgestionesoldi.data.database.SavingsGoal
import com.appgestionesoldi.ui.theme.ThemeMode
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class BackupSummary(val transactions: Int, val categories: Int, val goals: Int, val createdAt: String)

/** Conversione JSON <-> modello di conti e movimenti, senza Android: si prova sulla JVM. */
object BackupJson {
    private fun JSONObject.optDate(key: String) = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }?.let(LocalDate::parse)

    fun accountToJson(a: Account): JSONObject = JSONObject()
        .put("id", a.id).put("number", a.number).put("alias", a.alias).put("type", a.type).put("cards", a.cards)
        .put("annualRatePercent", a.annualRatePercent).put("startBalance", a.startBalance)
        .put("startBalanceDate", a.startBalanceDate?.toString() ?: JSONObject.NULL)

    /** Il conto con id 1 è sempre il principale, qualunque cosa dica il file; senza tipo, un altro conto è di risparmio. */
    fun accountFromJson(o: JSONObject): Account = Account(
        id = o.getInt("id"), number = o.optString("number", ""), alias = o.optString("alias", ""),
        type = if (o.getInt("id") == Account.MAIN_ID) Account.TYPE_MAIN else o.optString("type", Account.TYPE_SAVINGS),
        cards = o.optString("cards", ""),
        annualRatePercent = o.optDouble("annualRatePercent", 0.0), startBalance = o.optDouble("startBalance", 0.0),
        startBalanceDate = o.optDate("startBalanceDate"),
    )

    /** Conti del backup; un backup vecchio, senza "accounts", non ne ha. */
    fun accountsFromRoot(root: JSONObject): List<Account> {
        val arr = root.optJSONArray("accounts") ?: return emptyList()
        return (0 until arr.length()).map { accountFromJson(arr.getJSONObject(it)) }
    }

    /** Conto di un movimento: un backup vecchio, senza "accountId", lo mette sul principale. */
    fun transactionAccountId(o: JSONObject): Int = o.optInt("accountId", Account.MAIN_ID)

    /** I movimenti di un conto che non c'è fra quelli ripristinati ([accountIds]) passano al principale. */
    fun remapOrphanAccounts(transactions: List<Transaction>, accountIds: Set<Int>): List<Transaction> {
        val known = accountIds + Account.MAIN_ID
        return transactions.map { if (it.accountId in known) it else it.copy(accountId = Account.MAIN_ID) }
    }

    fun transactionToJson(it: Transaction): JSONObject =
        JSONObject().put("date", it.date).put("amount", it.amount).put("description", it.description)
            .put("category", it.category).put("parsedDate", it.parsedDate?.toString() ?: JSONObject.NULL).put("source", it.source)
            .put("sharedAmount", it.sharedAmount).put("sharedWith", it.sharedWith ?: JSONObject.NULL).put("sharedSettled", it.sharedSettled)
            .put("accountId", it.accountId).put("isCardPayment", it.isCardPayment)

    fun transactionFromJson(it: JSONObject): Transaction = Transaction(
        date = it.getString("date"), amount = it.getDouble("amount"), description = it.getString("description"),
        category = it.getString("category"), parsedDate = it.optDate("parsedDate"),
        source = it.optString("source", Transaction.SOURCE_IMPORT),
        sharedAmount = it.optDouble("sharedAmount", 0.0),
        sharedWith = if (it.isNull("sharedWith")) null else it.optString("sharedWith").takeIf { s -> s.isNotBlank() },
        sharedSettled = it.optBoolean("sharedSettled", false),
        accountId = transactionAccountId(it),
        isCardPayment = it.optBoolean("isCardPayment", false),
    )
}

/**
 * Backup completo in un file JSON scelto dall'utente: movimenti, categorie e budget, regole apprese,
 * obiettivi e impostazioni. Il ripristino sostituisce tutti i dati attuali.
 */
object Backup {
    private const val FORMAT = "finanze-smart-backup"
    private const val VERSION = 2

    fun suggestedFileName(today: LocalDate = LocalDate.now()) = "finanze-smart-backup-$today.json"

    suspend fun export(context: Context, uri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        val settings = SettingsRepository(context).settings.first()
        val transactions = db.transactionDao().getAll()
        val categories = db.categoryDao().getAllOnce()
        val goals = db.savingsGoalDao().getAll()
        val accounts = db.accountDao().getAll()
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("createdAt", LocalDate.now().toString())
            .put("settings", JSONObject().put("salaryDay", settings.salaryDay).put("themeMode", settings.themeMode.name))
            .put("accounts", JSONArray(accounts.map(BackupJson::accountToJson)))
            .put("transactions", JSONArray(transactions.map(BackupJson::transactionToJson)))
            .put("categories", JSONArray(categories.map { JSONObject().put("name", it.name).put("budget", it.budget) }))
            .put("rules", JSONArray(db.categoryRuleDao().getAll().map { JSONObject().put("merchantKey", it.merchantKey).put("category", it.category) }))
            .put("aliases", JSONArray(db.merchantAliasDao().getAll().map { JSONObject().put("rawName", it.rawName).put("name", it.name) }))
            .put("goals", JSONArray(goals.map {
                JSONObject().put("name", it.name).put("type", it.type).put("target", it.target).put("saved", it.saved)
                    .put("dueDate", it.dueDate?.toString() ?: JSONObject.NULL).put("repeatsYearly", it.repeatsYearly)
                    .put("createdAt", it.createdAt.toString())
            }))
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(root.toString().toByteArray()) }
            ?: error("Impossibile scrivere il file")
        BackupSummary(transactions.size, categories.size, goals.size, LocalDate.now().toString())
    }

    /** Legge e controlla il file senza toccare i dati, per mostrare cosa contiene prima di ripristinare. */
    suspend fun read(context: Context, uri: Uri): Pair<JSONObject, BackupSummary> = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: error("Impossibile leggere il file")
        val root = runCatching { JSONObject(text) }.getOrNull()
        require(root != null && root.optString("format") == FORMAT) { "Il file non è un backup di Finanze Smart" }
        require(root.optInt("version") <= VERSION) { "Backup creato con una versione più recente dell'app" }
        root to BackupSummary(
            root.optJSONArray("transactions")?.length() ?: 0,
            root.optJSONArray("categories")?.length() ?: 0,
            root.optJSONArray("goals")?.length() ?: 0,
            root.optString("createdAt"),
        )
    }

    /** Sostituisce tutti i dati con quelli del backup. */
    suspend fun restore(context: Context, root: JSONObject) = withContext(Dispatchers.IO + NonCancellable) {
        fun JSONObject.optDate(key: String) = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }?.let(LocalDate::parse)
        fun JSONArray?.objects() = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

        // Prima si legge tutto: se il file è rovinato i dati attuali restano intatti
        val accounts = BackupJson.accountsFromRoot(root)
        val transactions = BackupJson.remapOrphanAccounts(
            root.optJSONArray("transactions").objects().map(BackupJson::transactionFromJson),
            accounts.map { it.id }.toSet()
        )
        val categories = root.optJSONArray("categories").objects().map { Category(name = it.getString("name"), budget = it.optDouble("budget", 0.0)) }
        val rules = root.optJSONArray("rules").objects().map { CategoryRule(it.getString("merchantKey"), it.getString("category")) }
        val aliases = root.optJSONArray("aliases").objects().map { com.appgestionesoldi.data.database.MerchantAlias(it.getString("rawName"), it.getString("name")) }
        val goals = root.optJSONArray("goals").objects().map {
            SavingsGoal(
                name = it.getString("name"), type = it.getString("type"), target = it.getDouble("target"),
                saved = it.optDouble("saved", 0.0), dueDate = it.optDate("dueDate"),
                repeatsYearly = it.optBoolean("repeatsYearly"), createdAt = it.optDate("createdAt") ?: LocalDate.now()
            )
        }

        // Tutto in una transazione: o il backup entra per intero, o i dati restano com'erano
        val db = AppDatabase.getDatabase(context)
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            listOf("transactions", "categories", "category_rules", "savings_goals", "pending_payments", "merchant_aliases").forEach { sql.execSQL("DELETE FROM $it") }
            // Conti: il principale resta con id 1 (aggiornato se nel backup), gli altri tornano con il loro id
            val accountDao = db.accountDao()
            accountDao.getAll().filter { it.id != Account.MAIN_ID }.forEach { accountDao.delete(it) }
            accounts.firstOrNull { it.id == Account.MAIN_ID }?.let { accountDao.update(it) }
            accounts.filter { it.id != Account.MAIN_ID }.forEach { accountDao.insert(it) }
            aliases.forEach { db.merchantAliasDao().upsert(it) }
            db.transactionDao().insertAll(transactions)
            categories.forEach { db.categoryDao().insert(it) }
            rules.forEach { db.categoryRuleDao().upsert(it) }
            goals.forEach { db.savingsGoalDao().insert(it) }
        }

        root.optJSONObject("settings")?.let { s ->
            val repo = SettingsRepository(context)
            if (s.has("salaryDay")) repo.setSalaryDay(s.getInt("salaryDay"))
            runCatching { ThemeMode.valueOf(s.getString("themeMode")) }.getOrNull()?.let { repo.setThemeMode(it) }
        }
    }
}
