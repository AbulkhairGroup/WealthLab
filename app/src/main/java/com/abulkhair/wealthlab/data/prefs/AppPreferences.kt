package com.abulkhair.wealthlab.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.abulkhair.wealthlab.ui.theme.ThemeCatalogue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wealthlab_prefs")

/**
 * DataStore-backed preferences (Section 9 list): active user/profile, language, digits, theme,
 * base currency, onboarding flags, lock settings, auto-backup settings and the quick-entry defaults.
 * Nothing here ever leaves the device.
 */
data class Prefs(
    val activeUserId: Long = 0,
    val activeProfileId: Long = 0,
    val languageMode: String = "system",       // "system" | "en" | "ar"
    val digitStyle: String = "western",         // "western" | "eastern"
    val themeId: String = ThemeCatalogue.DEFAULT_ID,
    val baseCurrency: String = "EGP",
    val onboardingDone: Boolean = false,
    val disclaimerAccepted: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val hideAmounts: Boolean = false,           // the privacy "eye" (DB97)
    val hijriEnabled: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val autoBackupFolderUri: String = "",
    val autoBackupKeepCount: Int = 5,
    val lastBackupAt: Long = 0,
    val onboardingStep: Int = 0,
    val demoLoaded: Boolean = false,
    val dashboardSections: String = "netWorth,month,quick,budgets,dues,debts,goals,insight",
    val coachMarksSeen: String = "",
    /**
     * M27 — interface mode per profile, serialized as "profileId:mode,…". Stored here (not in the DB)
     * because it is a presentation preference: switching modes must be instant and must never open a
     * database transaction.
     */
    val interfaceModes: String = "",
    /** M29 — the user's own rolling report span (salary-to-salary), as epoch-day bounds. */
    val periodStartEpochDay: Long = 0,
    val periodEndEpochDay: Long = 0,
    /** M30 — exact alarms are opt-in and OFF by default (battery, and Android's exact-alarm policy). */
    val exactAlarmsEnabled: Boolean = false
) {
    val isArabic: Boolean get() = languageMode == "ar"
    val easternDigits: Boolean get() = digitStyle == "eastern"
    fun visibleSections(): List<String> = dashboardSections.split(',').filter { it.isNotBlank() }

    /** The active profile's mode; unknown profiles get Full Mode. */
    fun interfaceModeFor(profileId: Long): com.abulkhair.wealthlab.domain.modes.InterfaceMode =
        com.abulkhair.wealthlab.domain.modes.InterfaceModes.ProfileModes.parse(interfaceModes).modeFor(profileId)

    fun interfacePolicy(): com.abulkhair.wealthlab.domain.modes.InterfacePolicy =
        com.abulkhair.wealthlab.domain.modes.InterfacePolicy.forMode(interfaceModeFor(activeProfileId))
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val ACTIVE_USER = longPreferencesKey("activeUserId")
        val ACTIVE_PROFILE = longPreferencesKey("activeProfileId")
        val LANGUAGE = stringPreferencesKey("languageMode")
        val DIGITS = stringPreferencesKey("digitStyle")
        val THEME = stringPreferencesKey("themeId")
        val BASE_CURRENCY = stringPreferencesKey("baseCurrency")
        val ONBOARDING_DONE = booleanPreferencesKey("onboardingDone")
        val DISCLAIMER = booleanPreferencesKey("disclaimerAccepted")
        val LOCK = booleanPreferencesKey("appLockEnabled")
        val BIOMETRIC = booleanPreferencesKey("biometricEnabled")
        val HIDE = booleanPreferencesKey("hideAmounts")
        val HIJRI = booleanPreferencesKey("hijriEnabled")
        val AUTO_BACKUP = booleanPreferencesKey("autoBackupEnabled")
        val BACKUP_FOLDER = stringPreferencesKey("autoBackupFolderUri")
        val BACKUP_KEEP = intPreferencesKey("autoBackupKeepCount")
        val LAST_BACKUP = longPreferencesKey("lastBackupAt")
        val ONBOARDING_STEP = intPreferencesKey("onboardingStep")
        val DEMO_LOADED = booleanPreferencesKey("demoLoaded")
        val DASHBOARD = stringPreferencesKey("dashboardSections")
        val COACH = stringPreferencesKey("coachMarksSeen")
        val INTERFACE_MODES = stringPreferencesKey("interfaceModes")
        val PERIOD_START = longPreferencesKey("periodStartEpochDay")
        val PERIOD_END = longPreferencesKey("periodEndEpochDay")
        val EXACT_ALARMS = booleanPreferencesKey("exactAlarmsEnabled")
    }

    val flow: Flow<Prefs> = context.dataStore.data.map { p ->
        Prefs(
            activeUserId = p[Keys.ACTIVE_USER] ?: 0,
            activeProfileId = p[Keys.ACTIVE_PROFILE] ?: 0,
            languageMode = p[Keys.LANGUAGE] ?: "system",
            digitStyle = p[Keys.DIGITS] ?: "western",
            themeId = p[Keys.THEME] ?: ThemeCatalogue.DEFAULT_ID,
            baseCurrency = p[Keys.BASE_CURRENCY] ?: "EGP",
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
            disclaimerAccepted = p[Keys.DISCLAIMER] ?: false,
            appLockEnabled = p[Keys.LOCK] ?: false,
            biometricEnabled = p[Keys.BIOMETRIC] ?: false,
            hideAmounts = p[Keys.HIDE] ?: false,
            hijriEnabled = p[Keys.HIJRI] ?: false,
            autoBackupEnabled = p[Keys.AUTO_BACKUP] ?: false,
            autoBackupFolderUri = p[Keys.BACKUP_FOLDER] ?: "",
            autoBackupKeepCount = p[Keys.BACKUP_KEEP] ?: 5,
            lastBackupAt = p[Keys.LAST_BACKUP] ?: 0,
            onboardingStep = p[Keys.ONBOARDING_STEP] ?: 0,
            demoLoaded = p[Keys.DEMO_LOADED] ?: false,
            dashboardSections = p[Keys.DASHBOARD] ?: "netWorth,month,quick,budgets,dues,debts,goals,insight",
            coachMarksSeen = p[Keys.COACH] ?: "",
            interfaceModes = p[Keys.INTERFACE_MODES] ?: "",
            periodStartEpochDay = p[Keys.PERIOD_START] ?: 0,
            periodEndEpochDay = p[Keys.PERIOD_END] ?: 0,
            exactAlarmsEnabled = p[Keys.EXACT_ALARMS] ?: false
        )
    }

    suspend fun setActiveSpace(userId: Long, profileId: Long) = edit {
        it[Keys.ACTIVE_USER] = userId
        it[Keys.ACTIVE_PROFILE] = profileId
    }
    suspend fun setLanguage(mode: String) = edit { it[Keys.LANGUAGE] = mode }
    suspend fun setDigits(style: String) = edit { it[Keys.DIGITS] = style }
    suspend fun setTheme(id: String) = edit { it[Keys.THEME] = id }
    suspend fun setBaseCurrency(code: String) = edit { it[Keys.BASE_CURRENCY] = code }
    suspend fun setOnboarding(done: Boolean, accepted: Boolean) = edit { it[Keys.ONBOARDING_DONE] = done; it[Keys.DISCLAIMER] = accepted }
    suspend fun setOnboardingStep(step: Int) = edit { it[Keys.ONBOARDING_STEP] = step }
    suspend fun setLock(enabled: Boolean) = edit { it[Keys.LOCK] = enabled }
    suspend fun setBiometric(enabled: Boolean) = edit { it[Keys.BIOMETRIC] = enabled }
    suspend fun setHideAmounts(hide: Boolean) = edit { it[Keys.HIDE] = hide }
    suspend fun setHijri(enabled: Boolean) = edit { it[Keys.HIJRI] = enabled }
    suspend fun setAutoBackup(enabled: Boolean, folderUri: String? = null, keep: Int? = null) = edit {
        it[Keys.AUTO_BACKUP] = enabled
        folderUri?.let { f -> it[Keys.BACKUP_FOLDER] = f }
        keep?.let { k -> it[Keys.BACKUP_KEEP] = k }
    }
    suspend fun markBackupNow(at: Long) = edit { it[Keys.LAST_BACKUP] = at }
    suspend fun setDemoLoaded(loaded: Boolean) = edit { it[Keys.DEMO_LOADED] = loaded }

    /** M27: instant mode switch — writes one small string, touches no data. */
    suspend fun setInterfaceMode(profileId: Long, mode: com.abulkhair.wealthlab.domain.modes.InterfaceMode) = edit {
        val current = com.abulkhair.wealthlab.domain.modes.InterfaceModes.ProfileModes.parse(it[Keys.INTERFACE_MODES])
        it[Keys.INTERFACE_MODES] = current.withMode(profileId, mode).serialized()
    }

    /** M25/M29: the user's own rolling report span (e.g. 25th to 24th for salary-to-salary). */
    suspend fun setPeriodSpan(startEpochDay: Long, endEpochDay: Long) = edit {
        it[Keys.PERIOD_START] = startEpochDay
        it[Keys.PERIOD_END] = endEpochDay
    }

    suspend fun setExactAlarms(enabled: Boolean) = edit { it[Keys.EXACT_ALARMS] = enabled }
    suspend fun setDashboardSections(csv: String) = edit { it[Keys.DASHBOARD] = csv }
    suspend fun addCoachMark(id: String) = edit {
        val current = it[Keys.COACH] ?: ""
        if (!current.split(',').contains(id)) it[Keys.COACH] = (current + "," + id).trim(',')
    }
    suspend fun resetAll() = edit { it.clear() }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }
}
