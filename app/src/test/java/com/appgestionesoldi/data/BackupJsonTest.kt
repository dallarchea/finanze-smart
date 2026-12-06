package com.appgestionesoldi.data

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupJsonTest {
    private val main = Account(
        id = Account.MAIN_ID, number = "", alias = "Conto principale", type = Account.TYPE_MAIN,
        cards = "1234,5678", annualRatePercent = 0.0, startBalance = 120.5, startBalanceDate = null,
    )
    private val savings = Account(
        id = 3, number = "IT60X0542811101000000123456", alias = "Vacanze", type = Account.TYPE_SAVINGS,
        cards = "", annualRatePercent = 3.5, startBalance = 1000.0, startBalanceDate = LocalDate.of(2026, 1, 31),
    )

    private fun tx(account: Int, amount: Double) = Transaction(
        date = "01/02/2026", amount = amount, description = "Prova", category = "Altro",
        parsedDate = LocalDate.of(2026, 2, 1), accountId = account,
    )

    @Test
    fun roundTripConContiEMovimenti() {
        val root = JSONObject()
            .put("accounts", JSONArray(listOf(main, savings).map(BackupJson::accountToJson)))
            .put("transactions", JSONArray(listOf(tx(1, -10.0), tx(3, 50.0)).map(BackupJson::transactionToJson)))
        // passa dal testo, come nel file
        val parsed = JSONObject(root.toString())

        assertEquals(listOf(main, savings), BackupJson.accountsFromRoot(parsed))
        val txs = (0 until 2).map { BackupJson.transactionFromJson(parsed.getJSONArray("transactions").getJSONObject(it)) }
        assertEquals(listOf(1, 3), txs.map { it.accountId })
        assertEquals(listOf(-10.0, 50.0), txs.map { it.amount })
    }

    @Test
    fun backupVecchioMetteTuttoSulPrincipale() {
        val old = JSONObject().put("transactions", JSONArray().put(
            JSONObject().put("date", "01/02/2026").put("amount", -5.0).put("description", "x").put("category", "Altro")
        ))
        assertTrue(BackupJson.accountsFromRoot(old).isEmpty())
        val t = BackupJson.transactionFromJson(old.getJSONArray("transactions").getJSONObject(0))
        assertEquals(Account.MAIN_ID, t.accountId)
    }

    @Test
    fun gliIdSiConservano() {
        val parsed = JSONObject(JSONObject().put("accounts", JSONArray(listOf(main, savings).map(BackupJson::accountToJson))).toString())
        val accounts = BackupJson.accountsFromRoot(parsed)
        assertEquals(Account.MAIN_ID, accounts.first { it.type == Account.TYPE_MAIN }.id)
        assertEquals(3, accounts.first { it.isSavings }.id)
    }
}
