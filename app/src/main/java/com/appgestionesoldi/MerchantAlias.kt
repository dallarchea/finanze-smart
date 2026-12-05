package com.appgestionesoldi.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.appgestionesoldi.utils.PaymentDedup

/**
 * Nome da mostrare per un esercente come lo scrive la notifica: la banca tronca i nomi
 * ("PLANET PI"), l'app ricorda quello completo ("Planet Pizza").
 * Si impara da solo (notifica del wallet con il nome intero) o quando lo correggi a mano.
 */
@Entity(tableName = "merchant_aliases")
data class MerchantAlias(
    /** Nome come arriva dalla notifica, normalizzato con [PaymentDedup.normalize]. */
    @PrimaryKey val rawName: String,
    val name: String,
)

@Dao
interface MerchantAliasDao {
    @Query("SELECT * FROM merchant_aliases")
    suspend fun getAll(): List<MerchantAlias>

    @Query("SELECT * FROM merchant_aliases WHERE rawName = :rawName")
    suspend fun get(rawName: String): MerchantAlias?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alias: MerchantAlias)
}

/** Ricorda che [raw] va mostrato come [name] (salvo che siano già uguali). */
suspend fun MerchantAliasDao.learn(raw: String, name: String) {
    val key = PaymentDedup.normalize(raw)
    if (key.isBlank() || name.isBlank() || key == PaymentDedup.normalize(name)) return
    upsert(MerchantAlias(key, name.trim()))
    // se qualcuno puntava al vecchio nome, ora punta al nuovo
    getAll().filter { PaymentDedup.normalize(it.name) == key }.forEach { upsert(it.copy(name = name.trim())) }
}

suspend fun MerchantAliasDao.resolve(raw: String): String = get(PaymentDedup.normalize(raw))?.name ?: raw.trim()
