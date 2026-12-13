package com.screenrhythm.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.screenrhythm.app.data.AppCategory
import com.screenrhythm.app.data.Tone

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7DD3C0),
    onPrimary = Color(0xFF06201B),
    primaryContainer = Color(0xFF16352F),
    onPrimaryContainer = Color(0xFFB6F2E4),
    secondary = Color(0xFFF2B880),
    onSecondary = Color(0xFF2A1B08),
    secondaryContainer = Color(0xFF3A2A17),
    onSecondaryContainer = Color(0xFFFFDCC0),
    tertiary = Color(0xFFA5B4FC),
    onTertiary = Color(0xFF111A3D),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1E262F),
    onSurfaceVariant = Color(0xFFA9B4C0),
    outline = Color(0xFF36434F),
    outlineVariant = Color(0xFF2A343E),
    error = Color(0xFFE57373),
    onError = Color(0xFF2A0A0A)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFEFE8),
    onPrimaryContainer = Color(0xFF08322D),
    secondary = Color(0xFF9A5B1E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE1C2),
    onSecondaryContainer = Color(0xFF331A00),
    tertiary = Color(0xFF4655A8),
    onTertiary = Color.White,
    background = Color(0xFFF6F7F4),
    onBackground = Color(0xFF1A1F24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1F24),
    surfaceVariant = Color(0xFFEDF1EE),
    onSurfaceVariant = Color(0xFF5C6670),
    outline = Color(0xFFC3CCC7),
    outlineVariant = Color(0xFFDCE3DF),
    error = Color(0xFFB3261E),
    onError = Color.White
)

fun categoryColor(category: AppCategory): Color = Color(category.tint)

fun toneColor(tone: Tone): Color = when (tone) {
    Tone.GOOD -> Color(0xFF5ED3B4)
    Tone.STEADY -> Color(0xFF8FB8FF)
    Tone.WARN -> Color(0xFFF2B880)
    Tone.ALERT -> Color(0xFFE57373)
}

@Composable
fun ScreenRhythmTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
