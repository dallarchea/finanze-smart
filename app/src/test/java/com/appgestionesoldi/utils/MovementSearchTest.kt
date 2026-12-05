package com.appgestionesoldi.utils

import com.appgestionesoldi.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MovementSearchTest {
    private fun tx(amount: Double, desc: String, cat: String = "Ristoranti", shared: Double = 0.0, with: String? = null) =
        Transaction(date = "05/12/2026", amount = amount, description = desc, category = cat, parsedDate = LocalDate.of(2026, 12, 5),
            sharedAmount = shared, sharedWith = with)

    @Test
    fun `cerca per testo, categoria e persona`() {
        val pizza = tx(-8.25, "PLANET PIZZA", shared = 8.25, with = "Mario")
        assertTrue(MovementSearch.matches(pizza, "planet"))
        assertTrue(MovementSearch.matches(pizza, "ristoranti"))
        assertTrue(MovementSearch.matches(pizza, "mario"))
        assertFalse(MovementSearch.matches(pizza, "sushi"))
        assertTrue(MovementSearch.matches(pizza, "  "))
    }

    @Test
    fun `cerca per importo pagato, anche per le spese divise`() {
        val pizza = tx(-8.25, "PLANET PIZZA", shared = 8.25)
        assertTrue(MovementSearch.matches(pizza, "16,50"))
        assertTrue(MovementSearch.matches(pizza, ">10"))
        assertFalse(MovementSearch.matches(pizza, "<10"))
        assertTrue(MovementSearch.matches(pizza, "pizza >=16.5"))
        assertFalse(MovementSearch.matches(pizza, "pizza >20"))
        // un numero nel nome resta cercabile
        assertTrue(MovementSearch.matches(tx(-3.0, "BAR 2000"), "2000"))
    }

    @Test
    fun `esporta un CSV leggibile da Excel`() {
        val csv = CsvExport.build(listOf(tx(-8.25, "Pizza; da \"Mario\"", shared = 8.25, with = "Mario")))
        val lines = csv.trimEnd().split("\r\n")
        assertEquals("Data;Descrizione;Categoria;Importo;Quota altri;Diviso con;Origine", lines[0])
        assertEquals("05/12/2026;\"Pizza; da \"\"Mario\"\"\";Ristoranti;-8,25;8,25;Mario;Estratto conto", lines[1])
    }
}
