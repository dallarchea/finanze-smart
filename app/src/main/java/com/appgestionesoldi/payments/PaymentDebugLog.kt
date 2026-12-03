package com.appgestionesoldi.payments

import android.content.Context
import com.appgestionesoldi.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Registro diagnostico del rilevamento pagamenti, solo nelle build di debug.
 * Scrive in files/payment_log.txt (memoria privata dell'app), leggibile via USB con:
 *   adb shell run-as com.appgestionesoldi cat files/payment_log.txt
 * Contiene solo le notifiche delle app supportate (wallet e banca), mai quelle di altre app.
 */
object PaymentDebugLog {
    private const val FILE_NAME = "payment_log.txt"
    private const val MAX_BYTES = 200 * 1024L
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    @Synchronized
    fun log(context: Context, message: String) {
        if (!BuildConfig.DEBUG) return
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (file.length() > MAX_BYTES) {
                // tiene la seconda metà del file
                val tail = file.readText().takeLast((MAX_BYTES / 2).toInt())
                file.writeText(tail)
            }
            file.appendText("${LocalDateTime.now().format(stamp)}  ${message.replace('\n', ' ')}\n")
        }
    }
}
