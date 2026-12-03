package com.yoshi0311.mealplan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** M3 colorScheme에 없는 앱 전용 색 */
data class MealColors(val cell: Color, val today: Color, val card: Color, val mute: Color, val line: Color, val out: Color, val home: Color, val memo: Color)

val LocalMealColors = staticCompositionLocalOf {
    MealColors(CellLight, TodayLight, CardLight, MuteLight, LineLight, OutLight, HomeLight, MemoLight)
}

private val DarkColorScheme = darkColorScheme(
    primary = GreenDark, onPrimary = Color(0xFF0E2A0F), background = BgDark, surface = BgDark,
    onBackground = FgDark, onSurface = FgDark, surfaceVariant = CellDark, onSurfaceVariant = MuteDark, outline = LineDark,
    primaryContainer = TodayDark, onPrimaryContainer = GreenDark, secondaryContainer = TodayDark, onSecondaryContainer = GreenDark,
    surfaceContainer = CellDark, surfaceContainerLow = CardDark, surfaceContainerHigh = CellDark,
)
private val LightColorScheme = lightColorScheme(
    primary = GreenLight, onPrimary = Color.White, background = BgLight, surface = BgLight,
    onBackground = FgLight, onSurface = FgLight, surfaceVariant = CellLight, onSurfaceVariant = MuteLight, outline = LineLight,
    primaryContainer = TodayLight, onPrimaryContainer = GreenLight, secondaryContainer = TodayLight, onSecondaryContainer = GreenLight,
    surfaceContainer = CellLight, surfaceContainerLow = CardLight, surfaceContainerHigh = CellLight,
)

@Composable
fun MyApplicationTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val meal = if (darkTheme) MealColors(CellDark, TodayDark, CardDark, MuteDark, LineDark, OutDark, HomeDark, MemoDark)
    else MealColors(CellLight, TodayLight, CardLight, MuteLight, LineLight, OutLight, HomeLight, MemoLight)
    androidx.compose.runtime.CompositionLocalProvider(LocalMealColors provides meal) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme, typography = Typography, content = content)
    }
}
