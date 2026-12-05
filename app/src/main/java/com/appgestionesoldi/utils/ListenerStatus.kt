package com.appgestionesoldi.utils

/**
 * Stato del rilevamento pagamenti.
 * [enabled]: l'utente ha concesso l'accesso alle notifiche.
 * [connected]: il sistema ha davvero collegato il servizio (su alcuni telefoni, ad esempio Xiaomi,
 * il permesso resta concesso ma il servizio viene fermato e non ripartirebbe da solo).
 */
enum class ListenerStatus {
    OFF, RUNNING, STALLED;

    companion object {
        fun of(enabled: Boolean, connected: Boolean) = when {
            !enabled -> OFF
            connected -> RUNNING
            else -> STALLED
        }
    }
}
