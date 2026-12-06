package com.appgestionesoldi.debug

import android.content.Context
import androidx.room.withTransaction
import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import com.appgestionesoldi.data.SettingsRepository
import com.appgestionesoldi.data.database.AppDatabase
import com.appgestionesoldi.data.database.Category
import com.appgestionesoldi.data.database.SavingsGoal
import com.appgestionesoldi.utils.Categories
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.round
import kotlin.random.Random

/**
 * Solo debug: un anno di movimenti inventati, per screenshot e demo senza mostrare dati veri.
 * Sostituisce tutti i dati dell'app.
 */
object DemoData {
    private const val SALARY_DAY = 27

    suspend fun load(context: Context, today: LocalDate = LocalDate.now()) {
        val rnd = Random(42)
        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val tx = mutableListOf<Transaction>()
        fun add(date: LocalDate, amount: Double, desc: String, cat: String) {
            if (date.isAfter(today)) return
            tx += Transaction(date = date.format(fmt), amount = round(amount * 100) / 100, description = desc, category = cat, parsedDate = date)
        }
        fun r(from: Double, to: Double) = from + rnd.nextDouble() * (to - from)

        val cycle = FinanceCycle(SALARY_DAY)
        for (back in 12 downTo 0) {
            val start = cycle.getPeriodStart(-back, today)
            fun day(n: Long) = start.plusDays(n)
            add(start, 2150.0, "Stipendio ACME Srl", Categories.INCOME)
            add(day(3), -780.0, "Affitto appartamento", "Affitto")
            add(day(5), -r(55.0, 95.0), "Enel Energia", "Bollette")
            add(day(6), -9.99, "Iliad", "Abbonamenti")
            add(day(8), if (back <= 1) -13.99 else -12.99, "Netflix", "Abbonamenti")
            add(day(9), -10.99, "Spotify", "Abbonamenti")
            add(day(4), -39.0, "Palestra FitLab", "Benessere")
            add(day(2), -200.0, "Giroconto conto risparmio", Categories.SAVINGS)
            // spesa ogni settimana, qualche cena, carburante, un po' di shopping
            for (w in 0 until 4) {
                add(day(1L + w * 7), -r(45.0, 95.0), "Esselunga", "Spesa")
                if (rnd.nextDouble() < 0.6) add(day(4L + w * 7), -r(18.0, 32.0), "Lidl", "Spesa")
                if (rnd.nextDouble() < 0.7) add(day(5L + w * 7), -r(22.0, 58.0), listOf("Trattoria da Gino", "Sushi Zen", "Pizzeria Bella Napoli").random(rnd), "Ristoranti")
                if (rnd.nextDouble() < 0.5) add(day(2L + w * 7), -r(2.5, 9.0), "Bar Centrale", "Ristoranti")
            }
            add(day(11), -r(45.0, 65.0), "Q8 carburanti", "Trasporti")
            add(day(24), -r(40.0, 60.0), "Eni Station", "Trasporti")
            if (rnd.nextDouble() < 0.7) add(day(15), -r(20.0, 120.0), "Amazon", "Shopping")
            if (rnd.nextDouble() < 0.5) add(day(19), -r(15.0, 60.0), listOf("Cinema Odeon", "Libreria Feltrinelli", "Decathlon").random(rnd), "Tempo libero")
            if (rnd.nextDouble() < 0.4) add(day(13), -r(12.0, 40.0), "Farmacia Comunale", "Benessere")
        }
        add(today.minusMonths(7).withDayOfMonth(15), -540.0, "Assicurazione auto", "Trasporti")
        add(today.minusMonths(3).withDayOfMonth(2), 85.0, "Rimborso Amazon", "Shopping")
        // una cena divisa con un amico, non ancora saldata
        today.minusDays(2).let { d ->
            tx += Transaction(date = d.format(fmt), amount = -32.0, description = "Pizzeria Bella Napoli", category = "Ristoranti", parsedDate = d, sharedAmount = 32.0, sharedWith = "Marco")
        }

        val categories = listOf(
            "Entrate" to 0.0, "Spesa" to 380.0, "Ristoranti" to 150.0, "Affitto" to 0.0, "Bollette" to 0.0,
            "Trasporti" to 120.0, "Abbonamenti" to 0.0, "Benessere" to 0.0, "Shopping" to 80.0, "Tempo libero" to 60.0,
            Categories.SAVINGS to 0.0, Categories.TRANSFERS to 0.0, Categories.INTEREST to 0.0, "Altre Uscite" to 0.0,
        ).map { (n, b) -> Category(name = n, budget = b) }

        // Un secondo conto che rende il 3%: saldo di partenza 4 mesi fa, i versamenti dal principale
        // (le uscite "Risparmi" qui sopra), gli interessi di fine mese e qualche pagamento con la sua carta.
        val savingsStart = today.minusMonths(4)
        val savingsAccount = Account(
            number = "1000/00004321", alias = "Conto deposito", type = Account.TYPE_SAVINGS, cards = "4321",
            annualRatePercent = 3.0, startBalance = 1850.0, startBalanceDate = savingsStart,
        )
        val savingsTx = mutableListOf<Transaction>()
        fun addSavings(date: LocalDate, amount: Double, desc: String, cat: String) {
            if (date.isAfter(today) || !date.isAfter(savingsStart)) return
            savingsTx += Transaction(date = date.format(fmt), amount = round(amount * 100) / 100, description = desc, category = cat, parsedDate = date)
        }
        tx.filter { it.category == Categories.SAVINGS }.forEach { out ->
            addSavings(out.parsedDate!!, -out.amount, "Bonifico da Conto principale", Categories.TRANSFERS)
        }
        for (back in 4 downTo 1) {
            val endOfMonth = today.minusMonths(back.toLong()).let { it.withDayOfMonth(it.lengthOfMonth()) }
            addSavings(endOfMonth, r(3.8, 5.2), "Liquidazione interessi", Categories.INTEREST)
        }
        addSavings(today.minusMonths(1).withDayOfMonth(12), -21.0, "Pagamento carta *4321 Amazon", "Shopping")
        addSavings(today.minusDays(3), -4.0, "Pagamento carta *4321 Bar Centrale", "Ristoranti")

        val goals = listOf(
            SavingsGoal(name = "Fondo emergenza", type = SavingsGoal.TYPE_GOAL, target = 4500.0, saved = 2600.0, dueDate = today.plusMonths(9), createdAt = today.minusMonths(10)),
            SavingsGoal(name = "Vacanza in Grecia", type = SavingsGoal.TYPE_GOAL, target = 1600.0, saved = 650.0, dueDate = today.plusMonths(7), createdAt = today.minusMonths(3)),
            SavingsGoal(name = "Assicurazione auto", type = SavingsGoal.TYPE_PLANNED, target = 540.0, saved = 225.0, dueDate = today.plusMonths(5).withDayOfMonth(15), repeatsYearly = true, createdAt = today.minusMonths(7)),
            SavingsGoal(name = "Regali di Natale", type = SavingsGoal.TYPE_PLANNED, target = 350.0, saved = 300.0, dueDate = LocalDate.of(today.year, 12, 20).let { if (it.isBefore(today)) it.plusYears(1) else it }, repeatsYearly = true, createdAt = today.minusMonths(4)),
        )

        val db = AppDatabase.getDatabase(context)
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            listOf("transactions", "categories", "category_rules", "savings_goals", "pending_payments").forEach { sql.execSQL("DELETE FROM $it") }
            sql.execSQL("DELETE FROM accounts WHERE id != ${Account.MAIN_ID}")
            sql.execSQL("UPDATE accounts SET alias = 'Conto principale', number = '', cards = '' WHERE id = ${Account.MAIN_ID}")
            db.transactionDao().insertAll(tx)
            val savingsId = db.accountDao().insert(savingsAccount).toInt()
            db.transactionDao().insertAll(savingsTx.map { it.copy(accountId = savingsId) })
            categories.forEach { db.categoryDao().insert(it) }
            goals.forEach { db.savingsGoalDao().insert(it) }
        }
        SettingsRepository(context).setSalaryDay(SALARY_DAY)
        SettingsRepository(context).setOpenAccountId(Account.MAIN_ID)
    }
}
