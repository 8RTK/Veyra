package com.veyra.app.presentation.fx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.veyra.app.R
import com.veyra.app.data.remote.RatePoint
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.abs

@Composable
internal fun RateChart(points: List<RatePoint>, base: String, quote: String) {
    if (points.isEmpty()) {
        Text(stringResource(R.string.no_rates))
        return
    }
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val values = points.map { it.rate.toBigDecimal() }
    val min = values.min()
    val max = values.max()
    val change =
        (values.last() - values.first())
            .multiply(BigDecimal(100))
            .divide(values.first(), 2, RoundingMode.HALF_EVEN)
    Text(
        "Zmiana: ${if (change.signum() > 0) "+" else ""}${formatFxNumber(change.toPlainString())}%"
    )
    Text(
        "Min ${formatFxNumber(min.toPlainString(), 4)} • Max ${formatFxNumber(max.toPlainString(), 4)}"
    )
    Text(
        "${formatFxDate(points[selected].date)}: 1 $base = ${formatFxNumber(points[selected].rate, 4)} $quote",
        style = MaterialTheme.typography.titleMedium,
    )
    val days = points.map { LocalDate.parse(it.date).toEpochDay() }
    val span = (days.last() - days.first()).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val range = (max - min).takeIf { it.signum() != 0 } ?: BigDecimal.ONE
    fun xPosition(index: Int, width: Float, inset: Float): Float =
        if (points.size == 1) width / 2
        else inset + (days[index] - days.first()).toFloat() / span * (width - 2 * inset)
    fun selectAt(x: Float, width: Float, inset: Float) {
        selected = days.indices.minBy { abs(xPosition(it, width, inset) - x) }
    }
    fun stepSelection(direction: Int): Boolean {
        val next = (selected + direction).coerceIn(points.indices)
        if (next == selected) return false
        selected = next
        return true
    }
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val axisStyle = MaterialTheme.typography.labelSmall
    fun axisValue(value: BigDecimal) =
        formatFxNumber(value.setScale(4, RoundingMode.HALF_EVEN).toPlainString(), 4)
    val midpoint = (min + max).divide(BigDecimal.valueOf(2L))
    Text("Cena 1 $base w $quote", style = axisStyle, color = axisColor)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(200.dp)) {
            if (min != max) {
                Box(
                    Modifier.height(20.dp).align(Alignment.TopEnd),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(axisValue(max), style = axisStyle, color = axisColor)
                }
                Box(
                    Modifier.height(20.dp).align(Alignment.BottomEnd),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(axisValue(min), style = axisStyle, color = axisColor)
                }
            }
            Text(
                axisValue(midpoint),
                Modifier.align(Alignment.CenterEnd),
                style = axisStyle,
                color = axisColor,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(
                Modifier.fillMaxWidth()
                    .height(200.dp)
                    .semantics {
                        contentDescription = "Wykres kursu $base do $quote"
                        stateDescription =
                            "${formatFxDate(points[selected].date)}, ${formatFxNumber(points[selected].rate, 4)} $quote"
                        if (points.size > 1) {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction("Poprzednie notowanie") {
                                        stepSelection(-1)
                                    },
                                    CustomAccessibilityAction("Następne notowanie") {
                                        stepSelection(1)
                                    },
                                )
                        }
                    }
                    .onKeyEvent {
                        if (it.type != KeyEventType.KeyDown) false
                        else
                            when (it.key) {
                                Key.DirectionLeft -> stepSelection(-1)
                                Key.DirectionRight -> stepSelection(1)
                                else -> false
                            }
                    }
                    .focusable(points.size > 1)
                    .pointerInput(points) {
                        detectTapGestures { selectAt(it.x, size.width.toFloat(), 6.dp.toPx()) }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragStart = { selectAt(it.x, size.width.toFloat(), 6.dp.toPx()) },
                            onHorizontalDrag = { pointer, _ ->
                                selectAt(pointer.position.x, size.width.toFloat(), 6.dp.toPx())
                            },
                        )
                    }
                    .pointerInput(points) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (
                                    event.type == PointerEventType.Move ||
                                        event.type == PointerEventType.Enter
                                ) {
                                    event.changes
                                        .firstOrNull { it.type == PointerType.Mouse && !it.pressed }
                                        ?.let {
                                            selectAt(
                                                it.position.x,
                                                size.width.toFloat(),
                                                6.dp.toPx(),
                                            )
                                        }
                                }
                            }
                        }
                    }
            ) {
                val inset = 10.dp.toPx()
                fun position(i: Int) =
                    Offset(
                        xPosition(i, size.width, 6.dp.toPx()),
                        if (max == min) size.height / 2
                        else
                            size.height -
                                inset -
                                values[i]
                                    .subtract(min)
                                    .divide(range, 12, RoundingMode.HALF_EVEN)
                                    .toFloat() * (size.height - 2 * inset),
                    )
                val line =
                    Path().apply {
                        points.indices.forEach { i ->
                            val p = position(i)
                            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                        }
                    }
                if (points.size > 1) {
                    val area =
                        Path().apply {
                            addPath(line)
                            lineTo(position(points.lastIndex).x, size.height)
                            lineTo(position(0).x, size.height)
                            close()
                        }
                    drawPath(
                        area,
                        Brush.verticalGradient(listOf(color.copy(alpha = .25f), Color.Transparent)),
                    )
                    drawPath(line, color, style = Stroke(3.dp.toPx()))
                }
                val grid =
                    if (min == max) listOf(size.height / 2)
                    else listOf(inset, size.height / 2, size.height - inset)
                for (y in grid) {
                    drawLine(color.copy(alpha = .1f), Offset(0f, y), Offset(size.width, y))
                }
                val p = position(selected)
                drawLine(color.copy(alpha = .4f), Offset(p.x, 0f), Offset(p.x, size.height))
                drawCircle(color, 5.dp.toPx(), p)
            }
            if (points.size == 1) {
                Text(
                    formatFxDate(points.first().date),
                    Modifier.align(Alignment.CenterHorizontally),
                    style = axisStyle,
                    color = axisColor,
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatFxDate(points.first().date), style = axisStyle, color = axisColor)
                    if (span >= 2 && points.size > 2) {
                        Text(
                            formatFxDate(LocalDate.ofEpochDay(days.first() + span / 2).toString()),
                            style = axisStyle,
                            color = axisColor,
                        )
                    }
                    Text(formatFxDate(points.last().date), style = axisStyle, color = axisColor)
                }
            }
        }
    }
}
