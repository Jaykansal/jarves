package com.jarvis.s25ultra.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object JarvisColors {
    val VoidBlack = Color(0xFF030712)
    val PanelDark = Color(0xCC0B1120)
    val PanelBorder = Color(0x4400F0FF)
    val ArcCyan = Color(0xFF00F0FF)
    val PlasmaBlue = Color(0xFF38BDF8)
    val NeuralViolet = Color(0xFFA855F7)
    val EmeraldSpeak = Color(0xFF10B981)
    val AmberExec = Color(0xFFF59E0B)
    val CrimsonAlert = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
}

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisColors.ArcCyan,
    secondary = JarvisColors.NeuralViolet,
    tertiary = JarvisColors.AmberExec,
    background = JarvisColors.VoidBlack,
    surface = Color(0xFF0B1120),
    onPrimary = JarvisColors.VoidBlack,
    onBackground = JarvisColors.TextPrimary,
    onSurface = JarvisColors.TextPrimary,
    error = JarvisColors.CrimsonAlert
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        content = content
    )
}
