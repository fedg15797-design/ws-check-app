package com.example.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontStyle
import java.util.Locale

fun italic(template: String): String {
    val out = StringBuilder()
    var inPlaceholder = false
    for (c in template) {
        if (inPlaceholder) {
            out.append(c)
            if (c.isLetter() || c == '%') inPlaceholder = false
            continue
        }
        when {
            c == '%' -> { out.append(c); inPlaceholder = true }
            c == 'h' -> out.appendCodePoint(0x210E)
            c in 'A'..'Z' -> out.appendCodePoint(0x1D434 + (c - 'A'))
            c in 'a'..'z' -> out.appendCodePoint(0x1D44E + (c - 'a'))
            else -> out.append(c)
        }
    }
    return out.toString()
}

object MathItalicSupport {
    @Volatile
    private var cachedSupport: Boolean? = null

    fun isSupported(): Boolean {
        cachedSupport?.let { return it }
        val supported = runCatching {
            val paint = Paint().apply { typeface = Typeface.DEFAULT }
            paint.hasGlyph("\uD835\uDC4E") &&
                paint.hasGlyph("\uD835\uDC34") &&
                paint.hasGlyph("\u210E")
        }.getOrDefault(false)
        cachedSupport = supported
        return supported
    }
}

data class AppLocaleState(
    val language: String = "en",
    val localizedContext: Context? = null,
    val supportsMathItalic: Boolean = MathItalicSupport.isSupported()
) {
    val isEnglish: Boolean get() = language == "en"

    val fallbackFontStyle: FontStyle
        get() = if (isEnglish && !supportsMathItalic) FontStyle.Italic else FontStyle.Normal

    fun formatTemplate(template: String, vararg args: Any): String {
        val transformed = if (isEnglish && supportsMathItalic) italic(template) else template
        return if (args.isEmpty()) {
            transformed
        } else {
            runCatching { String.format(Locale.US, transformed, *args) }.getOrElse { transformed }
        }
    }

    fun getString(context: Context, @StringRes resId: Int, vararg args: Any): String {
        val ctx = localizedContext ?: context
        val raw = ctx.getString(resId)
        return formatTemplate(raw, *args)
    }
}

fun Context.withLocale(language: String): Context {
    val locale = Locale(language)
    Locale.setDefault(locale)
    val config = Configuration(resources.configuration)
    config.setLocale(locale)
    return createConfigurationContext(config)
}

val LocalAppLocale = staticCompositionLocalOf { AppLocaleState() }

@Composable
@ReadOnlyComposable
fun uiStr(@StringRes resId: Int, vararg args: Any): String {
    val state = LocalAppLocale.current
    val ctx = state.localizedContext ?: androidx.compose.ui.platform.LocalContext.current
    return state.getString(ctx, resId, *args)
}

@Composable
@ReadOnlyComposable
fun uiText(template: String, vararg args: Any): String {
    return LocalAppLocale.current.formatTemplate(template, *args)
}

@Composable
@ReadOnlyComposable
fun uiFallbackFontStyle(): FontStyle {
    return LocalAppLocale.current.fallbackFontStyle
}
