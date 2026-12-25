package org.cluestudy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Same tokens as the web app (clue-study/src/index.css).
val JeopardyBlue = Color(0xFF0A0A5A)
val Gold = Color(0xFFD4AF37)
val Background = Color(0xFF0D0D0D)
val Surface = Color(0xFF1A1A1A)
val Border = Color(0xFF333333)
val TextColor = Color(0xFFF0F0F0)
val TextDim = Color(0xFF9A9A9A)

private val Colors = darkColorScheme(
    primary = Gold,
    onPrimary = Color.Black,
    secondary = Gold,
    onSecondary = Color.Black,
    background = Background,
    onBackground = TextColor,
    surface = Surface,
    onSurface = TextColor,
    surfaceVariant = JeopardyBlue,
    onSurfaceVariant = TextColor,
    outline = Border,
)

/** Always dark, like the web app. */
@Composable
fun ClueStudyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
