package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.localization.AppLanguage
import com.example.core.model.MeasurementUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.noolDataStore: DataStore<Preferences> by preferencesDataStore(name = "nool_preferences")

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val language: AppLanguage = AppLanguage.MALAYALAM,
    val tailorName: String = "",
    val themeMode: String = "SYSTEM", // SYSTEM, LIGHT, DARK
    val defaultUnit: MeasurementUnit = MeasurementUnit.INCHES,
    val workingDaysCsv: String = "1,2,3,4,5,6", // ISO DayOfWeek 1=Mon..7=Sun (Sun off by default)
    val dailyCapacityMinutes: Int = 300, // 5 hours/day default
    val remindersEnabled: Boolean = true,
    val reminderDayBeforeHour: Int = 18, // 6 PM day before
    val reminderDueDayHour: Int = 8, // 8 AM on due day
    val oldMeasurementWarningDays: Int = 180,
    val appLockEnabled: Boolean = false
) {
    fun workingDaySet(): Set<Int> =
        workingDaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()
}

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LANGUAGE = stringPreferencesKey("language")
        val TAILOR_NAME = stringPreferencesKey("tailor_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_UNIT = stringPreferencesKey("default_unit")
        val WORKING_DAYS = stringPreferencesKey("working_days")
        val DAILY_CAPACITY_MINUTES = intPreferencesKey("daily_capacity_minutes")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_DAY_BEFORE_HOUR = intPreferencesKey("reminder_day_before_hour")
        val REMINDER_DUE_DAY_HOUR = intPreferencesKey("reminder_due_day_hour")
        val OLD_MEASUREMENT_DAYS = intPreferencesKey("old_measurement_days")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    }

    val preferencesFlow: Flow<UserPreferences> = context.noolDataStore.data.map { prefs ->
        UserPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            tailorName = prefs[Keys.TAILOR_NAME] ?: "",
            themeMode = prefs[Keys.THEME_MODE] ?: "SYSTEM",
            defaultUnit = MeasurementUnit.fromCode(prefs[Keys.DEFAULT_UNIT]),
            workingDaysCsv = prefs[Keys.WORKING_DAYS] ?: "1,2,3,4,5,6",
            dailyCapacityMinutes = prefs[Keys.DAILY_CAPACITY_MINUTES] ?: 300,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            reminderDayBeforeHour = prefs[Keys.REMINDER_DAY_BEFORE_HOUR] ?: 18,
            reminderDueDayHour = prefs[Keys.REMINDER_DUE_DAY_HOUR] ?: 8,
            oldMeasurementWarningDays = prefs[Keys.OLD_MEASUREMENT_DAYS] ?: 180,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setLanguage(language: AppLanguage) {
        context.noolDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun completeOnboarding(
        language: AppLanguage,
        tailorName: String,
        workingDaysCsv: String
    ) {
        context.noolDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = true
            it[Keys.LANGUAGE] = language.code
            it[Keys.TAILOR_NAME] = tailorName.trim()
            it[Keys.WORKING_DAYS] = workingDaysCsv.ifBlank { "1,2,3,4,5,6" }
        }
    }

    suspend fun updateTailorName(name: String) {
        context.noolDataStore.edit { it[Keys.TAILOR_NAME] = name.trim() }
    }

    suspend fun updateThemeMode(mode: String) {
        context.noolDataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun updateDefaultUnit(unit: MeasurementUnit) {
        context.noolDataStore.edit { it[Keys.DEFAULT_UNIT] = unit.code }
    }

    suspend fun updateWorkingSchedule(workingDaysCsv: String, dailyCapacityMinutes: Int) {
        context.noolDataStore.edit {
            it[Keys.WORKING_DAYS] = workingDaysCsv.ifBlank { "1,2,3,4,5,6" }
            it[Keys.DAILY_CAPACITY_MINUTES] = dailyCapacityMinutes.coerceIn(30, 960)
        }
    }

    suspend fun updateReminders(enabled: Boolean, dayBeforeHour: Int, dueDayHour: Int) {
        context.noolDataStore.edit {
            it[Keys.REMINDERS_ENABLED] = enabled
            it[Keys.REMINDER_DAY_BEFORE_HOUR] = dayBeforeHour.coerceIn(0, 23)
            it[Keys.REMINDER_DUE_DAY_HOUR] = dueDayHour.coerceIn(0, 23)
        }
    }

    suspend fun updateOldMeasurementWarningDays(days: Int) {
        context.noolDataStore.edit { it[Keys.OLD_MEASUREMENT_DAYS] = days.coerceIn(7, 3650) }
    }

    suspend fun updateAppLockEnabled(enabled: Boolean) {
        context.noolDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun restoreAll(prefs: UserPreferences) {
        context.noolDataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = true
            it[Keys.LANGUAGE] = prefs.language.code
            it[Keys.TAILOR_NAME] = prefs.tailorName
            it[Keys.THEME_MODE] = prefs.themeMode
            it[Keys.DEFAULT_UNIT] = prefs.defaultUnit.code
            it[Keys.WORKING_DAYS] = prefs.workingDaysCsv
            it[Keys.DAILY_CAPACITY_MINUTES] = prefs.dailyCapacityMinutes
            it[Keys.REMINDERS_ENABLED] = prefs.remindersEnabled
            it[Keys.REMINDER_DAY_BEFORE_HOUR] = prefs.reminderDayBeforeHour
            it[Keys.REMINDER_DUE_DAY_HOUR] = prefs.reminderDueDayHour
            it[Keys.OLD_MEASUREMENT_DAYS] = prefs.oldMeasurementWarningDays
            it[Keys.APP_LOCK_ENABLED] = prefs.appLockEnabled
        }
    }
}
