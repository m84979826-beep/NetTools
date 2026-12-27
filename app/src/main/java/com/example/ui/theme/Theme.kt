package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.ui.i18n.AppStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.PersianStrings

data class StatusColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val errorContainer: Color
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        success = StatusSuccess,
        successContainer = StatusSuccessContainerDark,
        warning = StatusWarning,
        warningContainer = StatusWarningContainerDark,
        error = StatusError,
        errorContainer = StatusErrorContainerDark
    )
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { PersianStrings }

private val NetToolsDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLow = DarkCard,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.55f),
    error = StatusError,
    onError = Color.White,
    errorContainer = StatusErrorContainerDark,
    onErrorContainer = Color(0xFFFFB3C0)
)

private val NetToolsLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLow = LightCard,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.7f),
    error = StatusError,
    onError = Color.White,
    errorContainer = StatusErrorContainerLight,
    onErrorContainer = Color(0xFF881337)
)

private val NetToolsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NetToolsTheme(
    darkTheme: Boolean,
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NetToolsDarkColorScheme else NetToolsLightColorScheme
    val statusColors = if (darkTheme) {
        StatusColors(
            success = StatusSuccess,
            successContainer = StatusSuccessContainerDark,
            warning = StatusWarning,
            warningContainer = StatusWarningContainerDark,
            error = StatusError,
            errorContainer = StatusErrorContainerDark
        )
    } else {
        StatusColors(
            success = Color(0xFF059669),
            successContainer = StatusSuccessContainerLight,
            warning = Color(0xFFD97706),
            warningContainer = StatusWarningContainerLight,
            error = Color(0xFFE11D48),
            errorContainer = StatusErrorContainerLight
        )
    }
    val strings = if (language == AppLanguage.PERSIAN) PersianStrings else EnglishStrings
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalStatusColors provides statusColors,
        LocalAppStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NetToolsTypography,
            shapes = NetToolsShapes,
            content = content
        )
    }
}
