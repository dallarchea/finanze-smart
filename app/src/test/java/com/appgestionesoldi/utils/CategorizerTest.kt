package com.appgestionesoldi.utils

import com.appgestionesoldi.data.database.CategoryRule
import org.junit.Assert.assertEquals
import org.junit.Test

class CategorizerTest {

    private fun cat(desc: String, amount: Double, bank: String? = null, rules: List<CategoryRule> = emptyList()) =
        Categorizer.categorize(desc, amount, bank, rules, Categories.DEFAULTS)

    @Test
    fun `usa la categoria della banca`() {
        assertEquals("Ristoranti", cat("Torrefazione Caffe Gras", -35.5, "Ristoranti e bar"))
        assertEquals("Trasporti", cat("Vega Carburanti Spa", -40.06, "Carburanti"))
        assertEquals("Spesa", cat("Vino.com Firenze", -30.0, "Generi alimentari e supermercato"))
        assertEquals("Bollette", cat("COD. DISP. 0126 NOME PayPal Europe", -10.0, "Domiciliazioni e Utenze"))
        assertEquals("Rate e prestiti", cat("N. 50006/7000 QUOTA CAPITALE", -200.0, "Rate Mutuo e Finanziamento"))
        assertEquals("Contanti", cat("Prelievo Cardless", -50.0, "Prelievi"))
    }

    @Test
    fun `salvadanaio e carta di credito non sono spese`() {
        assertEquals(Categories.SAVINGS, cat("Accantonamento Sul Salvadanaio Per Arrotondamento", -0.84, "Investimenti, BDR e Salvadanaio"))
        assertEquals(Categories.SAVINGS, cat("Riunione Automatica Somma Da Salvadanaio", 20.0, "Disinvestimenti, BDR e Salvadanaio"))
        assertEquals(Categories.TRANSFERS, cat("Carta N. 5398", -300.0, "Addebito mia carta di credito"))
    }

    @Test
    fun `altre uscite della banca vengono affinate con parole chiave`() {
        assertEquals("Ristoranti", cat("Buonristoro", -10.0, "Altre uscite"))
        assertEquals("Ristoranti", cat("Berti Food Truck", -12.5, "Altre uscite"))
        assertEquals("Ristoranti", cat("Pizzeria Time Out", -30.0))
        assertEquals("Abbonamenti", cat("Anthropic* Claude Sub Dublin 4", -20.0))
        assertEquals(Categories.OTHER, cat("Ivana Baldasso", -5.5, "Altre uscite"))
    }

    @Test
    fun `entrate restano entrate`() {
        assertEquals(Categories.INCOME, cat("Bonifico Disposto Da Civetta", 500.0, "Bonifici ricevuti"))
        assertEquals(Categories.INCOME, cat("Versamento Contanti", 100.0, "Entrate varie"))
    }

    @Test
    fun `le regole apprese hanno la precedenza`() {
        val rules = listOf(CategoryRule(Categorizer.merchantKey("Ivana Baldasso"), "Casa"))
        assertEquals("Casa", cat("Ivana Baldasso", -5.5, "Altre uscite", rules))
        // la chiave ignora codici e numeri variabili
        assertEquals(
            Categorizer.merchantKey("HOLIDAYS PUB VIA ANDREA GIA01/121339 Carta N.4471"),
            Categorizer.merchantKey("HOLIDAYS PUB VIA ANDREA GIA19/111321 Carta N.4471")
        )
    }
}
