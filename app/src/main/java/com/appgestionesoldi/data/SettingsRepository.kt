package com.appgestionesoldi.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.appgestionesoldi.ui.theme.ThemeMode
import com.appgestionesoldi.utils.SavedFormat
import com.appgestionesoldi.utils.StatementFormats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class AppSettings(
    val salaryDay: Int = 27,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val paymentTipDismissed: Boolean = false,
    /** Chiede impronta, volto o PIN del telefono per aprire l'app. */
    val appLock: Boolean = false,
    /** Registra senza chiedere i pagamenti agli esercenti abituali (con "Annulla" nella notifica). */
    val autoRegisterHabitual: Boolean = true,
)

interface SettingsStore {
    val settings: Flow<AppSettings>
    suspend fun setSalaryDay(day: Int)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun dismissPaymentTip()
    suspend fun setAppLock(enabled: Boolean) {}
    suspend fun setAutoRegisterHabitual(enabled: Boolean) {}
    suspend fun savedFormat(signature: String): SavedFormat? = null
    suspend fun saveFormat(signature: String, format: SavedFormat) {}
    suspend fun forgetMappings() {}
    /** L'ultimo conto aperto, null se mai scelto. */
    val openAccountId: Flow<Int?> get() = flowOf(null)
    suspend fun setOpenAccountId(id: Int) {}
}

class SettingsRepository(private val context: Context) : SettingsStore {
    private val salaryDayKey = intPreferencesKey("salary_day")
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val paymentTipKey = booleanPreferencesKey("payment_tip_dismissed")
    private val appLockKey = booleanPreferencesKey("app_lock")
    private val autoRegisterKey = booleanPreferencesKey("auto_register_habitual")
    private val formatsKey = stringPreferencesKey("statement_formats")
    private val openAccountKey = intPreferencesKey("open_account_id")

    override val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            salaryDay = prefs[salaryDayKey] ?: 27,
            themeMode = prefs[themeModeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            paymentTipDismissed = prefs[paymentTipKey] ?: false,
            appLock = prefs[appLockKey] ?: false,
            autoRegisterHabitual = prefs[autoRegisterKey] ?: true,
        )
    }

    override suspend fun setSalaryDay(day: Int) {
        context.dataStore.edit { it[salaryDayKey] = day.coerceIn(1, 31) }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeModeKey] = mode.name }
    }

    override suspend fun dismissPaymentTip() {
        context.dataStore.edit { it[paymentTipKey] = true }
    }

    override suspend fun setAppLock(enabled: Boolean) {
        context.dataStore.edit { it[appLockKey] = enabled }
    }

    override suspend fun setAutoRegisterHabitual(enabled: Boolean) {
        context.dataStore.edit { it[autoRegisterKey] = enabled }
    }

    override suspend fun savedFormat(signature: String): SavedFormat? =
        StatementFormats.decode(context.dataStore.data.first()[formatsKey])[signature]

    override suspend fun saveFormat(signature: String, format: SavedFormat) {
        context.dataStore.edit { prefs ->
            val all = StatementFormats.decode(prefs[formatsKey]).toMutableMap()
            all[signature] = format
            prefs[formatsKey] = StatementFormats.encode(all)
        }
    }

    override suspend fun forgetMappings() {
        context.dataStore.edit { it.remove(formatsKey) }
    }

    override val openAccountId: Flow<Int?> = context.dataStore.data.map { it[openAccountKey] }

    override suspend fun setOpenAccountId(id: Int) {
        context.dataStore.edit { it[openAccountKey] = id }
    }
}
