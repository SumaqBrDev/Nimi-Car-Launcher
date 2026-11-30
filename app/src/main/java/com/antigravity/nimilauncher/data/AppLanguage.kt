package com.antigravity.nimilauncher.data

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** Language the launcher UI uses; [SYSTEM] follows the device locale. [tag] is a BCP 47 language tag. */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    SPANISH("es"),
}

/**
 * Applies the chosen [AppLanguage] to contexts. DataStore is asynchronous, so the choice is mirrored
 * into SharedPreferences, which can be read synchronously from `attachBaseContext`.
 */
object AppLocale {

    private const val PREFS = "app_language_mirror"
    private const val KEY = "app_language"

    /** Reads the mirrored language synchronously; [AppLanguage.SYSTEM] when none was saved. */
    fun read(context: Context): AppLanguage {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return AppLanguage.entries.firstOrNull { it.name == stored } ?: AppLanguage.SYSTEM
    }

    /** Mirrors [language] so the next process start applies it before any UI is created. */
    fun write(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.name).apply()
    }

    /**
     * Returns [base] configured for the saved language and updates the JVM default locale so
     * date, number and Places formatting follow it. Call from `attachBaseContext`.
     */
    fun wrap(base: Context): Context {
        val language = read(base)
        if (language == AppLanguage.SYSTEM) {
            Locale.setDefault(base.resources.configuration.locales[0])
            return base
        }
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        return base.createConfigurationContext(configuration)
    }

    /** Keeps the system per-app language setting (Android 13+) in sync with [language]. */
    fun syncSystem(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val locales = if (language == AppLanguage.SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
        context.getSystemService(LocaleManager::class.java).applicationLocales = locales
    }
}
