package com.appgestionesoldi

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Un conto: il principale (stipendio, spese) oppure un conto di accumulo. */
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    /** Numero del conto, usato per riconoscere i giroconti. */
    val number: String,
    val alias: String,
    /** [TYPE_MAIN] oppure [TYPE_SAVINGS]. */
    val type: String,
    /** Ultime 4 cifre delle carte, separate da virgola: "1234,5678". */
    val cards: String = "",
    /** Tasso annuo lordo, per la previsione dell'accumulo. */
    val annualRatePercent: Double = 0.0,
    val startBalance: Double = 0.0,
    /** Il saldo iniziale è quello a fine giornata di questa data. */
    val startBalanceDate: LocalDate? = null,
) {
    val cardList: List<String> get() = cards.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val isSavings: Boolean get() = type == TYPE_SAVINGS

    /** Nome da mostrare: alias, altrimenti "Conto ••" + ultime 4 cifre del numero, altrimenti "Conto" + progressivo. */
    val displayName: String
        get() {
            if (alias.isNotBlank()) return alias.trim()
            if (type == TYPE_MAIN && id == MAIN_ID) return "Conto principale"
            val digits = number.filter { it.isDigit() }
            return if (digits.length >= 4) "Conto ••${digits.takeLast(4)}" else "Conto $id"
        }

    companion object {
        const val MAIN_ID = 1
        const val TYPE_MAIN = "MAIN"
        const val TYPE_SAVINGS = "SAVINGS"
        const val DEFAULT_RATE = 3.0
    }
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun observeAll(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY id")
    suspend fun getAll(): List<Account>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: Int): Account?

    @Insert
    suspend fun insert(account: Account): Long

    @Update
    suspend fun update(account: Account)

    @Delete
    suspend fun delete(account: Account)

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId")
    suspend fun countTransactions(accountId: Int): Int
}
