package com.enes.liquidtube.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.theme.AppTheme

/** The pill's place for [selected] of [count] segments in [inner] width (between 0 and the last segment). */
fun segmentOffset(inner: Dp, count: Int, selected: Int): Dp =
    if (count <= 0) 0.dp else inner / count * selected.coerceIn(0, count - 1)

/**
 * A short choice (2–4 options): a grey track with the accent pill behind the chosen option, sliding to a new one on a
 * soft spring with a light tick. Longer or scrolling lists stay chips. Shared look with LiquidSurf.
 */
@Composable
fun SegmentedControl(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(c.label.copy(alpha = 0.07f)).padding(3.dp),
    ) {
        val n = options.size.coerceAtLeast(1)
        val segment = maxWidth / n
        val x by animateDpAsState(segmentOffset(maxWidth, n, selected), com.enes.liquidtube.ui.theme.Motion.soft(), label = "segmentPill")
        Box(Modifier.offset(x = x).width(segment).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.accent))
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                val chosen = i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                        .selectable(chosen, remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.RadioButton) {
                            if (!chosen) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold),
                        color = if (chosen) Color.White else c.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}
