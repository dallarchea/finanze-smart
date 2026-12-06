package com.appgestionesoldi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNotificationParserTest {
    private val wallet = "com.google.android.apps.walletnfcrel"
    private val bankApp = "com.latuabancaperandroid"

    @Test
    fun `google wallet titolo esercente e importo nel testo`() {
        val p = PaymentNotificationParser.parse(wallet, "Bar Centrale", "4,50 € con Visa •••• 1234")!!
        assertEquals(-4.50, p.amount, 0.001)
        assertEquals("Bar Centrale", p.merchant)
        assertEquals("Google Wallet", p.sourceApp)
    }

    @Test
    fun `cifre della carta dalla notifica`() {
        assertEquals("1234", PaymentNotificationParser.parse(wallet, "Bar Centrale", "4,50 € con Visa •••• 1234")!!.cardDigits)
        assertNull(PaymentNotificationParser.parse(wallet, "Esselunga", "€12,00")!!.cardDigits)
    }

    @Test
    fun `importi in formati diversi`() {
        assertEquals(-12.0, PaymentNotificationParser.parse(wallet, "Esselunga", "€12,00")!!.amount, 0.001)
        assertEquals(-1234.56, PaymentNotificationParser.parse(wallet, "Mediaworld", "€ 1.234,56 con Mastercard")!!.amount, 0.001)
        assertEquals(-9.9, PaymentNotificationParser.parse(wallet, "Netflix", "9.90 EUR")!!.amount, 0.001)
    }

    @Test
    fun `esercente nel testo quando il titolo e generico`() {
        val p = PaymentNotificationParser.parse(bankApp, "Pagamento effettuato", "Pagamento di 35,50 € presso TORREFAZIONE CAFFE GRAS con carta *0582")!!
        assertEquals(-35.5, p.amount, 0.001)
        assertEquals("TORREFAZIONE CAFFE GRAS", p.merchant)
        assertEquals("0582", p.cardDigits)
    }

    @Test
    fun `entrate dalla banca diventano movimenti positivi`() {
        val bonifico = PaymentNotificationParser.parse(bankApp, "Bonifico ricevuto", "Hai ricevuto un bonifico di 500,00 € da MARIO ROSSI")!!
        assertEquals(500.0, bonifico.amount, 0.001)
        assertEquals("MARIO ROSSI", bonifico.merchant)

        val stipendio = PaymentNotificationParser.parse(bankApp, "Accredito", "Accredito emolumenti di € 1.850,00 sul tuo conto")!!
        assertEquals(1850.0, stipendio.amount, 0.001)
        assertEquals("Stipendio", stipendio.merchant)

        assertEquals("Bonifico ricevuto", PaymentNotificationParser.parse(bankApp, "Bonifico", "Hai ricevuto un bonifico di 500,00 €")!!.merchant)
    }

    @Test
    fun `ignora rimborsi del wallet, operazioni fallite e notifiche non di pagamento`() {
        assertNull(PaymentNotificationParser.parse(bankApp, "Bonifico non riuscito", "Il bonifico di 500,00 € è stato rifiutato"))
        assertNull(PaymentNotificationParser.parse(bankApp, "Avviso", "Il tuo estratto conto di novembre è disponibile"))
        assertNull(PaymentNotificationParser.parse(bankApp, "Offerta", "Prestito fino a 30.000 €"))
        assertNull(PaymentNotificationParser.parse(wallet, "Rimborso", "Rimborso di 4,50 € da Bar Centrale"))
        assertNull(PaymentNotificationParser.parse(wallet, "Pagamento rifiutato", "12,00 € non riuscito"))
    }

    @Test
    fun `ignora app non supportate`() {
        assertNull(PaymentNotificationParser.parse("com.whatsapp", "Mario", "Mi devi 10 €"))
        assertNull(PaymentNotificationParser.parse(PaymentNotificationParser.DEBUG_TEST_PACKAGE, "Bar", "4,50 €"))
    }

    @Test
    fun `pagamento con carta dal wallet o con carta nominata`() {
        val fromWallet = PaymentNotificationParser.parse(wallet, "Bar Centrale", "4,50 €")!!
        assertEquals(true, PaymentNotificationParser.isCardPayment(fromWallet.sourceApp, fromWallet.cardDigits))
        val bonifico = PaymentNotificationParser.parse(bankApp, "Bonifico", "Pagamento bonifico di 50,00 € eseguito")!!
        assertEquals(false, PaymentNotificationParser.isCardPayment(bonifico.sourceApp, bonifico.cardDigits))
        val conCarta = PaymentNotificationParser.parse(bankApp, "Pagamento effettuato", "Pagamento di 35,50 € presso BAR con carta *0582")!!
        assertEquals(true, PaymentNotificationParser.isCardPayment(conCarta.sourceApp, conCarta.cardDigits))
        assertEquals(true, PaymentNotificationParser.isCardPayment("Samsung Wallet", null))
    }
}
