package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import com.appgestionesoldi.Transaction
import java.time.LocalDate

/** Riepilogo di un conto di accumulo. Importi in euro, uscite come numeri positivi. */
data class SavingsSummary(
    val balance: Double,
    val interestThisYear: Double,
    val depositedThisMonth: Double,
    val withdrawnThisMonth: Double,
    val cardSpentThisMonth: Double,
    val forecast12: Double,
)

object SavingsSummaries {

    /**
     * [transactions] sono i movimenti del solo conto.
     * Il saldo parte da [Account.startBalance] (a fine giornata di [Account.startBalanceDate])
     * e somma i movimenti con data successiva; senza data iniziale contano tutti.
     */
    fun compute(account: Account, transactions: List<Transaction>, today: LocalDate): SavingsSummary {
        val start = account.startBalanceDate
        val balance = account.startBalance + transactions
            .filter { tx -> if (start == null) true else tx.parsedDate?.isAfter(start) == true }
            .sumOf { it.amount }

        fun inThisMonth(tx: Transaction) =
            tx.parsedDate?.let { it.year == today.year && it.month == today.month } == true

        fun inThisYear(tx: Transaction) = tx.parsedDate?.year == today.year

        val monthTx = transactions.filter { inThisMonth(it) }

        val interest = transactions
            .filter { it.category == Categories.INTEREST && inThisYear(it) }
            .sumOf { it.amount }
        val deposited = monthTx
            .filter { it.category == Categories.TRANSFERS && it.amount > 0 }
            .sumOf { it.amount }
        val withdrawn = monthTx
            .filter { it.category == Categories.TRANSFERS && it.amount < 0 }
            .sumOf { -it.amount }
        val cardSpent = monthTx
            .filter { it.amount < 0 && it.category != Categories.TRANSFERS && it.category != Categories.INTEREST }
            .sumOf { -it.amount }

        val monthlyRate = account.annualRatePercent / 100 / 12
        val forecast = balance * Math.pow(1 + monthlyRate, 12.0)

        return SavingsSummary(
            balance = balance,
            interestThisYear = interest,
            depositedThisMonth = deposited,
            withdrawnThisMonth = withdrawn,
            cardSpentThisMonth = cardSpent,
            forecast12 = forecast,
        )
    }
}
