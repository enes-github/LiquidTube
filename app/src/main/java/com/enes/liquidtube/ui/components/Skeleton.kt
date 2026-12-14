package com.enes.liquidtube.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.sync.shimmer

/** A grey shape with the soft moving light (still when not on screen): the parts of a skeleton. */
@Composable
fun SkeletonBlock(width: Dp, height: Dp, corner: Dp = 6.dp, modifier: Modifier = Modifier) =
    Box(modifier.size(width, height).clip(RoundedCornerShape(corner)).shimmer())

/** Rows shaped like song or station rows (artwork, two lines), shown while a list loads instead of a spinner. */
@Composable
fun SkeletonRows(count: Int = 6, art: Dp = 52.dp) {
    Column(Modifier.testTag("skeleton-rows")) {
        repeat(count) { i ->
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(art, art, corner = 8.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    SkeletonBlock(if (i % 2 == 0) 170.dp else 130.dp, 13.dp)
                    Spacer(Modifier.height(8.dp))
                    SkeletonBlock(if (i % 3 == 0) 90.dp else 120.dp, 10.dp)
                }
            }
        }
    }
}

/** Shelves shaped like the real ones (a title, then a row of square cards), for pages that load from the network. */
@Composable
fun SkeletonShelves(shelves: Int = 3, card: Dp = 150.dp) {
    Column(Modifier.testTag("skeleton-shelves")) {
        repeat(shelves) {
            SkeletonBlock(140.dp, 16.dp, modifier = Modifier.padding(start = Gutter, top = 18.dp, bottom = 10.dp))
            Row(Modifier.padding(start = Gutter)) {
                repeat(3) {
                    Column(Modifier.width(card)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).shimmer())
                        Spacer(Modifier.height(8.dp))
                        SkeletonBlock(card * 0.8f, 11.dp)
                        Spacer(Modifier.height(6.dp))
                        SkeletonBlock(card * 0.5f, 10.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
    }
}
