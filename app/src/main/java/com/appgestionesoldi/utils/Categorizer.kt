package com.appgestionesoldi.utils

import com.appgestionesoldi.data.database.CategoryRule

/** Nomi di categoria con significato speciale. */
object Categories {
    const val INCOME = "Entrate"
    const val SAVINGS = "Risparmi"
    const val TRANSFERS = "Giroconti"
    const val OTHER = "Altre Uscite"
    const val INTEREST = "Interessi"

    /** Movimenti che spostano soldi tra i tuoi conti: non sono né entrate né spese. */
    val EXCLUDED = setOf(SAVINGS, TRANSFERS)

    val DEFAULTS = listOf(
        INCOME, "Spesa", "Ristoranti", "Casa", "Affitto", "Bollette", "Trasporti",
        "Shopping", "Tempo libero", "Abbonamenti", "Benessere", "Rate e prestiti",
        "Contanti", "Tasse e commissioni", SAVINGS, TRANSFERS, INTEREST, OTHER
    )

    fun isExcluded(category: String) = category in EXCLUDED
}

/** Movimento letto dal file, prima della categorizzazione. */
data class ImportedRow(
    val date: String,
    val amount: Double,
    val description: String,
    val bankCategory: String?,
    val pending: Boolean = false,
    /** Testo della colonna "Conto o carta", se il file ce l'ha. */
    val accountCell: String? = null,
)

object Categorizer {

    /**
     * Chiave "commerciante": descrizione senza numeri, codici e punteggiatura.
     * Serve a riconoscere lo stesso esercente in movimenti diversi.
     */
    fun merchantKey(description: String): String =
        description.lowercase()
            .replace(Regex("[^a-zà-ù ]"), " ")
            .split(" ")
            .filter { it.length > 1 && it !in noiseWords }
            .take(4)
            .joinToString(" ")

    private val noiseWords = setOf("carta", "xxxx", "abi", "cod", "effettuato", "il", "alle", "ore", "mediante", "la", "presso", "di", "del", "spa", "srl", "via")

    fun categorize(
        description: String,
        amount: Double,
        bankCategory: String?,
        rules: List<CategoryRule>,
        userCategories: List<String>,
    ): String {
        // 1. Le correzioni fatte dall'utente vincono sempre
        val key = merchantKey(description)
        if (key.isNotBlank()) rules.firstOrNull { it.merchantKey == key }?.let { return it.category }

        // 2. Categoria proposta dalla banca, se il file la contiene
        val fromBank = bankCategory?.takeIf { it.isNotBlank() && it != "-" }?.let { mapBankCategory(it, amount) }

        // Le entrate restano "Entrate", salvo risparmi/giroconti
        if (amount > 0) {
            return if (fromBank != null && Categories.isExcluded(fromBank)) fromBank
            else keywordCategory(description, amount)?.takeIf { Categories.isExcluded(it) } ?: Categories.INCOME
        }

        // 3. Parole chiave nella descrizione (più precise di "Altre uscite" della banca)
        val fromKeywords = keywordCategory(description, amount)
        if (fromBank != null && fromBank != Categories.OTHER) return fromBank
        if (fromKeywords != null) return fromKeywords

        // 4. Una categoria creata dall'utente il cui nome compare nella descrizione
        val lower = description.lowercase()
        userCategories.firstOrNull { it != Categories.INCOME && it.length > 2 && lower.contains(it.lowercase()) }?.let { return it }

        return fromBank ?: Categories.OTHER
    }

    /** Traduce le categorie delle banche italiane (es. Intesa XME) in quelle dell'app. */
    fun mapBankCategory(bankCategory: String, amount: Double): String {
        val c = bankCategory.lowercase().trim()
        return when {
            c.contains("salvadanaio") || c.contains("investiment") || c.contains("risparmi") -> Categories.SAVINGS
            c.contains("carta di credito") || c.contains("giroconto") || c.contains("trasferimento") -> Categories.TRANSFERS
            c.contains("ristorant") || c.contains("bar") -> "Ristoranti"
            c.contains("alimentari") || c.contains("supermercat") -> "Spesa"
            c.contains("carburant") || c.contains("trasport") || c.contains("pedagg") || c.contains("parchegg") || c.contains("auto") || c.contains("viaggi") -> "Trasporti"
            c.contains("utenze") || c.contains("domiciliazion") || c.contains("telefon") || c.contains("bollett") -> "Bollette"
            c.contains("mutuo") || c.contains("finanziament") || c.contains("prestit") -> "Rate e prestiti"
            c.contains("prelievi") || c.contains("prelievo") -> "Contanti"
            c.contains("imposte") || c.contains("commission") || c.contains("tasse") || c.contains("bolli") -> "Tasse e commissioni"
            c.contains("tempo libero") || c.contains("spettacol") || c.contains("sport") || c.contains("tabacc") -> "Tempo libero"
            c.contains("hi-tech") || c.contains("informatica") || c.contains("abbigliamento") || c.contains("shopping") || c.contains("acquisti") -> "Shopping"
            c.contains("arredamento") || c.contains("elettrodomestici") || c.contains("casa") || c.contains("affitto") -> "Casa"
            c.contains("salute") || c.contains("benessere") || c.contains("farmac") || c.contains("medic") || c.contains("polizz") || c.contains("assicuraz") -> "Benessere"
            c.contains("entrate") || c.contains("bonifici ricevuti") || c.contains("stipend") -> Categories.INCOME
            c.contains("altre uscite") || c.contains("addebiti vari") || c.contains("bonifici in uscita") -> Categories.OTHER
            else -> if (amount > 0) Categories.INCOME else Categories.OTHER
        }
    }

    private val keywordRules: List<Pair<String, List<String>>> = listOf(
        Categories.SAVINGS to listOf("salvadanaio", "accantonamento", "risparmio"),
        Categories.TRANSFERS to listOf("saldo e/c carta", "addebito saldo", "giroconto"),
        "Ristoranti" to listOf("ristorant", "pizz", "trattoria", "osteria", " pub ", " bar ", "snack", "caff", "pasticc", "gelat", "food", "sushi", "burger", "mcdonald", "kebab", "drink", "bistro", "enoteca", "buonristoro", "just eat", "glovo", "deliveroo"),
        "Spesa" to listOf("supermercat", "esselunga", "conad", "coop", "lidl", "eurospin", "carrefour", "crai", "despar", "aldi", " pam ", "penny", "famila", "alimentari", "macelleria", "panific", "frutta", "vino.com"),
        "Trasporti" to listOf("carburant", "benzina", "diesel", " eni ", " q8 ", " esso ", "tamoil", "autostrad", "telepass", "parchegg", "trenitalia", "italo treno", "treno", "taxi", " uber ", "ryanair", "easyjet"),
        "Bollette" to listOf("bollett", "enel", "hera", "a2a", "iren", "luce", "gas ", "acqua", " tim ", "vodafone", "windtre", "iliad", "fastweb", " sky "),
        "Abbonamenti" to listOf("netflix", "spotify", "primevideo", "prime video", "disney", "dazn", "apple.com", "icloud", "google", "claude", "anthropic", "openai", "chatgpt", "youtube"),
        "Shopping" to listOf("amazon", "zalando", "ikea", "decathlon", "mediaworld", "unieuro", "euronics", "shein", "paypal", "ebay"),
        "Tempo libero" to listOf("tabacc", "cinema", "teatro", "club", "discoteca", "palestra", "piscina", "impianti a fune", "skipass", "concerto", "ticket"),
        "Benessere" to listOf("farmacia", "parafarmacia", "medico", "dentist", "ospedale", "ottica", "parrucch", "estetic", "polizza"),
        "Rate e prestiti" to listOf("finanziamento rateale", " rata ", "mutuo", "quota capitale"),
        "Contanti" to listOf("prelievo", "bancomat", " atm "),
        "Affitto" to listOf("affitto", "canone locazione"),
        "Tasse e commissioni" to listOf("commissione", "comm.", "imposta", "bollo", "canone", "f24"),
    )

    fun keywordCategory(description: String, amount: Double): String? {
        val lower = " " + description.lowercase() + " "
        return keywordRules.firstOrNull { (_, words) -> words.any { lower.contains(it) } }?.first
    }
}
