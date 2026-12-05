package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProvisionalReconcilerTest {
    private fun prov(amount: Double, day: Int, month: Int, desc: String, shared: Double = 0.0) = Transaction(
        id = day * 100 + month,
        date = "%02d/%02d/2026".format(day, month), amount = amount, description = desc, category = "Spesa",
        parsedDate = LocalDate.of(2026, month, day), source = Transaction.SOURCE_PROVISIONAL, sharedAmount = shared,
    )

    private fun row(amount: Double, day: Int, month: Int, desc: String, pending: Boolean = false) = ImportedRow(
        date = "%02d/%02d/2026".format(day, month), amount = amount, description = desc, bankCategory = null, pending = pending,
    )

    @Test
    fun `conferma con stesso importo entro 5 giorni`() {
        val p = prov(-4.5, 1, 12, "Torrefazione")
        val r = row(-4.5, 3, 12, "Torrefazione srl")
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(r))
        assertEquals(listOf(p to r), res.confirmed)
        assertTrue(res.removed.isEmpty())
        assertTrue(res.remainingRows.isEmpty())
    }

    @Test
    fun `preautorizzazione annullata`() {
        val p = prov(-100.0, 1, 11, "Q8")
        val a = row(-45.0, 2, 11, "Q8")
        val b = row(-20.0, 12, 11, "Bar")
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(a, b))
        assertTrue(res.confirmed.isEmpty())
        assertEquals(listOf(p), res.removed)
        assertEquals(listOf(a, b), res.remainingRows)
    }

    @Test
    fun `file troppo vecchio non decide`() {
        val p = prov(-4.5, 1, 12, "Torrefazione")
        val rows = listOf(row(-9.0, 2, 12, "Bar"), row(-3.0, 4, 12, "Edicola"))
        val res = ProvisionalReconciler.reconcile(listOf(p), rows)
        assertTrue(res.confirmed.isEmpty())
        assertTrue(res.removed.isEmpty())
        assertEquals(rows, res.remainingRows)
    }

    @Test
    fun `riga ancora in attesa non conferma`() {
        val p = prov(-4.5, 1, 12, "Torrefazione")
        val r = row(-4.5, 1, 12, "Torrefazione", pending = true)
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(r))
        assertTrue(res.confirmed.isEmpty())
        assertTrue(res.removed.isEmpty())
        assertEquals(listOf(r), res.remainingRows)
    }

    @Test
    fun `due candidati vince la data piu vicina`() {
        val p = prov(-10.0, 1, 12, "Bar")
        val far = row(-10.0, 5, 12, "Bar")
        val near = row(-10.0, 2, 12, "Bar")
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(far, near))
        assertEquals(listOf(p to near), res.confirmed)
        assertEquals(listOf(far), res.remainingRows)
    }

    @Test
    fun `a parita di data vince la descrizione piu simile`() {
        val p = prov(-10.0, 1, 12, "Torrefazione Rossi")
        val other = row(-10.0, 2, 12, "Farmacia Centrale")
        val same = row(-10.0, 2, 12, "TORREFAZIONE ROSSI 123")
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(other, same))
        assertEquals(listOf(p to same), res.confirmed)
        assertEquals(listOf(other), res.remainingRows)
    }

    @Test
    fun `una riga non conferma due provvisori`() {
        val p1 = prov(-10.0, 1, 12, "Bar")
        val p2 = prov(-10.0, 2, 12, "Bar")
        val r = row(-10.0, 3, 12, "Bar")
        val res = ProvisionalReconciler.reconcile(listOf(p1, p2), listOf(r))
        assertEquals(1, res.confirmed.size)
        assertTrue(res.removed.isEmpty())
        assertTrue(res.remainingRows.isEmpty())
    }

    @Test
    fun `spesa divisa si confronta con il totale pagato`() {
        val p = prov(-6.0, 1, 12, "Pizza", shared = 4.0)
        val r = row(-10.0, 2, 12, "Pizza")
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(r))
        assertEquals(1, res.confirmed.size)
    }

    @Test
    fun `non rimuove se la stessa riga e ancora in attesa`() {
        val p = prov(-4.5, 1, 12, "Torrefazione")
        val still = row(-4.5, 1, 12, "Torrefazione", pending = true)
        val later = row(-3.0, 20, 12, "Bar")
        val res = ProvisionalReconciler.reconcile(listOf(p), listOf(still, later))
        assertTrue(res.removed.isEmpty())
        assertEquals(listOf(still, later), res.remainingRows)
    }

    @Test
    fun `ignora i movimenti non provvisori e righe senza data`() {
        val manual = prov(-4.5, 1, 12, "Bar").copy(source = Transaction.SOURCE_MANUAL)
        val r = row(-4.5, 2, 12, "Bar")
        val res = ProvisionalReconciler.reconcile(listOf(manual), listOf(r))
        assertTrue(res.confirmed.isEmpty())
        assertEquals(listOf(r), res.remainingRows)
    }
}
