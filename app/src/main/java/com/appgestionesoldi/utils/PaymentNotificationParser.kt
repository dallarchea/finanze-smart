package com.appgestionesoldi.utils

/** Movimento riconosciuto in una notifica: [amount] negativo = spesa, positivo = entrata (es. stipendio). */
data class DetectedPayment(val amount: Double, val merchant: String, val sourceApp: String, val cardDigits: String? = null) {
    val isIncome get() = amount > 0
}

/**
 * Riconosce i pagamenti nelle notifiche di wallet e app bancarie.
 * Lavora solo su testo: nessun dato lascia il telefono.
 */
object PaymentNotificationParser {

    /**
     * [requiresPaymentKeyword]: l'app notifica anche altro, serve una parola che indichi un pagamento.
     * [detectsIncome]: le notifiche di soldi in entrata (accrediti, bonifici ricevuti) diventano entrate.
     * [isWallet]: ogni pagamento notificato è fatto con una carta.
     */
    private data class Source(
        val name: String,
        val requiresPaymentKeyword: Boolean,
        val detectsIncome: Boolean = false,
        val isWallet: Boolean = false,
    )

    /** App ascoltate. Le notifiche di tutte le altre app vengono ignorate. */
    private val sources = mapOf(
        "com.google.android.apps.walletnfcrel" to Source("Google Wallet", requiresPaymentKeyword = false, isWallet = true),
        "com.samsung.android.spay" to Source("Samsung Wallet", requiresPaymentKeyword = false, isWallet = true),
        "com.samsung.android.samsungpay.gear" to Source("Samsung Wallet", requiresPaymentKeyword = false, isWallet = true),
        // App bancarie: notificano anche altro (bonifici in entrata, avvisi), quindi
        // serve una parola che indichi un pagamento.
        // L'accredito dello stipendio non ha una notifica del wallet: lo prendiamo dalla banca.
        "com.latuabancaperandroid" to Source("App della banca", requiresPaymentKeyword = true, detectsIncome = true),
    )

    /** Il nome dell'app di provenienza da mostrare: senza nomi di banche, anche per i pagamenti salvati prima. */
    fun displaySourceApp(stored: String): String =
        // nome salvato dalle versioni precedenti nei pagamenti in attesa
        if (stored == "Intesa Sanpaolo") "App della banca" else stored

    /**
     * Pagamento con carta: arriva da un wallet, oppure la notifica nomina una carta.
     * Un bonifico notificato dall'app della banca, senza carta, no: può essere un giroconto.
     */
    fun isCardPayment(sourceApp: String, cardDigits: String?): Boolean =
        cardDigits != null || sources.values.any { it.isWallet && it.name == sourceApp }

    /** Pacchetto usato da `adb shell cmd notification post` per i test in debug. */
    const val DEBUG_TEST_PACKAGE = "com.android.shell"

    fun isSupported(packageName: String, allowDebug: Boolean = false) =
        packageName in sources || (allowDebug && packageName == DEBUG_TEST_PACKAGE)

    private val paymentKeywords = listOf("pagamento", "pagato", "addebito", "acquisto", "speso", "transazione", "prelievo", "payment", "paid")
    private val incomingKeywords = listOf("ricevut", "accredit", "in entrata", "received", "stipendio", "emolument", "rimbors", "refund", "stornat")
    private val failedKeywords = listOf("annullat", "rifiutat", "declined", "non riuscit", "negat", "fallit")

    private const val NUM = """\d{1,3}(?:[.\s]\d{3})*(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?"""
    private val amountRegex = Regex("""(?:€|EUR)\s?($NUM)|($NUM)\s?(?:€|EUR)""", RegexOption.IGNORE_CASE)

    fun parse(packageName: String, title: String?, text: String?, allowDebug: Boolean = false): DetectedPayment? {
        val source = sources[packageName]
            ?: if (allowDebug && packageName == DEBUG_TEST_PACKAGE) Source("Test", requiresPaymentKeyword = false, detectsIncome = true) else return null

        val t = title.orEmpty().trim()
        val body = text.orEmpty().trim()
        val all = "$t $body"
        val lower = all.lowercase()

        if (failedKeywords.any { lower.contains(it) }) return null
        val incoming = incomingKeywords.any { lower.contains(it) }
        // Soldi in entrata: li registriamo solo dalle app che lo prevedono (la banca), mai dal wallet
        if (incoming && !source.detectsIncome) return null
        if (!incoming && source.requiresPaymentKeyword && paymentKeywords.none { lower.contains(it) }) return null

        val match = amountRegex.find(all) ?: return null
        val amount = parseAmount(match.groupValues[1].ifEmpty { match.groupValues[2] }.replace(" ", ""))
        if (amount <= 0.0) return null

        val card = AccountMatcher.cardDigitsIn(all)
        return if (incoming) DetectedPayment(amount, extractPayer(t, body), source.name, card)
        else DetectedPayment(-amount, extractMerchant(t, body, source.name), source.name, card)
    }

    private val payerAfter = Regex("""\b(?:da|dall[ao]?|ordinante:?)\s+(.+?)(?:\s+con\s|\s+il\s|\s+sul\s|\s+per\s|[,.;]\s|\s*$)""", RegexOption.IGNORE_CASE)

    /** Chi ha mandato i soldi: "… da MARIO ROSSI", altrimenti "Stipendio" o il titolo della notifica. */
    private fun extractPayer(title: String, body: String): String {
        payerAfter.find(body)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() && !amountRegex.containsMatchIn(it) }
            ?.let { return it.take(60) }
        val lower = "$title $body".lowercase()
        if ("stipendio" in lower || "emolument" in lower) return "Stipendio"
        if (title.isNotBlank() && !amountRegex.containsMatchIn(title) && title.lowercase() !in genericTitles) return title.take(60)
        return if ("bonifico" in lower) "Bonifico ricevuto" else "Accredito"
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

    private val genericTitles = setOf("pagamento", "pagamento effettuato", "google wallet", "samsung wallet", "intesa sanpaolo", "transazione", "nuovo pagamento", "payment",
        "bonifico", "bonifico ricevuto", "accredito", "nuovo accredito", "entrata", "movimento in entrata", "avviso")
}
