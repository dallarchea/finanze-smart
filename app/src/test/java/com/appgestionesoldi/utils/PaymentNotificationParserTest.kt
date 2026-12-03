package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNotificationParserTest {
    private val wallet = "com.google.android.apps.walletnfcrel"
    private val intesa = "com.latuabancaperandroid"

    @Test
    fun `google wallet titolo esercente e importo nel testo`() {
        val p = PaymentNotificationParser.parse(wallet, "Bar Centrale", "4,50 € con Visa •••• 1234")!!
        assertEquals(-4.50, p.amount, 0.001)
        assertEquals("Bar Centrale", p.merchant)
        assertEquals("Google Wallet", p.sourceApp)
    }

    @Test
    fun `importi in formati diversi`() {
        assertEquals(-12.0, PaymentNotificationParser.parse(wallet, "Esselunga", "€12,00")!!.amount, 0.001)
        assertEquals(-1234.56, PaymentNotificationParser.parse(wallet, "Mediaworld", "€ 1.234,56 con Mastercard")!!.amount, 0.001)
        assertEquals(-9.9, PaymentNotificationParser.parse(wallet, "Netflix", "9.90 EUR")!!.amount, 0.001)
    }

    @Test
    fun `esercente nel testo quando il titolo e generico`() {
        val p = PaymentNotificationParser.parse(intesa, "Pagamento effettuato", "Pagamento di 35,50 € presso TORREFAZIONE CAFFE GRAS con carta *0582")!!
        assertEquals(-35.5, p.amount, 0.001)
        assertEquals("TORREFAZIONE CAFFE GRAS", p.merchant)
    }

    @Test
    fun `ignora entrate, rimborsi e notifiche non di pagamento`() {
        assertNull(PaymentNotificationParser.parse(intesa, "Bonifico", "Hai ricevuto un bonifico di 500,00 €"))
        assertNull(PaymentNotificationParser.parse(intesa, "Avviso", "Il tuo estratto conto di novembre è disponibile"))
        assertNull(PaymentNotificationParser.parse(intesa, "Offerta", "Prestito fino a 30.000 €"))
        assertNull(PaymentNotificationParser.parse(wallet, "Rimborso", "Rimborso di 4,50 € da Bar Centrale"))
        assertNull(PaymentNotificationParser.parse(wallet, "Pagamento rifiutato", "12,00 € non riuscito"))
    }

    @Test
    fun `ignora app non supportate`() {
        assertNull(PaymentNotificationParser.parse("com.whatsapp", "Mario", "Mi devi 10 €"))
        assertNull(PaymentNotificationParser.parse(PaymentNotificationParser.DEBUG_TEST_PACKAGE, "Bar", "4,50 €"))
    }
}
