package com.appgestionesoldi.data.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.appgestionesoldi.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<Transaction>): List<Long>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId AND parsedDate >= :startDate AND parsedDate <= :endDate ORDER BY parsedDate DESC")
    fun getTransactionsForPeriod(accountId: Int, startDate: LocalDate, endDate: LocalDate): Flow<List<Transaction>>

    @Update
    suspend fun update(transaction: Transaction)

    @Delete
    suspend fun delete(transaction: Transaction)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT * FROM transactions WHERE accountId = :accountId AND parsedDate >= :startDate ORDER BY parsedDate ASC")
    fun getTransactionsFrom(accountId: Int, startDate: LocalDate): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId")
    suspend fun getAllForAccount(accountId: Int): List<Transaction>

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<Transaction>

    /** Emette a ogni modifica della tabella: usato per aggiornare i widget. */
    @Query("SELECT * FROM transactions")
    fun observeAll(): Flow<List<Transaction>>

    @Update
    suspend fun updateAll(transactions: List<Transaction>)

    @Insert
    suspend fun insert(transaction: Transaction): Long

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Int): Transaction?

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY parsedDate DESC, id DESC")
    fun observeAllNewestFirst(accountId: Int): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId AND parsedDate >= :from")
    suspend fun getFrom(accountId: Int, from: LocalDate): List<Transaction>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId AND source = :source AND parsedDate >= :from AND parsedDate <= :to")
    suspend fun getBySourceBetween(accountId: Int, source: String, from: LocalDate, to: LocalDate): List<Transaction>
}
