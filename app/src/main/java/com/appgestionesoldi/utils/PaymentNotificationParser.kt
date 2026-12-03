package com.appgestionesoldi.utils

/** Pagamento riconosciuto in una notifica. [amount] è negativo (spesa). */
data class DetectedPayment(val amount: Double, val merchant: String, val sourceApp: String)

/**
 * Riconosce i pagamenti nelle notifiche di wallet e app bancarie.
 * Lavora solo su testo: nessun dato lascia il telefono.
 */
object PaymentNotificationParser {

    private data class Source(val name: String, val requiresPaymentKeyword: Boolean)

    /** App ascoltate. Le notifiche di tutte le altre app vengono ignorate. */
    private val sources = mapOf(
        "com.google.android.apps.walletnfcrel" to Source("Google Wallet", requiresPaymentKeyword = false),
        "com.samsung.android.spay" to Source("Samsung Wallet", requiresPaymentKeyword = false),
        "com.samsung.android.samsungpay.gear" to Source("Samsung Wallet", requiresPaymentKeyword = false),
        // App bancarie: notificano anche altro (bonifici in entrata, avvisi), quindi
        // serve una parola che indichi un pagamento.
        "com.latuabancaperandroid" to Source("Intesa Sanpaolo", requiresPaymentKeyword = true),
    )

    /** Pacchetto usato da `adb shell cmd notification post` per i test in debug. */
    const val DEBUG_TEST_PACKAGE = "com.android.shell"

    fun isSupported(packageName: String, allowDebug: Boolean = false) =
        packageName in sources || (allowDebug && packageName == DEBUG_TEST_PACKAGE)

    private val paymentKeywords = listOf("pagamento", "pagato", "addebito", "acquisto", "speso", "transazione", "prelievo", "payment", "paid")
    private val incomeKeywords = listOf("ricevut", "accredit", "rimbors", "in entrata", "refund", "received", "stornat", "annullat", "rifiutat", "declined", "non riuscit")

    private const val NUM = """\d{1,3}(?:[.\s]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?"""
    private val amountRegex = Regex("""(?:€|EUR)\s?($NUM)|($NUM)\s?(?:€|EUR)""", RegexOption.IGNORE_CASE)

    fun parse(packageName: String, title: String?, text: String?, allowDebug: Boolean = false): DetectedPayment? {
        val source = sources[packageName]
            ?: if (allowDebug && packageName == DEBUG_TEST_PACKAGE) Source("Test", requiresPaymentKeyword = false) else return null

        val t = title.orEmpty().trim()
        val body = text.orEmpty().trim()
        val all = "$t $body"
        val lower = all.lowercase()

        if (incomeKeywords.any { lower.contains(it) }) return null
        if (source.requiresPaymentKeyword && paymentKeywords.none { lower.contains(it) }) return null

        val match = amountRegex.find(all) ?: return null
        val amount = parseAmount(match.groupValues[1].ifEmpty { match.groupValues[2] }.replace(" ", ""))
        if (amount <= 0.0) return null

        return DetectedPayment(-amount, extractMerchant(t, body, source.name), source.name)
    }

    private val merchantAfter = Regex("""(?:presso|da|at|a favore di|merchant:?)\s+(.+?)(?:\s+con\s|\s+il\s|\s+alle\s|\s+tramite\s|[,.;]\s|\s*$)""", RegexOption.IGNORE_CASE)

    private fun extractMerchant(title: String, body: String, fallback: String): String {
        // Google/Samsung Wallet: il titolo è il nome dell'esercente
        if (title.isNotBlank() && !amountRegex.containsMatchIn(title) && title.lowercase() !in genericTitles) {
            return title.take(60)
        }
        merchantAfter.find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() && !amountRegex.matches(it) }
            ?.let { return it.take(60) }
        // Testo tipo "4,50 € · Bar Centrale": tolgo importo e dettagli della carta
        val cleaned = body.replace(amountRegex, "")
            .replace(Regex("""(?i)\bcon\b.*$"""), "")
            .trim(' ', '·', '-', ',', '.', ':')
        return cleaned.takeIf { it.length in 2..60 } ?: fallback
    }

    private val genericTitles = setOf("pagamento", "pagamento effettuato", "google wallet", "samsung wallet", "intesa sanpaolo", "transazione", "nuovo pagamento", "payment")
}
