package com.example.ui.components

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.TeluguFontFamily
import java.util.Locale

data class BiPair(val te: String, val en: String) {
    fun combined(): String = "$te\n$en"
}

private var cachedTeRes: Resources? = null
private var cachedEnRes: Resources? = null
private var cachedPkg: String? = null

private fun resourcesFor(context: Context, lang: String): Resources {
    val appCtx = context.applicationContext ?: context
    if (cachedPkg != appCtx.packageName) {
        cachedTeRes = null
        cachedEnRes = null
        cachedPkg = appCtx.packageName
    }
    return if (lang == "te") {
        cachedTeRes ?: run {
            val cfg = Configuration(appCtx.resources.configuration)
            cfg.setLocale(Locale("te", "IN"))
            appCtx.createConfigurationContext(cfg).resources.also { cachedTeRes = it }
        }
    } else {
        cachedEnRes ?: run {
            val cfg = Configuration(appCtx.resources.configuration)
            cfg.setLocale(Locale.ENGLISH)
            appCtx.createConfigurationContext(cfg).resources.also { cachedEnRes = it }
        }
    }
}

fun Context.getBiPair(@StringRes resId: Int, vararg args: Any): BiPair {
    val teRes = resourcesFor(this, "te")
    val enRes = resourcesFor(this, "en")
    val te = if (args.isEmpty()) teRes.getString(resId) else teRes.getString(resId, *args)
    val en = if (args.isEmpty()) enRes.getString(resId) else enRes.getString(resId, *args)
    return BiPair(te, en)
}

fun Context.getBiMessage(@StringRes resId: Int, vararg args: Any): String =
    getBiPair(resId, *args).combined()

@Composable
fun rememberBiPair(@StringRes resId: Int, vararg args: Any): BiPair {
    val ctx = LocalContext.current
    return remember(ctx, resId, *args) { ctx.getBiPair(resId, *args) }
}

/**
 * Mandatory stacked bilingual text:
 *   Line 1: Telugu (Noto Sans Telugu)
 *   Line 2: English (Plus Jakarta Sans)
 */
@Composable
fun BiText(
    @StringRes resId: Int,
    vararg args: Any,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    englishStyle: TextStyle? = null,
    color: Color = Color.Unspecified,
    englishColor: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    horizontalAlignment: Alignment.Horizontal = when (textAlign) {
        TextAlign.Center -> Alignment.CenterHorizontally
        TextAlign.End -> Alignment.End
        else -> Alignment.Start
    },
    maxLines: Int = 2,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val pair = rememberBiPair(resId, *args)
    val baseSize = if (style.fontSize.value.isNaN()) 14.sp else style.fontSize
    val enStyle = englishStyle ?: style.copy(
        fontFamily = DisplayFontFamily,
        fontSize = (baseSize.value * 0.80f).coerceAtLeast(10f).sp,
        lineHeight = (baseSize.value * 1.05f).coerceAtLeast(13f).sp,
        fontWeight = FontWeight.Medium
    )
    val teStyle = style.copy(
        fontFamily = TeluguFontFamily,
        lineHeight = (baseSize.value * 1.32f).coerceAtLeast(14f).sp
    )
    val resolvedEnColor = when {
        englishColor != Color.Unspecified -> englishColor
        color != Color.Unspecified -> color.copy(alpha = 0.82f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        Text(
            text = pair.te,
            style = teStyle,
            color = color,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow
        )
        Text(
            text = pair.en,
            style = enStyle,
            color = resolvedEnColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}

@Composable
fun BiButtonText(
    @StringRes resId: Int,
    vararg args: Any,
    color: Color = Color.Unspecified
) {
    val pair = rememberBiPair(resId, *args)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = pair.te,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = TeluguFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 14.sp
            ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = pair.en,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                lineHeight = 11.sp
            ),
            color = if (color != Color.Unspecified) color.copy(alpha = 0.88f) else color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun BiNavLabel(@StringRes resId: Int) {
    val pair = rememberBiPair(resId)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = pair.te,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = TeluguFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 9.5.sp,
                lineHeight = 11.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = pair.en,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.5.sp,
                lineHeight = 10.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun BiPairText(
    telugu: String,
    english: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start
) {
    val baseSize = if (style.fontSize.value.isNaN()) 14.sp else style.fontSize
    Column(
        modifier = modifier,
        horizontalAlignment = when (textAlign) {
            TextAlign.Center -> Alignment.CenterHorizontally
            TextAlign.End -> Alignment.End
            else -> Alignment.Start
        }
    ) {
        Text(
            text = telugu,
            style = style.copy(fontFamily = TeluguFontFamily),
            color = color,
            textAlign = textAlign,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = english,
            style = style.copy(
                fontFamily = DisplayFontFamily,
                fontSize = (baseSize.value * 0.80f).coerceAtLeast(10f).sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (color != Color.Unspecified) color.copy(alpha = 0.80f) else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
