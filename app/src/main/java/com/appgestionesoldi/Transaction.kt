package com.appgestionesoldi

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String, // Data originale dal file
    val amount: Double,
    val description: String,
    val category: String,
    val parsedDate: LocalDate?,
    /** Da dove arriva: import, manual, wallet (rilevato da notifica). */
    val source: String = SOURCE_IMPORT,
) {
    companion object {
        const val SOURCE_IMPORT = "import"
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_WALLET = "wallet"
    }
}
