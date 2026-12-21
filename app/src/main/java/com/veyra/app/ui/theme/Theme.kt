package com.veyra.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

private val VeyraColors =
    darkColorScheme(
        primary = Color(0xFF8CE6D0),
        onPrimary = Color(0xFF092820),
        primaryContainer = Color(0xFF204940),
        onPrimaryContainer = Color(0xFFB4F4DF),
        secondary = Color(0xFF71DECB),
        background = Color(0xFF090F1E),
        surface = Color(0xFF111B30),
        surfaceVariant = Color(0xFF202D46),
        onBackground = Color(0xFFF1F4FF),
        onSurface = Color(0xFFF1F4FF),
        onSurfaceVariant = Color(0xFFB7C2D9),
    )

enum class WalletTheme(val label: String, val palette: ColorScheme) {
    Lagoon("Laguna", VeyraColors),
    Iris(
        "Irys",
        VeyraColors.copy(
            primary = Color(0xFFD4B5FF),
            onPrimary = Color(0xFF301948),
            background = Color(0xFF14101E),
            surface = Color(0xFF211A30),
            surfaceVariant = Color(0xFF342942),
            primaryContainer = Color(0xFF48345C),
            secondary = Color(0xFFBEBBFF),
        ),
    ),
    Amber(
        "Bursztyn",
        VeyraColors.copy(
            primary = Color(0xFFFFC58C),
            onPrimary = Color(0xFF3B2111),
            background = Color(0xFF191410),
            surface = Color(0xFF292019),
            surfaceVariant = Color(0xFF3A3027),
            primaryContainer = Color(0xFF513922),
            secondary = Color(0xFFF3BA9E),
        ),
    ),
}

internal val LocalWalletTheme = staticCompositionLocalOf { WalletTheme.Lagoon }
internal val LocalChooseTheme = staticCompositionLocalOf<(WalletTheme) -> Unit> { {} }

@Composable
fun VeyraTheme(content: @Composable () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("veyra_display", 0)
    var selected by remember {
        mutableStateOf(
            WalletTheme.entries.firstOrNull { it.name == prefs.getString("theme", null) }
                ?: WalletTheme.Lagoon
        )
    }
    val choose: (WalletTheme) -> Unit = { theme ->
        selected = theme
        prefs.edit { putString("theme", theme.name) }
    }
    CompositionLocalProvider(LocalWalletTheme provides selected, LocalChooseTheme provides choose) {
        MaterialTheme(
            colorScheme = selected.palette,
            typography = Typography,
            shapes = Shapes(medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)),
            content = content,
        )
    }
}
