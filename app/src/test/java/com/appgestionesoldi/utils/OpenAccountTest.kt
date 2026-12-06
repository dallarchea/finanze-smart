package com.appgestionesoldi.utils

import com.appgestionesoldi.Account
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenAccountTest {
    @Test fun `conto salvato che non esiste piu apre il principale`() {
        val main = Account(1, "", "Conto principale", Account.TYPE_MAIN)
        val acc = Account(2, "", "Accumulo", Account.TYPE_SAVINGS)
        assertEquals(2, OpenAccount.resolve(2, listOf(main, acc)))
        assertEquals(1, OpenAccount.resolve(7, listOf(main, acc)))
        assertEquals(1, OpenAccount.resolve(null, listOf(main)))
    }

    @Test fun `cifre delle carte separate da virgole o spazi`() {
        assertEquals("1234,5678", OpenAccount.normalizeCards(" 1234, 5678 "))
        assertEquals("1234,5678", OpenAccount.normalizeCards("1234 5678"))
        assertEquals("", OpenAccount.normalizeCards("  "))
        assertNull(OpenAccount.normalizeCards("123"))
        assertNull(OpenAccount.normalizeCards("1234,56789"))
    }

    @Test fun `numero accorciato alle ultime 4 cifre`() {
        assertEquals("••9622", OpenAccount.shortNumber("IT60 X054 2811 1010 0000 0009 622"))
        assertNull(OpenAccount.shortNumber(""))
        assertNull(OpenAccount.shortNumber("12"))
    }
}
