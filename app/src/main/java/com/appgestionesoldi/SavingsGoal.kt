package com.appgestionesoldi.data.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Un accantonamento: un obiettivo di risparmio ("Fondo emergenza", "Vacanze")
 * o una spesa prevista da preparare per tempo ("Assicurazione auto", "Regali di Natale").
 */
@Entity(tableName = "savings_goals")
data class SavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    /** [TYPE_GOAL] o [TYPE_PLANNED]. */
    val type: String,
    val target: Double,
    /** Quanto hai già messo da parte. */
    val saved: Double = 0.0,
    /** Scadenza: facoltativa per gli obiettivi, obbligatoria per le spese previste. */
    val dueDate: LocalDate? = null,
    /** Spesa che torna ogni anno (assicurazione, bollo): dopo il pagamento riparte da zero. */
    val repeatsYearly: Boolean = false,
    val createdAt: LocalDate = LocalDate.now(),
) {
    val isPlannedExpense get() = type == TYPE_PLANNED

    companion object {
        const val TYPE_GOAL = "goal"
        const val TYPE_PLANNED = "planned"
    }
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY dueDate IS NULL, dueDate, name")
    fun observeAll(): Flow<List<SavingsGoal>>

    @Query("SELECT * FROM savings_goals")
    suspend fun getAll(): List<SavingsGoal>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun get(id: Int): SavingsGoal?

    @Insert
    suspend fun insert(goal: SavingsGoal): Long

    @Update
    suspend fun update(goal: SavingsGoal)

    @Delete
    suspend fun delete(goal: SavingsGoal)
}
