package com.melaik.badboda.core.common

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import java.util.Locale

/** The app's own language choice ("" = the phone's language). */
object AppLanguage {
    /** Languages the app is translated into. */
    val supported = listOf("ar", "en")

    fun current(context: Context): String =
        context.getSharedPreferences("badboda_settings", Context.MODE_PRIVATE).getString("language", "").orEmpty()

    /** A context that uses the chosen language. */
    fun wrap(base: Context): Context {
        val code = current(base)
        if (code.isBlank()) return base
        val locale = Locale.forLanguageTag(code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    /** Tells Android 13+ about the choice too, so it shows in the phone's app language settings. */
    fun applySystem(context: Context, code: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            runCatching {
                val lm = context.getSystemService(android.app.LocaleManager::class.java)
                lm.applicationLocales = if (code.isBlank()) {
                    android.os.LocaleList.getEmptyLocaleList()
                } else {
                    android.os.LocaleList.forLanguageTags(code)
                }
            }
        }
    }
}
