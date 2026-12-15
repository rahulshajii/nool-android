package com.example.core.localization

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

enum class AppLanguage(val code: String) {
    MALAYALAM("ml"),
    ENGLISH("en");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: MALAYALAM
    }
}

fun Context.localizedResources(language: AppLanguage): Resources {
    val locale = Locale.forLanguageTag(language.code)
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    return createConfigurationContext(config).resources
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.MALAYALAM }
val LocalLocalizedResources = staticCompositionLocalOf<Resources?> { null }

@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val localizedRes = remember(context, language) {
        context.localizedResources(language)
    }
    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalLocalizedResources provides localizedRes,
        content = content
    )
}

@Composable
fun appString(@StringRes resId: Int, vararg formatArgs: Any): String {
    val res = LocalLocalizedResources.current ?: LocalContext.current.resources
    return if (formatArgs.isEmpty()) {
        res.getString(resId)
    } else {
        res.getString(resId, *formatArgs)
    }
}
