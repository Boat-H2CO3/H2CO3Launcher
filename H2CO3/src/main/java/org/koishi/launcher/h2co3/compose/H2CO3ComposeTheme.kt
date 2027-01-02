package org.koishi.launcher.h2co3.compose

import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.util.LocaleUtils

private val H2CO3JosefinSans: FontFamily = FontFamily(Font(R.font.josefin_sans))

private val H2CO3Typography: Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = H2CO3JosefinSans, lineHeight = 64.sp),
        displayMedium = base.displayMedium.copy(fontFamily = H2CO3JosefinSans, lineHeight = 52.sp),
        displaySmall = base.displaySmall.copy(fontFamily = H2CO3JosefinSans, lineHeight = 44.sp),
        headlineLarge = base.headlineLarge.copy(fontFamily = H2CO3JosefinSans, lineHeight = 40.sp),
        headlineMedium = base.headlineMedium.copy(fontFamily = H2CO3JosefinSans, lineHeight = 36.sp),
        headlineSmall = base.headlineSmall.copy(fontFamily = H2CO3JosefinSans, lineHeight = 32.sp),
        titleLarge = base.titleLarge.copy(fontFamily = H2CO3JosefinSans, lineHeight = 28.sp),
        titleMedium = base.titleMedium.copy(fontFamily = H2CO3JosefinSans, lineHeight = 24.sp),
        titleSmall = base.titleSmall.copy(fontFamily = H2CO3JosefinSans, lineHeight = 20.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = H2CO3JosefinSans, lineHeight = 24.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = H2CO3JosefinSans, lineHeight = 20.sp),
        bodySmall = base.bodySmall.copy(fontFamily = H2CO3JosefinSans, lineHeight = 16.sp),
        labelLarge = base.labelLarge.copy(fontFamily = H2CO3JosefinSans, lineHeight = 20.sp),
        labelMedium = base.labelMedium.copy(fontFamily = H2CO3JosefinSans, lineHeight = 16.sp),
        labelSmall = base.labelSmall.copy(fontFamily = H2CO3JosefinSans, lineHeight = 16.sp)
    )
}

/**
 * Light palette mapped from ui-kit `md_theme_*` colors (Rikka Material3 theme).
 */
internal val H2CO3LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF4359A9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE1FF),
    onPrimaryContainer = Color(0xFF001551),
    secondary = Color(0xFF595D72),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDEE1F9),
    onSecondaryContainer = Color(0xFF161B2C),
    tertiary = Color(0xFF375CA9),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD9E2FF),
    onTertiaryContainer = Color(0xFF001945),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onError = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFEFBFF),
    onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFEFBFF),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE2E1EC),
    onSurfaceVariant = Color(0xFF45464F),
    outline = Color(0xFF767680),
    inverseOnSurface = Color(0xFFF2F0F4),
    inverseSurface = Color(0xFF303034),
    inversePrimary = Color(0xFFB7C4FF)
)

/**
 * Dark palette mapped from ui-kit `values-night/colors.xml`.
 */
internal val H2CO3DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFB7C4FF),
    onPrimary = Color(0xFF0B2878),
    primaryContainer = Color(0xFF294190),
    onPrimaryContainer = Color(0xFFDCE1FF),
    secondary = Color(0xFFC2C5DD),
    onSecondary = Color(0xFF2B3042),
    secondaryContainer = Color(0xFF424659),
    onSecondaryContainer = Color(0xFFDEE1F9),
    tertiary = Color(0xFFB0C6FF),
    onTertiary = Color(0xFF002D6F),
    tertiaryContainer = Color(0xFF1A438F),
    onTertiaryContainer = Color(0xFFD9E2FF),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onError = Color(0xFF690005),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1B1B1F),
    onBackground = Color(0xFFE4E1E6),
    surface = Color(0xFF1B1B1F),
    onSurface = Color(0xFFE4E1E6),
    surfaceVariant = Color(0xFF45464F),
    onSurfaceVariant = Color(0xFFC6C5D0),
    outline = Color(0xFF90909A),
    inverseOnSurface = Color(0xFF1B1B1F),
    inverseSurface = Color(0xFFE4E1E6),
    inversePrimary = Color(0xFF4359A9)
)

private val H2CO3Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

/**
 * H2CO3 Compose theme: mirrors the legacy Material3/Rikka theme with the
 * existing `md_theme_*` palette, Josefin Sans typography and dynamic colors
 * on Android 12+ (same behavior as Theme.H2CO3.DynamicColors).
 */
@Composable
fun H2CO3ComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    localeRevision: Int = H2CO3LocaleState.revision.value,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> H2CO3DarkColors
        else -> H2CO3LightColors
    }
    val baseConfig = LocalConfiguration.current
    val langIndex = remember(localeRevision) { LocaleUtils.getLanguage(context) }
    val themedConfig = remember(baseConfig, langIndex) {
        val copy = Configuration(baseConfig)
        val fallback = if (baseConfig.locales.isEmpty) Locale.getDefault() else baseConfig.locales[0]
        val locale = H2CO3LocaleState.resolveLocale(langIndex, fallback)
        copy.setLocale(locale)
        copy.setLocales(LocaleList(locale))
        copy
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = H2CO3Typography,
        shapes = H2CO3Shapes
    ) {
        CompositionLocalProvider(LocalConfiguration provides themedConfig) {
            key(localeRevision, langIndex) {
                content()
            }
        }
    }
}
