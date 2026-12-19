package io.github.hrvergilyogurt.sinonexus.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SinoBgDark = Color(0xFF070B14)
val SinoBgPanel = Color(0xFF0D1526)
val SinoBgCard = Color(0xFF131E33)
val SinoBgCardHover = Color(0xFF1A2844)
val SinoBorder = Color(0xFF243453)
val SinoBlue = Color(0xFF3B82F6)
val SinoBlueBg = Color(0x293B82F6)
val SinoCyan = Color(0xFF06B6D4)
val SinoEmerald = Color(0xFF10B981)
val SinoAmber = Color(0xFFF59E0B)
val SinoRed = Color(0xFFEF4444)
val SinoTextMain = Color(0xFFF1F5F9)
val SinoTextSub = Color(0xFF94A3B8)
val SinoTextMuted = Color(0xFF64748B)

private val SinoDarkColorScheme = darkColorScheme(
    primary = SinoBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1D355E),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = SinoCyan,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = SinoBgCard,
    onSecondaryContainer = SinoTextMain,
    background = SinoBgDark,
    onBackground = SinoTextMain,
    surface = SinoBgPanel,
    onSurface = SinoTextMain,
    surfaceVariant = SinoBgCard,
    onSurfaceVariant = SinoTextSub,
    surfaceContainer = SinoBgPanel,
    surfaceContainerHigh = SinoBgCard,
    surfaceContainerHighest = SinoBgCardHover,
    outline = SinoBorder,
    outlineVariant = Color(0xFF1B2840),
    error = SinoRed,
    onError = Color.White
)

@Composable
fun SinoNexusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SinoDarkColorScheme,
        content = content
    )
}
