package com.example.util

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Carries a string resource ID + format arguments across repository/engine boundaries
 * so validation and error messages always render in the user's currently selected language.
 */
class LocalizedMessageException(
    @StringRes val resId: Int,
    vararg val formatArgs: Any,
    fallbackMessage: String = ""
) : IllegalArgumentException(fallbackMessage.ifBlank { "localized:$resId" })

/**
 * Returns the Locale matching the app's persisted language preference ("te" or "en").
 */
fun appLocaleFor(langCode: String): Locale =
    if (langCode == "te") Locale("te", "IN") else Locale.ENGLISH

/**
 * Wraps an Activity or Application Context with Telugu or English Resources while
 * preserving the underlying ComponentActivity chain for WindowInsets/IME/Dialogs.
 */
fun createLocalizedContext(base: Context, langCode: String): Context {
    val locale = appLocaleFor(langCode)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    val localizedResources = base.createConfigurationContext(config).resources
    return object : ContextWrapper(base) {
        override fun getResources(): Resources = localizedResources
        override fun getSystemService(name: String): Any? = base.getSystemService(name)
    }
}

/**
 * Resolves a string resource in the specified language without touching global Activity state.
 */
fun Context.getLocalizedString(langCode: String, @StringRes resId: Int, vararg args: Any): String {
    val locale = appLocaleFor(langCode)
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    val res = createConfigurationContext(config).resources
    return if (args.isEmpty()) res.getString(resId) else res.getString(resId, *args)
}
