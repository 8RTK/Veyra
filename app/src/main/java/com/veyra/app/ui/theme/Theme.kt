package com.veyra.app.ui.theme
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VeyraColors = darkColorScheme(
    primary = Color(0xFFA5BAFF), onPrimary = Color(0xFF13204B),
    primaryContainer = Color(0xFF233C78), secondary = Color(0xFF71DECB),
    background = Color(0xFF090F1E), surface = Color(0xFF111B30),
    surfaceVariant = Color(0xFF202D46), onBackground = Color(0xFFF1F4FF),
    onSurface = Color(0xFFF1F4FF), onSurfaceVariant = Color(0xFFB7C2D9)
)
@Composable
fun VeyraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = VeyraColors, typography = Typography,
        shapes = Shapes(medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)),
        content = content)
}
