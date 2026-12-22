package com.veyra.app.presentation.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun CurrencyFlag(currency: String) {
    Canvas(Modifier.size(24.dp).clip(CircleShape)) {
        val w = size.width
        val h = size.height
        when (currency) {
            "PLN" -> {
                drawRect(Color.White)
                drawRect(Color(0xFFDC143C), Offset(0f, h / 2), Size(w, h / 2))
            }
            "EUR" -> {
                drawRect(Color(0xFF003399))
                repeat(12) {
                    val angle = it * PI / 6
                    drawCircle(
                        Color(0xFFFFCC00),
                        w * .045f,
                        center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (w * .27f),
                    )
                }
            }
            "USD" -> {
                drawRect(Color.White)
                repeat(7) {
                    drawRect(Color(0xFFB22234), Offset(0f, it * 2 * h / 13), Size(w, h / 13))
                }
                drawRect(Color(0xFF3C3B6E), size = Size(w * .52f, h * 7 / 13))
                repeat(12) {
                    drawCircle(
                        Color.White,
                        w * .022f,
                        Offset(w * (.07f + it % 4 * .12f), h * (.10f + it / 4 * .15f)),
                    )
                }
            }
        }
    }
}
