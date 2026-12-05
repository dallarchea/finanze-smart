package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Totali di un ciclo (da uno stipendio al successivo). */
data class CycleSummary(
    val label: String,
    val start: LocalDate,
    val end: LocalDate,
    val income: Double,
    val expenses: Double,
    /** Soldi spostati sui risparmi (categoria "Risparmi"). */
    val saved: Double,
    val isCurrent: Boolean,
) {
    val net get() = income - expenses
    val hasData get() = income > 0.005 || expenses > 0.005
}

data class CategoryTrend(
    val name: String,
    /** Speso nel ciclo attuale. */
    val current: Double,
    /** Speso nel ciclo attuale senza le spese straordinarie: è questo che si confronta con la media. */
    val currentOrdinary: Double,
    /** Media mensile dei cicli chiusi. */
    val average: Double,
    /** Quota sulla spesa media mensile (0..1). */
    val share: Double,
) {
    /** Nel ciclo attuale c'è solo spesa straordinaria: il confronto con la media non ha senso. */
    val isOnlyExtraordinary: Boolean get() = current > 0.005 && currentOrdinary < 1.0

    /** Variazione del ciclo attuale rispetto alla media, in percentuale. Nulla se la categoria ha solo spese straordinarie. */
    val deltaPercent: Int? get() =
        if (average > 1 && !isOnlyExtraordinary) ((currentOrdinary - average) / average * 100).roundToInt() else null
}

data class MerchantSpend(val name: String, val total: Double, val count: Int)

/** Uscita molto più grande del solito (es. lavori in casa, un acquisto importante). */
data class OneOffExpense(val name: String, val category: String, val amount: Double, val date: LocalDate)

data class RecurringExpense(val name: String, val category: String, val monthly: Double, val months: Int) {
    val yearly get() = monthly * 12
}

/** Un indice di bilancio con il suo valore di riferimento. */
data class FinancialRatio(
    val label: String,
    val value: Double,
    val target: Double,
    val higherIsBetter: Boolean,
    val explanation: String,
    /** Già mostrato nei riquadri in alto: non si ripete nell'elenco degli indici. */
    val shownInKpi: Boolean = false,
) {
    val isHealthy get() = if (higherIsBetter) value >= target else value <= target
}

enum class TipLevel { WARNING, SUGGESTION, POSITIVE }

data class SavingTip(
    val level: TipLevel,
    val title: String,
    val body: String,
    /** Risparmio stimato in un anno seguendo il consiglio, se calcolabile. */
    val yearlySaving: Double? = null,
    /** Riguarda il ciclo in corso (non la media storica). */
    val aboutCurrentCycle: Boolean = false,
    /** Identifica i consigli che la scheda "Questo ciclo" tratta in modo particolare. */
    val id: String? = null,
) {
    companion object {
        const val ID_PROJECTION = "projection"
        const val ID_ONE_OFFS = "one-offs"
    }
}

data class Diagnosis(val score: Int, val verdict: String, val summary: String)

/** Ripartizione stile 50/30/20 sulle entrate medie (valori 0..1). */
data class BudgetSplit(val needs: Double, val wants: Double, val savings: Double)

data class FinancialReport(
    /** Ultimi cicli, dal più vecchio al ciclo attuale. */
    val cycles: List<CycleSummary>,
    /** Cicli chiusi con dati, su cui si calcolano le medie. */
    val monthsAnalyzed: Int,
    val avgIncome: Double,
    val avgExpenses: Double,
    val avgSaved: Double,
    val savingsRate: Double?,
    /** Variabilità delle entrate (coefficiente di variazione): bassa = entrate regolari. */
    val incomeVariability: Double?,
    /** Spesa media degli ultimi 3 cicli chiusi rispetto ai 3 precedenti (es. 0.12 = +12%). */
    val expenseTrend: Double?,
    val fixedMonthly: Double,
    val variableMonthly: Double,
    val split: BudgetSplit?,
    val ratios: List<FinancialRatio>,
    val categories: List<CategoryTrend>,
    val topMerchants: List<MerchantSpend>,
    val recurring: List<RecurringExpense>,
    /** Spesa prevista a fine ciclo: spese ordinarie al ritmo attuale + quelle straordinarie già fatte. */
    val projection: Double?,
    /** Spese straordinarie del ciclo attuale, tenute fuori dai confronti con la media. */
    val oneOffs: List<OneOffExpense>,
    val bestCycle: CycleSummary?,
    val worstCycle: CycleSummary?,
    val tips: List<SavingTip>,
    val diagnosis: Diagnosis,
) {
    val current get() = cycles.lastOrNull()
    val hasEnoughData get() = monthsAnalyzed >= 1
}

/**
 * Analisi del conto "da analista di bilancio": medie, indici, struttura dei costi,
 * tendenze e consigli concreti per risparmiare. Lavora solo sui movimenti in memoria.
 */
object FinancialAnalysis {

    /** Spese difficili da comprimere nel breve periodo. */
    val FIXED_CATEGORIES = setOf("Affitto", "Bollette", "Rate e prestiti", "Abbonamenti", "Tasse e commissioni")
    /** Necessità (il "50" della regola 50/30/20). */
    val NEEDS_CATEGORIES = setOf("Spesa", "Casa", "Affitto", "Bollette", "Trasporti", "Rate e prestiti", "Benessere", "Tasse e commissioni")
    /** Spese voluttuarie su cui di solito si può risparmiare. */
    val DISCRETIONARY_CATEGORIES = setOf("Ristoranti", "Shopping", "Tempo libero", "Abbonamenti")
    private val HOUSING_CATEGORIES = setOf("Affitto", "Casa", "Bollette")

    private const val SMALL_EXPENSE = 10.0

    /** Soglia oltre cui una singola uscita è straordinaria: 40% della spesa mensile media, almeno 500 €. */
    fun oneOffThreshold(avgExpenses: Double): Double = maxOf(500.0, avgExpenses * 0.4)

    /**
     * Una singola uscita è straordinaria se supera la soglia e non è abituale per la sua categoria
     * (oltre il doppio di quanto ci si spende in media al mese): un affitto che torna ogni mese non lo è.
     */
    fun isOneOff(amountAbs: Double, threshold: Double, categoryMonthlyAvg: Double): Boolean =
        amountAbs >= threshold && amountAbs > 2 * categoryMonthlyAvg

    fun analyze(
        transactions: List<Transaction>,
        cycle: FinanceCycle,
        cyclesBack: Int = 12,
        today: LocalDate = LocalDate.now(),
    ): FinancialReport {
        val monthLabel = DateTimeFormatter.ofPattern("MMM", Locale.ITALIAN)
        val dated = transactions.filter { it.parsedDate != null }

        val ranges = (-(cyclesBack - 1)..0).map { offset ->
            Triple(offset, cycle.getPeriodStart(offset, today), cycle.getPeriodEnd(offset, today))
        }
        val byCycle = ranges.map { (_, start, end) ->
            dated.filter { !it.parsedDate!!.isBefore(start) && !it.parsedDate.isAfter(end) }
        }
        val cycles = ranges.mapIndexed { i, (offset, start, end) ->
            val list = byCycle[i]
            val counted = list.filter { !Categories.isExcluded(it.category) }
            CycleSummary(
                label = start.format(monthLabel).replaceFirstChar { it.uppercase() },
                start = start,
                end = end,
                income = counted.filter { it.amount > 0 }.sumOf { it.amount },
                expenses = counted.filter { it.amount < 0 }.sumOf { -it.amount },
                saved = -list.filter { it.category == Categories.SAVINGS }.sumOf { it.amount },
                isCurrent = offset == 0,
            )
        }

        // Le medie usano solo i cicli chiusi che hanno movimenti
        val closedIdx = cycles.indices.filter { !cycles[it].isCurrent && cycles[it].hasData }
        val closed = closedIdx.map { cycles[it] }
        val closedTx = closedIdx.flatMap { byCycle[it] }
        val n = closed.size
        val currentTx = byCycle.last()

        val avgIncome = closed.averageOrZero { it.income }
        val avgExpenses = closed.averageOrZero { it.expenses }
        val avgSaved = closed.averageOrZero { it.saved }
        val savingsRate = if (avgIncome > 0) (avgIncome - avgExpenses) / avgIncome else null

        val incomeVariability = closed.map { it.income }.filter { it > 0 }.takeIf { it.size >= 3 }?.let { values ->
            val mean = values.average()
            sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size) / mean
        }
        val expenseTrend = closed.takeIf { it.size >= 6 }?.let { list ->
            val recent = list.takeLast(3).sumOf { it.expenses } / 3
            val before = list.dropLast(3).takeLast(3).sumOf { it.expenses } / 3
            if (before > 0) (recent - before) / before else null
        }

        // Spese per categoria
        val closedExpenses = closedTx.filter { it.amount < 0 && !Categories.isExcluded(it.category) }
        val currentExpenses = currentTx.filter { it.amount < 0 && !Categories.isExcluded(it.category) }
        val monthlyByCategory = closedExpenses.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { -it.amount } / n.coerceAtLeast(1) }
        val currentByCategory = currentExpenses.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { -it.amount } }

        // Una singola uscita oltre il 40% della spesa mensile media (almeno 500 €) e fuori dall'abitudine
        // della sua categoria è straordinaria: la contiamo, ma non la usiamo per giudicare il ritmo di spesa.
        val oneOffThreshold = oneOffThreshold(avgExpenses)
        val (oneOffTx, ordinaryTx) = currentExpenses.partition {
            isOneOff(-it.amount, oneOffThreshold, monthlyByCategory[it.category] ?: 0.0)
        }
        val ordinaryByCategory = ordinaryTx.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { -it.amount } }
        val oneOffs = oneOffTx.sortedBy { it.amount }.map { OneOffExpense(readableName(it), it.category, -it.amount, it.parsedDate!!) }

        val categories = (monthlyByCategory.keys + currentByCategory.keys).map { name ->
            val avg = monthlyByCategory[name] ?: 0.0
            CategoryTrend(name, currentByCategory[name] ?: 0.0, ordinaryByCategory[name] ?: 0.0, avg, if (avgExpenses > 0) avg / avgExpenses else 0.0)
        }.sortedByDescending { maxOf(it.average, it.current) }

        fun monthly(names: Set<String>) = names.sumOf { monthlyByCategory[it] ?: 0.0 }

        val recurring = findRecurring(closedIdx.takeLast(6).map { byCycle[it] })
        val recurringOutsideFixed = recurring.filter { it.category !in FIXED_CATEGORIES }.sumOf { it.monthly }
        val fixedMonthly = (monthly(FIXED_CATEGORIES) + recurringOutsideFixed).coerceAtMost(avgExpenses)
        val variableMonthly = (avgExpenses - fixedMonthly).coerceAtLeast(0.0)

        val split = if (avgIncome > 0) {
            val needs = monthly(NEEDS_CATEGORIES)
            BudgetSplit(
                needs = needs / avgIncome,
                wants = (avgExpenses - needs).coerceAtLeast(0.0) / avgIncome,
                savings = (avgIncome - avgExpenses) / avgIncome,
            )
        } else null

        val ratios = buildList {
            if (savingsRate != null) add(FinancialRatio("Tasso di risparmio", savingsRate, 0.20, true, "Quota delle entrate che ti resta a fine mese, dopo tutte le spese.", shownInKpi = true))
            if (avgIncome > 0) {
                add(FinancialRatio("Rate sul reddito", monthly(setOf("Rate e prestiti")) / avgIncome, 0.30, false, "Peso di mutui e finanziamenti. Le banche considerano sostenibile fino al 30–35%."))
                add(FinancialRatio("Casa sul reddito", monthly(HOUSING_CATEGORIES) / avgIncome, 0.35, false, "Affitto, casa e bollette insieme. Sopra il 35% il bilancio diventa rigido."))
                add(FinancialRatio("Costi fissi sulle entrate", fixedMonthly / avgIncome, 0.50, false, "Spese che tornano ogni mese. Più sono basse, più margine hai per imprevisti."))
                add(FinancialRatio("Spese voluttuarie sul reddito", monthly(DISCRETIONARY_CATEGORIES) / avgIncome, 0.30, false, "Ristoranti, shopping, svago e abbonamenti: la leva più rapida per risparmiare."))
            }
        }

        // Previsione di fine ciclo al ritmo attuale
        val current = cycles.last()
        val elapsed = ChronoUnit.DAYS.between(current.start, today) + 1
        val length = ChronoUnit.DAYS.between(current.start, current.end) + 1
        val ordinarySpent = ordinaryTx.sumOf { -it.amount }
        val projection = if (elapsed >= 5 && current.expenses > 0) ordinarySpent / elapsed * length + oneOffs.sumOf { it.amount } else null

        val merchants = closedExpenses.plus(currentExpenses)
            .groupBy { groupKey(it) }
            .map { (_, list) -> MerchantSpend(displayName(list), list.sumOf { -it.amount }, list.size) }
            .sortedByDescending { it.total }
            .take(6)

        val withData = cycles.filter { it.hasData && !it.isCurrent && it.income > 0 }
        val report = FinancialReport(
            cycles = cycles,
            monthsAnalyzed = n,
            avgIncome = avgIncome,
            avgExpenses = avgExpenses,
            avgSaved = avgSaved,
            savingsRate = savingsRate,
            incomeVariability = incomeVariability,
            expenseTrend = expenseTrend,
            fixedMonthly = fixedMonthly,
            variableMonthly = variableMonthly,
            split = split,
            ratios = ratios,
            categories = categories,
            topMerchants = merchants,
            recurring = recurring,
            projection = projection,
            oneOffs = oneOffs,
            bestCycle = withData.maxByOrNull { it.net },
            worstCycle = withData.minByOrNull { it.net },
            tips = emptyList(),
            diagnosis = Diagnosis(0, "", ""),
        )
        return report.copy(
            tips = buildTips(report, closedExpenses, n),
            diagnosis = diagnose(report),
        )
    }

    /** Stesso esercente in almeno 3 dei cicli recenti, con importo quasi uguale e una volta al mese. */
    private fun findRecurring(recentCycles: List<List<Transaction>>): List<RecurringExpense> {
        if (recentCycles.size < 3) return emptyList()
        val minMonths = maxOf(3, (recentCycles.size + 1) / 2)
        val occurrences = recentCycles.flatMapIndexed { i, list ->
            list.filter { it.amount < 0 && !Categories.isExcluded(it.category) && it.category != "Contanti" }
                .map { Triple(i, groupKey(it), it) }
        }

        return occurrences.groupBy { it.second }.mapNotNull { (_, items) ->
            val months = items.map { it.first }.distinct().size
            if (months < minMonths || items.size > months * 1.5) return@mapNotNull null
            val amounts = items.map { -it.third.amount }.sorted()
            val median = amounts[amounts.size / 2]
            if (median <= 0 || (amounts.last() - amounts.first()) / median > 0.3) return@mapNotNull null
            val txs = items.map { it.third }
            RecurringExpense(displayName(txs), txs.groupingBy { it.category }.eachCount().maxBy { it.value }.key, median, months)
        }.sortedByDescending { it.monthly }
    }

    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

    /** Parole di servizio delle descrizioni bancarie, che non dicono chi è l'esercente. */
    private val serviceWords = setOf(
        "effettuato", "il", "alle", "ore", "mediante", "la", "carta", "presso", "xxxx", "cod", "disp", "nome",
        "notprovided", "n", "abi", "pagamento", "pos", "addebito", "sdd", "a", "favore", "di", "del", "per", "da", "in",
        "su", "con", "e", "voi", "disposto", "srl", "spa", "s", "p", "it", "ref", "rif", "id", "num", "tramite", "op", "operazione", "cardless", "com", "www", "net", "org",
    )

    /**
     * Nome leggibile dalla descrizione della banca: via codici, date e parole di servizio.
     * "Effettuato il 27/05/2026 alle 10:11 mediante la carta XXXX presso ESSELUNGA MILANO" → "Esselunga Milano".
     * Vuoto se non resta nulla di significativo.
     */
    fun prettyName(description: String): String =
        description.lowercase()
            .split(Regex("""[\s/.,;:()\-*']+"""))
            .filter { w -> w.length > 1 && w.none { it.isDigit() } && w !in serviceWords }
            .distinct()
            .take(4)
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    /** Chiave per raggruppare lo stesso esercente; senza descrizione utile si raggruppa per categoria. */
    internal fun groupKey(t: Transaction) = prettyName(t.description).ifBlank { "#" + t.category }

    /** Nome di una singola spesa, es. "Casa del 1 dic" se la descrizione è solo un codice. */
    private fun readableName(t: Transaction): String =
        prettyName(t.description).ifBlank { "${t.category} del ${t.parsedDate?.format(dayMonth) ?: ""}".trim() }

    /** Nome di un gruppo di movimenti, es. "Bonifici senza descrizione (Casa)". */
    internal fun displayName(list: List<Transaction>): String {
        val pretty = list.map { prettyName(it.description) }.filter { it.isNotBlank() }
        if (pretty.isEmpty()) return "Bonifici senza descrizione (${list.first().category})"
        return pretty.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    private fun setAsideAdvice(total: Double) =
        "Per spese grandi e prevedibili conviene accantonare una quota ogni mese (${euro(total / 12)} al mese per un anno) invece di assorbirle tutte insieme."

    /**
     * Consigli per la scheda "Questo ciclo". Lì c'è già il Ritmo di spesa: "sta correndo" si mostra solo se anche il ritmo è
     * più veloce del solito (la proiezione lineare conta l'affitto di inizio ciclo e può dire il contrario).
     * E c'è già la card delle spese straordinarie: del consiglio resta solo la parte sull'accantonamento.
     */
    fun currentCycleTips(r: FinancialReport, pace: CyclePace?): List<SavingTip> =
        r.tips.filter { it.aboutCurrentCycle }
            .filterNot { it.id == SavingTip.ID_PROJECTION && pace != null && pace.verdict != PaceVerdict.FASTER }
            .map { tip ->
                if (tip.id == SavingTip.ID_ONE_OFFS) {
                    tip.copy(title = "Accantona per le spese grandi", body = setAsideAdvice(r.oneOffs.sumOf { it.amount }))
                } else tip
            }

    private fun buildTips(r: FinancialReport, closedExpenses: List<Transaction>, n: Int): List<SavingTip> {
        if (n == 0) return emptyList()
        val tips = mutableListOf<SavingTip>()
        val eur = ::euro

        // 1. Bilancio in rosso
        if (r.savingsRate != null && r.savingsRate < 0) {
            val biggest = r.categories.filter { it.average > 0 }.take(2).joinToString(" e ") { it.name }
            tips += SavingTip(
                TipLevel.WARNING, "Spendi più di quanto entra",
                "In media escono ${eur(r.avgExpenses - r.avgIncome)} al mese in più delle entrate. Le voci più pesanti sono $biggest: è da lì che conviene partire.",
            )
        }

        // 2. Spese straordinarie del ciclo: vanno lette a parte
        if (r.oneOffs.isNotEmpty()) {
            val total = r.oneOffs.sumOf { it.amount }
            val list = r.oneOffs.take(3).joinToString(", ") { "${it.name} (${eur(it.amount)})" }
            tips += SavingTip(
                TipLevel.WARNING, "Spese straordinarie nel ciclo",
                "Questo ciclo include ${eur(total)} di uscite fuori dall'ordinario: $list. " + setAsideAdvice(total),
                aboutCurrentCycle = true,
                id = SavingTip.ID_ONE_OFFS,
            )
        }

        // 3. Ciclo attuale fuori media (senza le spese straordinarie)
        val oneOffTotal = r.oneOffs.sumOf { it.amount }
        r.projection?.let { proj ->
            val ordinary = proj - oneOffTotal
            if (r.avgExpenses > 0 && ordinary > r.avgExpenses * 1.15) {
                tips += SavingTip(
                    TipLevel.WARNING, "Questo ciclo sta correndo",
                    "Al ritmo attuale le spese ordinarie arriveranno a circa ${eur(ordinary)}, ${eur(ordinary - r.avgExpenses)} sopra la tua media mensile." +
                        (if (oneOffTotal > 0) " A queste si aggiungono le spese straordinarie." else ""),
                    aboutCurrentCycle = true,
                    id = SavingTip.ID_PROJECTION,
                )
            }
        }
        r.categories.filter { it.average > 0 && it.currentOrdinary > it.average * 1.25 && it.currentOrdinary - it.average > 30 }
            .take(2).forEach { c ->
                tips += SavingTip(
                    TipLevel.WARNING, "${c.name} sopra la media",
                    "In questo ciclo hai già speso ${eur(c.currentOrdinary)} in ${c.name}, contro una media di ${eur(c.average)} al mese (" +
                        (if (c.currentOrdinary > c.average * 3) "${(c.currentOrdinary / c.average).roundToInt()} volte tanto" else "+${c.deltaPercent}%") + ").",
                    aboutCurrentCycle = true,
                )
            }

        // 3. Rate troppo pesanti
        r.ratios.firstOrNull { it.label == "Rate sul reddito" && !it.isHealthy }?.let {
            tips += SavingTip(
                TipLevel.WARNING, "Rate impegnative",
                "Le rate assorbono il ${pct(it.value)} delle entrate. Valuta di rinegoziare o di estinguere prima i finanziamenti con il tasso più alto.",
            )
        }

        // 4. Spese voluttuarie: la leva principale
        val discretionary = r.categories.filter { it.name in DISCRETIONARY_CATEGORIES && it.average > 20 }.maxByOrNull { it.average }
        discretionary?.let { c ->
            tips += SavingTip(
                TipLevel.SUGGESTION, "Taglia il 20% su ${c.name}",
                "Spendi in media ${eur(c.average)} al mese in ${c.name}. Ridurla di un quinto (es. un'uscita in meno a settimana) vale ${eur(c.average * 0.2 * 12)} l'anno.",
                yearlySaving = c.average * 0.2 * 12,
            )
        }

        // 5. Abbonamenti e spese ricorrenti
        val subscriptions = r.recurring.filter { it.monthly < 60 && it.category !in setOf("Affitto", "Rate e prestiti", "Bollette") }
        if (subscriptions.size >= 2) {
            val total = subscriptions.sumOf { it.monthly }
            tips += SavingTip(
                TipLevel.SUGGESTION, "Rivedi gli abbonamenti",
                "Hai ${subscriptions.size} pagamenti ricorrenti per ${eur(total)} al mese (${eur(total * 12)} l'anno): ${subscriptions.take(4).joinToString(", ") { it.name }}. Disdirne anche solo uno fa la differenza.",
                yearlySaving = subscriptions.minOf { it.monthly } * 12,
            )
        }

        // 6. Piccole spese
        val small = closedExpenses.filter { -it.amount <= SMALL_EXPENSE && it.category != "Tasse e commissioni" }
        val smallMonthly = small.sumOf { -it.amount } / n
        val smallCount = small.size.toDouble() / n
        if (smallMonthly > 40 && smallCount >= 8) {
            tips += SavingTip(
                TipLevel.SUGGESTION, "Le piccole spese pesano",
                "Fai in media ${smallCount.roundToInt()} acquisti sotto i 10 € al mese, per ${eur(smallMonthly)}. Dimezzarli vale ${eur(smallMonthly / 2 * 12)} l'anno.",
                yearlySaving = smallMonthly / 2 * 12,
            )
        }

        // 7. Commissioni bancarie
        val fees = r.categories.firstOrNull { it.name == "Tasse e commissioni" }?.average ?: 0.0
        if (fees * 12 > 30) {
            tips += SavingTip(
                TipLevel.SUGGESTION, "Commissioni bancarie",
                "Paghi circa ${eur(fees * 12)} l'anno tra canoni e commissioni. Confronta il tuo conto con quelli a canone zero e preleva solo dagli sportelli della tua banca.",
                yearlySaving = fees * 12 * 0.5,
            )
        }

        // 8. Contanti
        val cash = r.categories.firstOrNull { it.name == "Contanti" }
        if (cash != null && cash.share > 0.15) {
            tips += SavingTip(
                TipLevel.SUGGESTION, "Troppi contanti",
                "I prelievi sono il ${pct(cash.share)} delle uscite: sono spese che non vedi. Paga con carta o registra a mano le spese in contanti.",
            )
        }

        // 9. Risparmio automatico e fondo di emergenza
        if (r.savingsRate != null && r.savingsRate > 0 && r.avgSaved < r.avgIncome * 0.05) {
            val net = r.avgIncome - r.avgExpenses
            val target = r.avgIncome * 0.10
            tips += if (net >= target) SavingTip(
                TipLevel.SUGGESTION, "Paga prima te stesso",
                "Ti restano in media ${eur(net)} al mese. Imposta un bonifico automatico di ${eur(target)} verso un conto di risparmio il giorno dello stipendio: quello che non vedi, non lo spendi.",
                yearlySaving = target * 12,
            ) else SavingTip(
                TipLevel.SUGGESTION, "Paga prima te stesso",
                "Oggi ti restano in media ${eur(net)} al mese. Per arrivare al 10% delle entrate (${eur(target)}) servono ${eur(target - net)} di tagli: parti dai consigli qui sopra, poi automatizza un bonifico verso i risparmi il giorno dello stipendio.",
            )
        }
        val essentials = r.fixedMonthly + (r.categories.firstOrNull { it.name == "Spesa" }?.average ?: 0.0)
        if (essentials > 0) {
            tips += SavingTip(
                TipLevel.SUGGESTION, "Fondo di emergenza",
                "Per coprire 3–6 mesi di spese essenziali ti servono tra ${eur(essentials * 3)} e ${eur(essentials * 6)}. Costruiscilo prima di investire.",
            )
        }

        // 10. Quello che va bene
        if (r.savingsRate != null && r.savingsRate >= 0.20) {
            tips += SavingTip(TipLevel.POSITIVE, "Ottimo tasso di risparmio", "Metti da parte il ${pct(r.savingsRate)} delle entrate: sopra l'obiettivo del 20%. Valuta di investire l'eccedenza oltre il fondo di emergenza.")
        }
        if (r.expenseTrend != null && r.expenseTrend < -0.10) {
            tips += SavingTip(TipLevel.POSITIVE, "Spese in calo", "Negli ultimi 3 mesi hai speso il ${pct(-r.expenseTrend)} in meno rispetto ai 3 precedenti.")
        }

        return tips.sortedWith(compareBy<SavingTip> { it.level.ordinal }.thenByDescending { it.yearlySaving ?: 0.0 })
    }

    private fun diagnose(r: FinancialReport): Diagnosis {
        if (r.monthsAnalyzed == 0) {
            return Diagnosis(0, "Dati insufficienti", "Importa almeno un mese di movimenti per avere un'analisi del bilancio.")
        }
        var score = 100
        val sr = r.savingsRate
        when {
            // il tasso di risparmio è l'indicatore più importante
            sr == null -> score -= 30
            sr < 0 -> score -= 50
            sr < 0.05 -> score -= 40
            sr < 0.10 -> score -= 25
            sr < 0.20 -> score -= 10
        }
        r.ratios.filterNot { it.isHealthy }.forEach { if (it.label != "Tasso di risparmio") score -= 10 }
        if ((r.incomeVariability ?: 0.0) > 0.35) score -= 5
        if ((r.expenseTrend ?: 0.0) > 0.15) score -= 10
        score = score.coerceIn(0, 100)

        val verdict = when {
            score >= 85 -> "Bilancio solido"
            score >= 65 -> "Buono, con margini di miglioramento"
            score >= 45 -> "Da tenere d'occhio"
            else -> "Bilancio in tensione"
        }
        val summary = buildString {
            if (r.fixedMonthly > 0 && r.avgExpenses > 0) append("I costi fissi sono il ${pct(r.fixedMonthly / r.avgExpenses)} delle uscite. ")
            r.expenseTrend?.let {
                when {
                    it > 0.05 -> append("Le spese sono in aumento (+${pct(it)} nell'ultimo trimestre).")
                    it < -0.05 -> append("Le spese sono in calo (−${pct(-it)} nell'ultimo trimestre).")
                    else -> append("Le spese sono stabili.")
                }
            }
        }.trim()
        return Diagnosis(score, verdict, summary)
    }

    /** Testo del report di un ciclo, da condividere. */
    fun reportText(r: FinancialReport, cycle: CycleSummary): String {
        val fmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)
        return buildString {
            appendLine("Report Finanze Smart")
            appendLine("Periodo: ${cycle.start.format(fmt)} – ${cycle.end.format(fmt)}")
            appendLine()
            appendLine("Entrate: ${euro(cycle.income)}")
            appendLine("Uscite: ${euro(cycle.expenses)}")
            appendLine("Saldo: ${if (cycle.net < 0) "−" else "+"}${euro(cycle.net)}")
            if (cycle.saved > 0.005) appendLine("Messi da parte: ${euro(cycle.saved)}")
            if (r.avgExpenses > 0) {
                val delta = (cycle.expenses - r.avgExpenses) / r.avgExpenses
                appendLine("Uscite rispetto alla media: ${if (delta >= 0) "+" else "−"}${pct(abs(delta))}")
            }
            if (cycle.isCurrent) {
                val top = r.categories.filter { it.current > 0 }.sortedByDescending { it.current }.take(5)
                if (top.isNotEmpty()) {
                    appendLine()
                    appendLine("Dove sono andati i soldi:")
                    top.forEach { appendLine("• ${it.name}: ${euro(it.current)}") }
                }
            }
            appendLine()
            appendLine("Diagnosi: ${r.diagnosis.verdict} (${r.diagnosis.score}/100)")
            if (r.diagnosis.summary.isNotBlank()) appendLine(r.diagnosis.summary)
            val tips = r.tips.filter { it.level != TipLevel.POSITIVE }.take(3)
            if (tips.isNotEmpty()) {
                appendLine()
                appendLine("Consigli:")
                tips.forEach { appendLine("• ${it.title}: ${it.body}") }
            }
        }.trim()
    }

    private inline fun <T> List<T>.averageOrZero(selector: (T) -> Double) = if (isEmpty()) 0.0 else sumOf(selector) / size

    private val euroFormat = java.text.NumberFormat.getCurrencyInstance(Locale.ITALY).apply {
        currency = java.util.Currency.getInstance("EUR")
        maximumFractionDigits = 0
    }

    /** Importo arrotondato all'euro: "1.235 €". */
    fun euro(value: Double): String = euroFormat.format(abs(value))

    fun pct(value: Double): String = "${(value * 100).roundToInt()}%"
}
