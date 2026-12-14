package com.enes.liquidtube.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.Backgrounds
import com.enes.liquidtube.ui.theme.Wash
import com.enes.liquidtube.ui.theme.tr

/** The server names the categories in English. */
private fun category(name: String) = when (name) {
    "Modern" -> tr("Modern", "Modern")
    "Classic" -> tr("Classic", "Klasik")
    "Deep" -> tr("Deep", "Koyu")
    "Scenes" -> tr("Scenes", "Manzaralar")
    "More" -> tr("More", "Diğer")
    else -> name
}

/**
 * The account's backgrounds, as in LiquidSurf: four to a row under each category's name,
 * with "None" leading the first.
 */
@Composable
fun BackgroundPicker(settings: SettingsStore, modifier: Modifier = Modifier) {
    val chosen by settings.background.collectAsStateWithLifecycle()
    val c = AppTheme.colors
    val groups = Backgrounds.list.sortedBy { it.rank }.groupBy { it.group }.toList()
    Column(modifier.padding(bottom = 6.dp)) {
        groups.forEachIndexed { n, (name, washes) ->
            if (n > 0) HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = c.separator.copy(alpha = 0.5f))
            Text(
                category(name), style = AppTheme.type.callout.copy(fontWeight = FontWeight.SemiBold), color = c.label,
                modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 12.dp),
            )
            val choices: List<Wash?> = if (n == 0) listOf(null) + washes else washes
            // Four to a row (the shared look with LiquidSurf), each tile as wide as a quarter of the card.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 14.dp)) {
                val tile = (maxWidth - 8.dp * 3) / 4
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    choices.chunked(4).forEach { row ->
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { w -> Tile(w, (w?.id ?: "none") == chosen, tile) { settings.setBackground(w?.id ?: "none") } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(wash: Wash?, selected: Boolean, width: androidx.compose.ui.unit.Dp = 80.dp, onClick: () -> Unit) {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val dark = c.background.red + c.background.green + c.background.blue < 1.5f
    Column(Modifier.width(width).bounceClick(pressedScale = 0.94f, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width = width - 8.dp, height = (width - 8.dp) * (102f / 72f)).border(2.dp, if (selected) c.accent else Color.Transparent, RoundedCornerShape(17.dp)).padding(4.dp)) {
            val accent = c.accent
            Box(
                Modifier.fillMaxSize().clip(shape)
                    .background(wash?.let { Backgrounds.base(it, c.background, dark) } ?: c.background)
                    .drawBehind { if (wash != null) with(Backgrounds) { paint(wash, accent, dark) } }
                    .border(0.5.dp, c.separator.copy(alpha = 0.5f), shape),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            wash?.name ?: tr("None", "Yok"),
            style = AppTheme.type.caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) c.label else c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
