package br.ora5maps.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = Ora5Colors.Red,
    onPrimary = Ora5Colors.Surface,
    primaryContainer = Ora5Colors.RedTint,
    onPrimaryContainer = Ora5Colors.RedDark,
    secondary = Ora5Colors.Green,
    onSecondary = Ora5Colors.Surface,
    tertiary = Ora5Colors.Blue,
    background = Ora5Colors.Bg,
    onBackground = Ora5Colors.Text,
    surface = Ora5Colors.Surface,
    onSurface = Ora5Colors.Text,
    surfaceVariant = Ora5Colors.Bg,
    onSurfaceVariant = Ora5Colors.Muted,
    outline = Ora5Colors.Border,
    outlineVariant = Ora5Colors.Border,
    error = Ora5Colors.RedDark,
)

/** Tema claro do Ora5Maps. */
@Composable
fun Ora5Theme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, typography = Ora5Typography, content = content)
}
