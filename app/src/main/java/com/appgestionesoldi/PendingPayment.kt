package com.appgestionesoldi.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import com.appgestionesoldi.Account
import kotlinx.coroutines.flow.Flow

/** Pagamento rilevato da una notifica, in attesa di conferma dell'utente. */
@Entity(tableName = "pending_payments")
data class PendingPayment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val amount: Double,          // negativo = spesa
    val merchant: String,
    val suggestedCategory: String,
    val sourceApp: String,       // nome leggibile, es. "Google Wallet"
    val createdAt: Long,         // epoch millis
    val accountId: Int = Account.MAIN_ID,
    val cardDigits: String? = null, // cifre di una carta registrata nominata nella notifica; null = conto per ripiego
)

@Dao
interface PendingPaymentDao {
    @Query("SELECT * FROM pending_payments ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PendingPayment>>

    @Query("SELECT * FROM pending_payments WHERE id = :id")
    suspend fun get(id: Int): PendingPayment?

    @Query("SELECT * FROM pending_payments WHERE createdAt >= :since")
    suspend fun createdSince(since: Long): List<PendingPayment>

    @Insert
    suspend fun insert(payment: PendingPayment): Long

    @Update
    suspend fun update(payment: PendingPayment)

    @Query("DELETE FROM pending_payments WHERE id = :id")
    suspend fun delete(id: Int)
}
