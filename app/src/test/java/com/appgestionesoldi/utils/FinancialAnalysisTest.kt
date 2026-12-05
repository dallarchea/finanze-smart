package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FinancialAnalysisTest {
    private val cycle = FinanceCycle(salaryDay = 27)
    private val today = LocalDate.of(2026, 12, 3) // ciclo attuale: 27 nov – 26 dic

    private fun tx(date: LocalDate, amount: Double, description: String, category: String) =
        Transaction(date = date.toString(), amount = amount, description = description, category = category, parsedDate = date)

    /** Cinque mesi "normali" (giu–ott) e un ciclo attuale con troppi ristoranti. */
    private fun sample(): List<Transaction> {
        val list = mutableListOf<Transaction>()
        for (month in 6..10) {
            val d = LocalDate.of(2026, month, 28)
            list += tx(d, 2000.0, "Accredito stipendio ACME", Categories.INCOME)
            list += tx(d.plusDays(1), -700.0, "Affitto appartamento", "Affitto")
            list += tx(d.plusDays(2), -300.0, "Esselunga", "Spesa")
            list += tx(d.plusDays(3), -200.0, "Pizzeria Da Mario", "Ristoranti")
            list += tx(d.plusDays(4), -12.99, "Netflix", "Abbonamenti")
            list += tx(d.plusDays(5), -10.99, "Spotify", "Abbonamenti")
            list += tx(d.plusDays(6), -150.0, "Trasferimento salvadanaio", Categories.SAVINGS)
        }
        val now = LocalDate.of(2026, 11, 28)
        list += tx(now, 2000.0, "Accredito stipendio ACME", Categories.INCOME)
        list += tx(now.plusDays(1), -450.0, "Ristorante stellato", "Ristoranti")
        return list
    }

    @Test
    fun `medie e tasso di risparmio sui cicli chiusi`() {
        val r = FinancialAnalysis.analyze(sample(), cycle, today = today)
        assertEquals(5, r.monthsAnalyzed)
        assertEquals(2000.0, r.avgIncome, 0.01)
        assertEquals(1223.98, r.avgExpenses, 0.01) // i risparmi non sono spese
        assertEquals(150.0, r.avgSaved, 0.01)
        assertEquals((2000 - 1223.98) / 2000, r.savingsRate!!, 0.001)
        assertTrue(r.current!!.isCurrent)
        assertEquals(450.0, r.current!!.expenses, 0.01)
    }

    @Test
    fun `riconosce le spese ricorrenti`() {
        val r = FinancialAnalysis.analyze(sample(), cycle, today = today)
        val names = r.recurring.map { it.name }
        assertTrue("Netflix" in names)
        assertTrue("Spotify" in names)
        assertTrue("Affitto Appartamento" in names)
        assertEquals(12.99, r.recurring.first { it.name == "Netflix" }.monthly, 0.001)
    }

    @Test
    fun `segnala la categoria fuori media e propone i tagli`() {
        val r = FinancialAnalysis.analyze(sample(), cycle, today = today)
        val titles = r.tips.map { it.title }
        assertTrue(titles.any { it == "Ristoranti sopra la media" })
        assertTrue(titles.any { it == "Taglia il 20% su Ristoranti" })
        assertTrue(titles.any { it == "Rivedi gli abbonamenti" })
        // gli avvisi vengono prima dei suggerimenti
        assertEquals(TipLevel.WARNING, r.tips.first().level)
        val ristoranti = r.categories.first { it.name == "Ristoranti" }
        assertEquals(125, ristoranti.deltaPercent)
    }

    @Test
    fun `indici di bilancio`() {
        val r = FinancialAnalysis.analyze(sample(), cycle, today = today)
        val casa = r.ratios.first { it.label == "Casa sul reddito" }
        assertEquals(0.35, casa.value, 0.001)
        assertTrue(casa.isHealthy)
        assertNotNull(r.split)
        assertTrue(r.diagnosis.score in 60..100)
    }

    @Test
    fun `una spesa straordinaria non falsa previsione e confronti`() {
        val list = sample().filterNot { it.category == "Ristoranti" && it.parsedDate!!.month.value == 11 } +
            tx(LocalDate.of(2026, 12, 1), -9000.0, "Lavori ristrutturazione", "Casa")
        val r = FinancialAnalysis.analyze(list, cycle, today = today)
        assertEquals(1, r.oneOffs.size)
        assertEquals(9000.0, r.oneOffs.first().amount, 0.01)
        val titles = r.tips.map { it.title }
        assertTrue("Spese straordinarie nel ciclo" in titles)
        assertTrue(titles.none { it == "Casa sopra la media" || it == "Questo ciclo sta correndo" })
        // la previsione conta la spesa una volta sola, senza proiettarla su tutto il ciclo
        assertEquals(9000.0, r.projection!!, 0.01)
    }

    @Test
    fun `categoria con sola spesa straordinaria`() {
        val list = sample() + tx(LocalDate.of(2026, 12, 1), -9000.0, "Fattura impresa", "Casa")
        val r = FinancialAnalysis.analyze(list, cycle, today = today)
        val casa = r.categories.first { it.name == "Casa" }
        assertTrue(casa.isOnlyExtraordinary)
        assertNull(casa.deltaPercent)
        assertTrue(!r.categories.first { it.name == "Ristoranti" }.isOnlyExtraordinary)
    }

    @Test
    fun `un affitto ricorrente sopra soglia non e straordinario`() {
        val list = mutableListOf<Transaction>()
        for (month in 6..10) {
            val d = LocalDate.of(2026, month, 28)
            list += tx(d, 2000.0, "Accredito stipendio ACME", Categories.INCOME)
            list += tx(d.plusDays(1), -780.0, "Affitto appartamento", "Affitto")
            list += tx(d.plusDays(2), -200.0, "Esselunga", "Spesa")
        }
        list += tx(LocalDate.of(2026, 11, 29), -780.0, "Affitto appartamento", "Affitto")
        // spesa media ~980 -> soglia 500; 780 e sopra soglia ma e l'affitto di ogni mese
        val r = FinancialAnalysis.analyze(list, cycle, today = today)
        assertTrue(r.oneOffs.isEmpty())
        assertTrue(!r.categories.first { it.name == "Affitto" }.isOnlyExtraordinary)
    }

    @Test
    fun `consigli del ciclo marcati`() {
        val r = FinancialAnalysis.analyze(sample(), cycle, today = today)
        assertTrue(r.tips.first { it.title == "Ristoranti sopra la media" }.aboutCurrentCycle)
        r.tips.filter { it.title == "Spese in calo" || it.title == "Ottimo tasso di risparmio" }
            .forEach { assertTrue(!it.aboutCurrentCycle) }
    }

    @Test
    fun `nomi leggibili dalle descrizioni della banca`() {
        assertEquals("Esselunga Milano", FinancialAnalysis.prettyName("Effettuato il 27/05/2026 alle 10:11 mediante la carta XXXX presso ESSELUNGA MILANO"))
        assertEquals("Paypal Europe", FinancialAnalysis.prettyName("COD. DISP. 0125121142999888 NOME PayPal Europe"))
        assertEquals("", FinancialAnalysis.prettyName("0125121710322189 NOTPROVIDED 03069180524"))
        assertEquals("Mutuo Quota Capitale", FinancialAnalysis.prettyName("Mutuo 08/11814075 Quota Capitale 25022026"))
    }

    @Test
    fun `senza dati non inventa nulla`() {
        val r = FinancialAnalysis.analyze(emptyList(), cycle, today = today)
        assertEquals(0, r.monthsAnalyzed)
        assertNull(r.savingsRate)
        assertTrue(r.tips.isEmpty())
        assertEquals("Dati insufficienti", r.diagnosis.verdict)
    }

    @Test
    fun `spendere piu delle entrate e un avviso`() {
        val list = (6..10).flatMap { m ->
            val d = LocalDate.of(2026, m, 28)
            listOf(tx(d, 1000.0, "Stipendio", Categories.INCOME), tx(d.plusDays(1), -1300.0, "Shopping center", "Shopping"))
        }
        val r = FinancialAnalysis.analyze(list, cycle, today = today)
        assertEquals("Spendi più di quanto entra", r.tips.first().title)
        assertTrue(r.diagnosis.score < 60)
    }

    /** Affitto a inizio ciclo: la proiezione lineare "corre", anche se il ritmo e nella norma. */
    private fun withRentAtCycleStart(): FinancialReport =
        FinancialAnalysis.analyze(sample() + tx(LocalDate.of(2026, 11, 28), -700.0, "Affitto appartamento", "Affitto"), cycle, today = today)

    private fun pace(verdict: PaceVerdict) = CyclePace(7, 100.0, 100.0, verdict)

    @Test
    fun `il consiglio sta correndo si vede solo se il ritmo e piu veloce`() {
        val r = withRentAtCycleStart()
        assertTrue(r.tips.any { it.id == SavingTip.ID_PROJECTION })
        fun ids(p: CyclePace?) = FinancialAnalysis.currentCycleTips(r, p).map { it.id }
        assertTrue(SavingTip.ID_PROJECTION in ids(null))
        assertTrue(SavingTip.ID_PROJECTION in ids(pace(PaceVerdict.FASTER)))
        assertTrue(SavingTip.ID_PROJECTION !in ids(pace(PaceVerdict.IN_LINE)))
        assertTrue(SavingTip.ID_PROJECTION !in ids(pace(PaceVerdict.SLOWER)))
    }

    @Test
    fun `le spese straordinarie nella scheda del ciclo restano solo come accantonamento`() {
        val r = FinancialAnalysis.analyze(sample() + tx(LocalDate.of(2026, 12, 1), -9000.0, "Lavori ristrutturazione", "Casa"), cycle, today = today)
        val full = r.tips.first { it.id == SavingTip.ID_ONE_OFFS }
        val tab = FinancialAnalysis.currentCycleTips(r, null).first { it.id == SavingTip.ID_ONE_OFFS }
        assertTrue(full.body.contains("Lavori"))
        assertTrue(!tab.body.contains("Lavori"))
        assertTrue(tab.body.contains("accantonare"))
    }

    @Test
    fun `dodici cicli chiusi con tredici cicli analizzati`() {
        val list = (1..12).map { back ->
            tx(cycle.getPeriodStart(-back, today).plusDays(1), 1000.0, "Stipendio", Categories.INCOME)
        }
        val r = FinancialAnalysis.analyze(list, cycle, cyclesBack = 13, today = today)
        assertEquals(12, r.monthsAnalyzed)
        assertEquals(12, r.cycles.count { !it.isCurrent })
    }
}
