package com.appgestionesoldi.utils

data class ColumnMapping(
    val date: Int,
    val amount: Int,
    val description: Int,
    val category: Int? = null,
    val status: Int? = null,
    /** Colonna "Conto o carta": dice a quale conto appartiene ogni riga (facoltativa). */
    val account: Int? = null
)

data class DetectedColumns(val mapping: ColumnMapping?, val confident: Boolean)

object ColumnDetector {
    private const val THRESHOLD_NUM = 4
    private const val LENIENT_NUM = 3
    private const val THRESHOLD_DEN = 5
    private val numberRegex = Regex("""^[+-]?(€|EUR)?[+-]?\d[\d.,]*(€|EUR)?$""", RegexOption.IGNORE_CASE)
    private val pendingMarkers = listOf("non contabilizz", "da contabilizzare", "in attesa", "pending", "autorizzat")

    fun isPending(status: String?): Boolean {
        val s = status?.lowercase() ?: return false
        return pendingMarkers.any { s.contains(it) }
    }

    fun signature(headers: List<String>): String =
        headers.joinToString("|") { it.trim().lowercase().replace(Regex("""\s+"""), " ") }

    private const val SAMPLE_ROWS = 50
    private val bookedMarkers = listOf("contabilizz", "eseguit", "completat", "booked")
    private val statusHints = listOf("stato", "status", "contabilizz")

    fun detect(headers: List<String>, allRows: List<List<String>>): DetectedColumns {
        val strict = detectAt(headers, allRows, THRESHOLD_NUM)
        if (strict.mapping != null) return strict
        // File corti con righe di totale: si riprova con una soglia piu bassa, ma il risultato non e sicuro.
        return DetectedColumns(detectAt(headers, allRows, LENIENT_NUM).mapping, false)
    }

    private fun detectAt(headers: List<String>, allRows: List<List<String>>, thresholdNum: Int): DetectedColumns {
        val rows = allRows.take(SAMPLE_ROWS)
        val width = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
        val columns = (0 until width).map { c -> rows.map { it.getOrNull(c)?.trim().orEmpty() } }
        val nonEmpty = columns.map { col -> col.filter { it.isNotEmpty() } }
        val head = (0 until width).map { headers.getOrNull(it)?.trim()?.lowercase().orEmpty() }

        fun mostly(c: Int, test: (String) -> Boolean): Boolean {
            val cells = nonEmpty[c]
            if (cells.isEmpty()) return false
            return cells.count(test) * THRESHOLD_DEN >= cells.size * thresholdNum
        }

        val isDate = { s: String -> parseDate(s) != null }
        val isNumber = { s: String -> parseDate(s) == null && numberRegex.matches(s.replace(" ", "")) }

        val dateCandidates = (0 until width).filter { mostly(it, isDate) }
        val dateChoice = pick(dateCandidates, head, listOf("data", "date"))
        val amountCandidates = (0 until width).filter { c ->
            c != dateChoice?.first && mostly(c, isNumber) &&
                nonEmpty[c].filter(isNumber).map { parseAmount(it) }.distinct().size >= 2
        }
        val notBalance = amountCandidates.filterNot { head[it].contains("saldo") || head[it].contains("balance") }
        val amountChoice = pick(notBalance.ifEmpty { amountCandidates }, head, listOf("importo", "amount"))
        val dateCol = dateChoice?.first
        val amountCol = amountChoice?.first
        if (dateCol == null || amountCol == null) return DetectedColumns(null, false)

        val used = mutableSetOf(dateCol, amountCol)
        val isTextual = { c: Int -> c !in used && nonEmpty[c].isNotEmpty() && !mostly(c, isDate) && !mostly(c, isNumber) }

        val category = (0 until width).firstOrNull { c ->
            c !in used && (head[c].contains("categoria") || head[c].contains("category"))
        }
        category?.let { used.add(it) }

        val looksLikeStatus = { s: String -> isPending(s) || bookedMarkers.any { s.lowercase().contains(it) } }
        val statusCandidates = (0 until width).filter { c ->
            isTextual(c) && nonEmpty[c].distinct().size <= 5 && nonEmpty[c].any { isPending(it) }
        }
        val status = statusCandidates.firstOrNull { c -> statusHints.any { head[c].contains(it) } }
            ?: statusCandidates.firstOrNull { c -> nonEmpty[c].distinct().all(looksLikeStatus) }
        status?.let { used.add(it) }

        // solo una colonna di testo: "Saldo conto" con numeri non dice a quale conto va la riga
        val account = (0 until width).firstOrNull { c ->
            isTextual(c) && !head[c].contains("contabilizz") &&
                (head[c].contains("conto") || head[c].contains("carta"))
        }
        account?.let { used.add(it) }

        val description = (0 until width)
            .filter { isTextual(it) && !mostly(it, ::looksLikeCode) }
            .sortedWith(
                compareByDescending<Int> { nonEmpty[it].distinct().size }
                    .thenByDescending { nonEmpty[it].map { s -> s.length }.average() }
            )
            .firstOrNull() ?: return DetectedColumns(null, false)

        return DetectedColumns(
            ColumnMapping(dateCol, amountCol, description, category, status, account),
            dateChoice.second && amountChoice.second
        )
    }

    private fun looksLikeCode(s: String) = !s.contains(' ') && s.any { it.isDigit() }

    /** Sceglie fra i candidati; secondo = true se la scelta non e' ambigua. */
    private fun pick(candidates: List<Int>, head: List<String>, keywords: List<String>): Pair<Int, Boolean>? {
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates[0] to true
        val named = candidates.filter { c -> keywords.any { head[c].contains(it) } }
        return when (named.size) {
            1 -> named[0] to true
            0 -> candidates.first() to false
            else -> {
                // Piu colonne con la parola chiave: vince quella con l'intestazione esatta (es. "Data" su "Data valuta").
                val exact = named.filter { c -> keywords.contains(head[c]) }
                if (exact.size == 1) exact[0] to true else named.first() to false
            }
        }
    }
}
