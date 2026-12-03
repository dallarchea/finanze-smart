package com.appgestionesoldi.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** Regola appresa: i movimenti di questo esercente vanno in questa categoria. */
@Entity(tableName = "category_rules")
data class CategoryRule(
    @PrimaryKey val merchantKey: String,
    val category: String,
)

@Dao
interface CategoryRuleDao {
    @Query("SELECT * FROM category_rules")
    suspend fun getAll(): List<CategoryRule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CategoryRule)

    @Query("UPDATE category_rules SET category = :newName WHERE category = :oldName")
    suspend fun renameCategory(oldName: String, newName: String)
}
