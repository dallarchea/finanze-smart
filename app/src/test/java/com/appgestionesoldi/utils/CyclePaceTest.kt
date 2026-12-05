package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import com.appgestionesoldi.data.FinanceCycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CyclePaceTest {
    private val cycle = FinanceCycle(salaryDay = 27)
    private val today = LocalDate.of(2026, 12, 3) // giorno 7 del ciclo 27 nov - 26 dic

    private fun tx(date: LocalDate, amount: Double) =
        Transaction(date = date.toString(), amount = amount, description = "Spesa", category = "Spesa", parsedDate = date)

    /** Cicli chiusi con -100 al giorno 2 e -300 al giorno 20 del ciclo. */
    private fun history(starts: List<LocalDate>): List<Transaction> =
        starts.flatMap { listOf(tx(it.plusDays(1), -100.0), tx(it.plusDays(19), -300.0)) }

    private val threeClosed = listOf(LocalDate.of(2026, 8, 27), LocalDate.of(2026, 9, 27), LocalDate.of(2026, 10, 27))
    private val currentStart = LocalDate.of(2026, 11, 27)

    @Test
    fun `piu veloce del solito`() {
        val txs = history(threeClosed) + tx(currentStart.plusDays(2), -250.0)
        val pace = CyclePaceCalculator.compute(txs, cycle, today)
        assertNotNull(pace)
        assertEquals(7, pace!!.dayOfCycle)
        assertEquals(100.0, pace.usualSoFar, 0.01)
        assertEquals(250.0, pace.spentSoFar, 0.01)
        assertEquals(PaceVerdict.FASTER, pace.verdict)
    }

    @Test
    fun `in linea`() {
        val txs = history(threeClosed) + tx(currentStart.plusDays(2), -120.0)
        assertEquals(PaceVerdict.IN_LINE, CyclePaceCalculator.compute(txs, cycle, today)!!.verdict)
    }

    @Test
    fun `piu lento`() {
        val pace = CyclePaceCalculator.compute(history(threeClosed), cycle, today)!!
        assertEquals(0.0, pace.spentSoFar, 0.01)
        assertEquals(PaceVerdict.SLOWER, pace.verdict)
    }

    @Test
    fun `le spese straordinarie non contano`() {
        val txs = history(threeClosed) + tx(currentStart.plusDays(2), -120.0) + tx(currentStart.plusDays(3), -900.0)
        assertEquals(120.0, CyclePaceCalculator.compute(txs, cycle, today)!!.spentSoFar, 0.01)
    }

    @Test
    fun `servono tre cicli chiusi`() {
        val txs = history(threeClosed.takeLast(2)) + tx(currentStart.plusDays(2), -120.0)
        assertNull(CyclePaceCalculator.compute(txs, cycle, today))
    }

    @Test
    fun `la soglia delle spese straordinarie puo essere quella del report`() {
        val txs = history(threeClosed) + tx(currentStart.plusDays(2), -900.0)
        // di suo la soglia e 500: -900 e straordinaria
        assertEquals(0.0, CyclePaceCalculator.compute(txs, cycle, today)!!.spentSoFar, 0.01)
        // con la soglia del report (piu alta) la stessa spesa e ordinaria
        val pace = CyclePaceCalculator.compute(txs, cycle, today, oneOffThreshold = 1000.0)!!
        assertEquals(900.0, pace.spentSoFar, 0.01)
        assertEquals(PaceVerdict.FASTER, pace.verdict)
    }

    @Test
    fun `un affitto ricorrente sopra soglia conta come spesa ordinaria`() {
        fun rent(d: LocalDate) =
            Transaction(date = d.toString(), amount = -780.0, description = "Affitto", category = "Affitto", parsedDate = d)
        val txs = history(threeClosed) + threeClosed.map { rent(it.plusDays(1)) } +
            rent(currentStart.plusDays(1)) + tx(currentStart.plusDays(2), -120.0)
        val pace = CyclePaceCalculator.compute(txs, cycle, today)!!
        assertEquals(100.0 + 780.0, pace.usualSoFar, 0.01)
        assertEquals(120.0 + 780.0, pace.spentSoFar, 0.01)
        assertEquals(PaceVerdict.IN_LINE, pace.verdict)
    }

    @Test
    fun `stipendio il 31 con oggi a inizio marzo`() {
        val c = FinanceCycle(salaryDay = 31)
        val day = LocalDate.of(2026, 3, 2) // ciclo che parte il 28 febbraio
        val starts = listOf(LocalDate.of(2025, 11, 30), LocalDate.of(2025, 12, 31), LocalDate.of(2026, 1, 31))
        val pace = CyclePaceCalculator.compute(history(starts) + tx(LocalDate.of(2026, 2, 28), -50.0), c, day)!!
        assertEquals(3, pace.dayOfCycle)
        assertEquals(100.0, pace.usualSoFar, 0.01)
        assertEquals(50.0, pace.spentSoFar, 0.01)
    }

    @Test
    fun `ciclo attuale piu lungo dei precedenti`() {
        val c = FinanceCycle(salaryDay = 28)
        val day = LocalDate.of(2026, 1, 27) // giorno 31 del ciclo 28 dic - 27 gen; il precedente dura 30 giorni
        val starts = listOf(LocalDate.of(2025, 9, 28), LocalDate.of(2025, 10, 28), LocalDate.of(2025, 11, 28))
        val pace = CyclePaceCalculator.compute(history(starts), c, day)!!
        assertEquals(31, pace.dayOfCycle)
        assertEquals(400.0, pace.usualSoFar, 0.01)
    }
}
