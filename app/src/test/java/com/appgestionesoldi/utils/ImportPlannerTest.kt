package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ImportPlannerTest {
    private var nextId = 1

    private fun row(amount: Double, day: Int, desc: String, pending: Boolean = false, month: Int = 12) = ImportedRow(
        date = "%02d/%02d/2026".format(day, month), amount = amount, description = desc, bankCategory = null, pending = pending,
    )

    private fun plan(db: List<Transaction>, rows: List<ImportedRow>) = ImportPlanner.plan(db, rows) { "Spesa" }

    /** Applica il piano come farebbe il database. */
    private fun apply(db: List<Transaction>, p: ImportPlan): List<Transaction> {
        val updated = p.toUpdate.associateBy { it.id }
        val deleted = p.toDelete.map { it.id }.toSet()
        return db.filter { it.id !in deleted }.map { updated[it.id] ?: it } + p.toInsert.map { it.copy(id = nextId++) }
    }

    private fun tx(amount: Double, day: Int, desc: String, source: String, month: Int = 12, shared: Double = 0.0) = Transaction(
        id = nextId++, date = "%02d/%02d/2026".format(day, month), amount = amount, description = desc, category = "Spesa",
        parsedDate = LocalDate.of(2026, month, day), source = source, sharedAmount = shared,
    )

    @Test
    fun `stesso file importato due volte non cambia nulla`() {
        val file = listOf(
            row(-1.2, 5, "Caffe A", pending = true), row(-1.2, 5, "Caffe B", pending = true), row(-1.2, 5, "Caffe C"),
        )
        val first = plan(emptyList(), file)
        assertEquals(3, first.toInsert.size)
        val db = apply(emptyList(), first)
        val second = plan(db, file)
        assertTrue(second.toInsert.isEmpty() && second.toUpdate.isEmpty() && second.toDelete.isEmpty())
        assertEquals("Tutti i movimenti erano già stati importati", second.message())
    }

    @Test
    fun `messaggio al singolare e al plurale`() {
        assertEquals("Importato 1 movimento", plan(emptyList(), listOf(row(-1.0, 5, "A"))).message())
        assertEquals(
            "Importati 2 movimenti",
            plan(emptyList(), listOf(row(-1.0, 5, "A"), row(-2.0, 6, "B"))).message()
        )
        val one = plan(emptyList(), listOf(row(-1.0, 5, "A", pending = true)))
        assertEquals("Importato 1 movimento · 1 provvisorio", one.message())
        val two = plan(emptyList(), listOf(row(-1.0, 5, "A", pending = true), row(-2.0, 6, "B", pending = true)))
        assertEquals("Importati 2 movimenti · 2 provvisori", two.message())
    }

    @Test
    fun `riga contabilizzata gia presente non conferma un provvisorio`() {
        val booked = tx(-1.2, 5, "Caffe", Transaction.SOURCE_IMPORT)
        val prov = tx(-1.2, 5, "Caffe diverso", Transaction.SOURCE_PROVISIONAL)
        val file = listOf(row(-1.2, 5, "Caffe"), row(-1.2, 5, "Caffe diverso", pending = true))
        val p = plan(listOf(booked, prov), file)
        assertTrue(p.toInsert.isEmpty() && p.toUpdate.isEmpty() && p.toDelete.isEmpty())
    }

    @Test
    fun `il file successivo contabilizza il provvisorio`() {
        val db = apply(emptyList(), plan(emptyList(), listOf(row(-4.5, 1, "Torrefazione", pending = true))))
        val p = plan(db, listOf(row(-4.5, 3, "Torrefazione srl")))
        assertTrue(p.toInsert.isEmpty())
        assertEquals(1, p.toUpdate.size)
        assertEquals(Transaction.SOURCE_IMPORT, p.toUpdate[0].source)
        assertEquals("03/12/2026", p.toUpdate[0].date)
        assertEquals("1 provvisorio confermato", p.message())
    }

    @Test
    fun `preautorizzazione annullata si toglie e il movimento vero entra una volta`() {
        val pre = tx(-100.0, 1, "Q8", Transaction.SOURCE_PROVISIONAL, month = 11)
        val file = listOf(row(-45.0, 2, "Q8", month = 11), row(-20.0, 12, "Bar", month = 11))
        val p = plan(listOf(pre), file)
        assertEquals(listOf(pre), p.toDelete)
        assertEquals(listOf(-45.0, -20.0), p.toInsert.map { it.amount })
        val db = apply(listOf(pre), p)
        assertTrue(plan(db, file).let { it.toInsert.isEmpty() && it.toDelete.isEmpty() && it.toUpdate.isEmpty() })
    }

    @Test
    fun `notifica tardiva e provvisorio dello stesso pagamento`() {
        val wallet = tx(-5.0, 1, "Pizzeria", Transaction.SOURCE_WALLET)
        val prov = tx(-5.0, 1, "PIZZERIA ROMA", Transaction.SOURCE_PROVISIONAL)
        val p = plan(listOf(wallet, prov), listOf(row(-5.0, 2, "PIZZERIA ROMA")))
        assertTrue(p.toInsert.isEmpty())
        assertEquals(listOf(prov), p.toDelete)
        assertEquals(listOf(wallet.copy(source = Transaction.SOURCE_IMPORT, date = "02/12/2026", parsedDate = LocalDate.of(2026, 12, 2), description = "PIZZERIA ROMA")), p.toUpdate)
        val db = apply(listOf(wallet, prov), p)
        assertEquals(1, db.size)
        val again = plan(db, listOf(row(-5.0, 2, "PIZZERIA ROMA")))
        assertTrue(again.toInsert.isEmpty() && again.toUpdate.isEmpty() && again.toDelete.isEmpty())
    }

    @Test
    fun `provvisorio annullato si toglie anche se il file non ha righe nuove oltre la finestra`() {
        val pre = tx(-100.0, 1, "Q8", Transaction.SOURCE_PROVISIONAL, month = 11)
        val old = tx(-20.0, 12, "Bar", Transaction.SOURCE_IMPORT, month = 11)
        val p = plan(listOf(pre, old), listOf(row(-20.0, 12, "Bar", month = 11)))
        assertEquals(listOf(pre), p.toDelete)
        assertTrue(p.toInsert.isEmpty())
    }

    @Test
    fun `due caffe identici in attesa poi contabilizzati restano due`() {
        val file1 = listOf(row(-1.2, 1, "Bar", pending = true), row(-1.2, 1, "Bar", pending = true))
        val db = apply(emptyList(), plan(emptyList(), file1))
        assertEquals(2, db.size)
        val p = plan(db, listOf(row(-1.2, 2, "Bar"), row(-1.2, 2, "Bar")))
        assertTrue(p.toInsert.isEmpty())
        assertEquals(2, p.toUpdate.size)
        val after = apply(db, p)
        assertEquals(2, after.size)
        assertTrue(after.all { it.source == Transaction.SOURCE_IMPORT })
    }

    @Test
    fun `riga in attesa coperta da notifica non entra ma ne copre una sola`() {
        val wallet = tx(-3.0, 1, "Bar", Transaction.SOURCE_WALLET)
        val p = plan(listOf(wallet), listOf(row(-3.0, 1, "Bar X", pending = true), row(-3.0, 1, "Bar Y", pending = true)))
        assertEquals(1, p.toInsert.size)
        assertEquals(Transaction.SOURCE_PROVISIONAL, p.toInsert[0].source)
        assertTrue(p.toUpdate.isEmpty())
    }

    @Test
    fun `riga contabilizzata conferma la notifica come prima`() {
        val wallet = tx(-3.0, 1, "Bar", Transaction.SOURCE_WALLET)
        val p = plan(listOf(wallet), listOf(row(-3.0, 3, "Bar Roma")))
        assertTrue(p.toInsert.isEmpty())
        assertEquals(Transaction.SOURCE_IMPORT, p.toUpdate.single().source)
        assertEquals("1 già registrati dalle notifiche", p.message())
        val db = apply(listOf(wallet), p)
        val again = plan(db, listOf(row(-3.0, 3, "Bar Roma")))
        assertTrue(again.toInsert.isEmpty() && again.toUpdate.isEmpty() && again.toDelete.isEmpty())
    }

    @Test
    fun `spesa divisa confermata mantiene la tua quota e le altre scelte`() {
        val prov = tx(-6.0, 1, "Pizza", Transaction.SOURCE_PROVISIONAL, shared = 4.0).copy(category = "Ristoranti", sharedWith = "Mario")
        val p = plan(listOf(prov), listOf(row(-10.0, 2, "Pizza Roma")))
        val u = p.toUpdate.single()
        assertEquals(-6.0, u.amount, 0.001)
        assertEquals("Ristoranti", u.category)
        assertEquals("Mario", u.sharedWith)
    }

    @Test
    fun `messaggio senza nuovi movimenti ma con provvisori confermati`() {
        val prov = tx(-4.5, 1, "Bar", Transaction.SOURCE_PROVISIONAL)
        val old = tx(-9.0, 1, "Edicola", Transaction.SOURCE_IMPORT)
        val p = plan(listOf(prov, old), listOf(row(-4.5, 2, "Bar"), row(-9.0, 1, "Edicola")))
        assertEquals("1 provvisorio confermato · 1 già presenti", p.message())
    }
}
