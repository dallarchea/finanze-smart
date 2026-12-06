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
    /**
     * Spesa divisa: parte del pagamento che ti devono gli altri. [amount] è solo la tua quota,
     * quindi statistiche e budget contano quello che hai speso davvero.
     */
    val sharedAmount: Double = 0.0,
    /** Con chi hai diviso la spesa (testo libero, es. "Mario"). */
    val sharedWith: String? = null,
    /** True quando gli altri ti hanno restituito la loro quota. */
    val sharedSettled: Boolean = false,
    /** Il conto a cui appartiene il movimento. */
    val accountId: Int = Account.MAIN_ID,
    /**
     * Pagamento con carta (dal wallet o con la carta nominata nella notifica): non è mai un giroconto.
     * Un bonifico notificato dall'app della banca resta false e può collegarsi a un altro conto.
     */
    val isCardPayment: Boolean = false,
) {
    /** Ti devono ancora la quota di questa spesa. */
    val isOpenCredit get() = sharedAmount > 0.005 && !sharedSettled

    companion object {
        const val SOURCE_IMPORT = "import"
        const val SOURCE_MANUAL = "manual"
        const val SOURCE_WALLET = "wallet"
        /** Riga dell'estratto conto non ancora contabilizzata dalla banca. */
        const val SOURCE_PROVISIONAL = "provisional"
    }
}
