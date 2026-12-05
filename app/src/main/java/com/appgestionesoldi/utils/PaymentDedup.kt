package com.appgestionesoldi.utils

/**
 * Riconosce lo stesso pagamento notificato da due app (banca e wallet).
 * La banca tronca il nome dell'esercente ("PLANET PI"), il wallet lo dà intero
 * ("PLANET PIZZA"): per questo confrontiamo i nomi per prefisso.
 */
object PaymentDedup {
    /** Nome confrontabile: minuscolo, spazi singoli, senza spazi ai bordi. */
    fun normalize(name: String) = name.trim().replace(Regex("\\s+"), " ").lowercase()

    /** True se i due nomi indicano lo stesso esercente (uno è l'inizio dell'altro). */
    fun sameMerchant(a: String, b: String): Boolean {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return false
        val (short, long) = if (x.length <= y.length) x to y else y to x
        return short.length >= 3 && long.startsWith(short)
    }

    /** Il nome più completo tra i due, se indicano lo stesso esercente; altrimenti null. */
    fun moreComplete(current: String, candidate: String): String? {
        if (!sameMerchant(current, candidate)) return null
        return if (normalize(candidate).length > normalize(current).length) candidate.trim() else null
    }
}
