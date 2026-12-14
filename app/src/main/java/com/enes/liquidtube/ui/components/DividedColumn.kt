package com.enes.liquidtube.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Where the lines go: between visible (non-empty) children, at the top of every one but the first. */
fun dividerPositions(heights: List<Int>): List<Int> {
    var y = 0
    var seen = false
    val out = ArrayList<Int>()
    for (h in heights) {
        if (h > 0) { if (seen) out += y; seen = true }
        y += h
    }
    return out
}

/** A column that draws a thin line between its rows (children that take no height get none). */
@Composable
fun DividedColumn(modifier: Modifier = Modifier, color: Color, inset: Dp = 16.dp, thickness: Dp = 0.5.dp, content: @Composable () -> Unit) {
    val lines = remember { IntArray(64) }
    val count = remember { intArrayOf(0) }
    Layout(
        content = content,
        modifier = modifier.drawWithContent {
            drawContent()
            val t = thickness.toPx().coerceAtLeast(1f)
            for (i in 0 until count[0]) {
                val y = lines[i].toFloat()
                drawLine(color, Offset(inset.toPx(), y), Offset(size.width, y), strokeWidth = t)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val width = placeables.maxOfOrNull { it.width }?.coerceAtLeast(constraints.minWidth) ?: constraints.minWidth
        val height = placeables.sumOf { it.height }.coerceIn(constraints.minHeight, constraints.maxHeight)
        val at = dividerPositions(placeables.map { it.height })
        count[0] = at.size.coerceAtMost(lines.size)
        for (i in 0 until count[0]) lines[i] = at[i]
        layout(width, height) {
            var y = 0
            placeables.forEach { it.placeRelative(0, y); y += it.height }
        }
    }
}
