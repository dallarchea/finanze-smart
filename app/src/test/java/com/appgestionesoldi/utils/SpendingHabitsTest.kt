package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SpendingHabitsTest {
    private val today = LocalDate.of(2026, 12, 5)

    private fun tx(daysAgo: Long, amount: Double, desc: String, cat: String = "Ristoranti") =
        today.minusDays(daysAgo).let { Transaction(date = it.toString(), amount = amount, description = desc, category = cat, parsedDate = it) }

    @Test
    fun `esercente abituale con almeno tre pagamenti recenti`() {
        val bar = listOf(tx(2, -1.5, "BAR CENTRALE"), tx(9, -1.2, "Bar Centrale"), tx(30, -3.0, "PAGAMENTO POS BAR CENTRALE FOLLINA"))
        assertTrue(SpendingHabits.isHabitual("Bar Centrale", bar, today))
        // solo due pagamenti, o troppo vecchi: non è abituale
        assertFalse(SpendingHabits.isHabitual("Bar Centrale", bar.take(2), today))
        assertFalse(SpendingHabits.isHabitual("Bar Centrale", bar.map { it.copy(parsedDate = it.parsedDate!!.minusDays(200)) }, today))
        // le entrate non contano
        assertFalse(SpendingHabits.isHabitual("Bar Centrale", bar.map { it.copy(amount = -it.amount) }, today))
    }

    @Test
    fun `spesa molto piu alta del solito per lo stesso esercente`() {
        val bar = listOf(tx(2, -1.5, "BAR CENTRALE"), tx(9, -1.2, "BAR CENTRALE"), tx(30, -2.0, "BAR CENTRALE"))
        assertNotNull(SpendingHabits.unusualReason("BAR CENTRALE", "Ristoranti", -45.0, bar, today))
        assertNull(SpendingHabits.unusualReason("BAR CENTRALE", "Ristoranti", -2.5, bar, today))
    }

    @Test
    fun `spesa molto piu alta del solito per la categoria`() {
        val spesa = (1..10L).map { tx(it * 5, -30.0 - it, "Supermercato $it", "Spesa") }
        assertNotNull(SpendingHabits.unusualReason("Negozio nuovo", "Spesa", -150.0, spesa, today))
        assertNull(SpendingHabits.unusualReason("Negozio nuovo", "Spesa", -45.0, spesa, today))
        // poca storia: nessun giudizio
        assertNull(SpendingHabits.unusualReason("Negozio nuovo", "Spesa", -150.0, spesa.take(4), today))
        // giroconti e risparmi non sono spese
        assertNull(SpendingHabits.unusualReason("Conto", Categories.SAVINGS, -500.0, spesa, today))
    }
}
