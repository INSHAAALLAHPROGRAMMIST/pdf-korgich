package uz.pdfkorgich.ilova.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import uz.pdfkorgich.ilova.ToolGroup

/*
 * Ilova belgisi: qizil (#C2372D) asos, iliq oq varaq, sariq (#FFD34D) nuqta.
 * Hamma matn juftlari WCAG AA (>= 4.5:1) ga tekşirilgan; asboblar plitkalari uçun
 * to'rt guruh bir xil to'yinganlikda: qizil, ko'k, qahrabo, yaşil.
 */

val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFFC2372D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDAD4),
    onPrimaryContainer = Color(0xFF410002),
    inversePrimary = Color(0xFFFFB4A9),
    secondary = Color(0xFF77574F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD4),
    onSecondaryContainer = Color(0xFF2C1512),
    tertiary = Color(0xFF6B5E00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE17A),
    onTertiaryContainer = Color(0xFF211B00),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF201A19),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF201A19),
    surfaceVariant = Color(0xFFF5DDDA),
    onSurfaceVariant = Color(0xFF534341),
    surfaceTint = Color(0xFFC2372D),
    inverseSurface = Color(0xFF362F2E),
    inverseOnSurface = Color(0xFFFBEEEB),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF7A6865),
    outlineVariant = Color(0xFFD8C2BE),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF8F6),
    surfaceDim = Color(0xFFE8D6D3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF0ED),
    surfaceContainer = Color(0xFFFCEAE6),
    surfaceContainerHigh = Color(0xFFF7E4E0),
    surfaceContainerHighest = Color(0xFFF1DEDA),
)

val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFFFB4A9),
    onPrimary = Color(0xFF690003),
    primaryContainer = Color(0xFF93000A),
    onPrimaryContainer = Color(0xFFFFDAD6),
    inversePrimary = Color(0xFFC2372D),
    secondary = Color(0xFFE7BDB6),
    onSecondary = Color(0xFF442925),
    secondaryContainer = Color(0xFF5D3F3B),
    onSecondaryContainer = Color(0xFFFFDAD4),
    tertiary = Color(0xFFFFD34D),
    onTertiary = Color(0xFF3A3000),
    tertiaryContainer = Color(0xFF544600),
    onTertiaryContainer = Color(0xFFFFE17A),
    background = Color(0xFF201A19),
    onBackground = Color(0xFFEDE0DD),
    surface = Color(0xFF201A19),
    onSurface = Color(0xFFEDE0DD),
    surfaceVariant = Color(0xFF534341),
    onSurfaceVariant = Color(0xFFD8C2BE),
    surfaceTint = Color(0xFFFFB4A9),
    inverseSurface = Color(0xFFEDE0DD),
    inverseOnSurface = Color(0xFF362F2E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFFA08C89),
    outlineVariant = Color(0xFF534341),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF433836),
    surfaceDim = Color(0xFF181211),
    surfaceContainerLowest = Color(0xFF140D0C),
    surfaceContainerLow = Color(0xFF281E1D),
    surfaceContainer = Color(0xFF2C2221),
    surfaceContainerHigh = Color(0xFF372C2B),
    surfaceContainerHighest = Color(0xFF423736),
)

/**
 * Asboblar plitkasi ranglari: [container] — plitka foni, [onContainer] — matn,
 * [accent] — ikonka doirasi va guruh belgisi, [onAccent] — doira ichidagi ikonka.
 */
@Immutable
class ToolPalette(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val onAccent: Color,
)

private val LightPages = ToolPalette(Color(0xFFFFE3DE), Color(0xFF5C0F09), Color(0xFFB3261E), Color(0xFFFFFFFF))
private val LightImages = ToolPalette(Color(0xFFD9E6FF), Color(0xFF0B2A66), Color(0xFF2557B8), Color(0xFFFFFFFF))
private val LightMarks = ToolPalette(Color(0xFFFFEBB8), Color(0xFF4A3200), Color(0xFF8A5A00), Color(0xFFFFFFFF))
private val LightFiles = ToolPalette(Color(0xFFD3F0DC), Color(0xFF0B3B1F), Color(0xFF1F7A45), Color(0xFFFFFFFF))

private val DarkPages = ToolPalette(Color(0xFF4A1E1A), Color(0xFFFFDAD4), Color(0xFFFFB4A9), Color(0xFF4A0E09))
private val DarkImages = ToolPalette(Color(0xFF1D3763), Color(0xFFD9E6FF), Color(0xFFA9C7FF), Color(0xFF0B2A66))
private val DarkMarks = ToolPalette(Color(0xFF4A3A0A), Color(0xFFFFE8B0), Color(0xFFF2C14E), Color(0xFF3A2A00))
private val DarkFiles = ToolPalette(Color(0xFF1B4A2E), Color(0xFFCFF0DA), Color(0xFF8ED6A8), Color(0xFF0B3B1F))

fun toolPalette(group: ToolGroup, dark: Boolean): ToolPalette = when (group) {
    ToolGroup.Pages -> if (dark) DarkPages else LightPages
    ToolGroup.Images -> if (dark) DarkImages else LightImages
    ToolGroup.Marks -> if (dark) DarkMarks else LightMarks
    ToolGroup.Files -> if (dark) DarkFiles else LightFiles
}
