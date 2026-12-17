package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = SaffronSecondary,
    onSecondary = Color.White,
    secondaryContainer = SaffronContainer,
    onSecondaryContainer = OnSaffronContainer,
    tertiary = GoldTertiary,
    onTertiary = Color.White,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = OnGoldContainer,
    background = WarmIvoryBackground,
    onBackground = DeepCharcoal,
    surface = CardWhite,
    onSurface = DeepCharcoal,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedSlate,
    outline = OutlineStone,
    error = AlertRed,
    onError = Color.White,
    errorContainer = AlertRedContainer,
    onErrorContainer = AlertRed
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = OnEmeraldContainer,
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = EmeraldContainer,
    secondary = DarkSaffronSecondary,
    onSecondary = OnSaffronContainer,
    secondaryContainer = DarkSaffronContainer,
    onSecondaryContainer = SaffronContainer,
    tertiary = GoldContainer,
    onTertiary = OnGoldContainer,
    background = DarkBackground,
    onBackground = Color(0xFFECEFE9),
    surface = DarkSurface,
    onSurface = Color(0xFFECEFE9),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB8C2BC),
    outline = Color(0xFF3E4A44),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF4F0000),
    errorContainer = Color(0xFF701414),
    onErrorContainer = Color(0xFFFFDAD6)
)

val DukaanShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DukaanBookTheme(
    isHindi: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = createAppTypography(isHindi = isHindi),
        shapes = DukaanShapes,
        content = content
    )
}
