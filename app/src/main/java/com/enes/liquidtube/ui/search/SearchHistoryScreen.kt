package com.enes.liquidtube.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.innertube.models.CollectionType
import com.enes.liquidtube.data.SearchEntry
import com.enes.liquidtube.data.SearchHistory
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.playback.PlayerConnection
import com.enes.liquidtube.ui.components.Artwork
import com.enes.liquidtube.ui.components.EmptyState
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.LocalNavActions
import com.enes.liquidtube.ui.components.NavActions
import com.enes.liquidtube.ui.components.ScreenScaffold
import com.enes.liquidtube.ui.components.appear
import com.enes.liquidtube.ui.components.pressMenu
import com.enes.liquidtube.ui.navigation.PendingNav
import com.enes.liquidtube.ui.navigation.PendingSearch
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** How many recent entries the Search tab shows before "Show more". */
internal const val RECENT_SHOWN = 5

@HiltViewModel
class SearchHistoryViewModel @Inject constructor(private val store: SearchHistory) : ViewModel() {
    val entries = store.entries
    fun remove(e: SearchEntry) = store.remove(e)
    fun clear() = store.clear()
    fun bump(e: SearchEntry) = store.reuse(e)
}

/**
 * Opens whatever a history entry stands for: re-runs a search or genre, opens the artist / album /
 * playlist page, or plays the song. Searches go through [runSearch] so the caller decides how.
 */
internal fun openHistoryEntry(
    entry: SearchEntry,
    bump: (SearchEntry) -> Unit,
    runSearch: (query: String, remember: Boolean) -> Unit,
    connection: PlayerConnection,
    nav: NavActions,
) {
    when (entry) {
        // Run again from the history: it keeps its place there (see SearchHistory.reuse).
        is SearchEntry.Query -> { bump(entry); runSearch(entry.text, false) }
        is SearchEntry.Genre -> categoryNamed(entry.name)?.let {
            bump(entry)
            runSearch(it.query, false)
        }
        is SearchEntry.Collection -> {
            bump(entry)
            nav.openCollection(entry.item.browseId)
        }
        is SearchEntry.Song -> {
            bump(entry)
            connection.playSong(entry.song)
        }
    }
}

/** The Search tab's version of [openHistoryEntry]. */
internal fun openHistoryEntry(entry: SearchEntry, viewModel: SearchViewModel, connection: PlayerConnection, nav: NavActions) =
    openHistoryEntry(entry, viewModel::record, { q, remember -> viewModel.searchNow(q, remember) }, connection, nav)

/** "Show more": a search bar on top that filters everything you ever searched or opened below. */
@Composable
fun SearchHistoryScreen(
    onBack: () -> Unit,
    /** After a search was handed to the Search tab. */
    onRun: () -> Unit,
    viewModel: SearchHistoryViewModel = hiltViewModel(),
) {
    val connection = LocalPlayerConnection.current ?: return
    val nav = LocalNavActions.current
    val keyboard = LocalSoftwareKeyboardController.current
    val c = AppTheme.colors
    val all by viewModel.entries.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("") }

    val shown = remember(all, filter) {
        val q = filter.trim()
        if (q.isEmpty()) all else all.filter { e -> entryText(e).any { it.contains(q, ignoreCase = true) } }
    }

    fun runSearch(query: String, remember: Boolean) {
        keyboard?.hide()
        PendingNav.search.value = PendingSearch(query, remember)
        onRun()
    }

    ScreenScaffold(
        tr("Search History", "Arama Geçmişi"),
        onBack = onBack,
        trailing = {
            if (all.isNotEmpty()) {
                Text(
                    tr("Clear", "Temizle"),
                    style = AppTheme.type.subhead,
                    color = c.accent,
                    modifier = Modifier.clickable {
                        com.enes.liquidtube.ui.components.Confirm.ask(tr("Clear search history?", "Arama geçmişi temizlensin mi?"), tr("Everything you searched for is removed, here and on your other devices.", "Aradığınız her şey burada ve diğer cihazlarınızda silinir."), tr("Clear", "Temizle")) { viewModel.clear() }
                    }.padding(6.dp),
                )
            }
        },
    ) {
        item(key = "field") {
            HistoryField(
                value = filter,
                onValueChange = { filter = it },
                // Enter on text that isn't in the list is a real search for it.
                onSearch = { if (filter.isNotBlank()) runSearch(filter.trim(), true) else keyboard?.hide() },
                modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp),
            )
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                if (all.isEmpty()) {
                    EmptyState(Icons.Rounded.History, tr("No History Yet", "Henüz Geçmiş Yok"), tr("Things you search for and open will show up here.", "Aradığınız ve açtığınız şeyler burada görünür."))
                } else {
                    EmptyState(Icons.Rounded.SearchOff, tr("No Matches", "Eşleşme Yok"), tr("Press search to look for it instead.", "Bunun yerine aramak için arama tuşuna basın."))
                }
            }
        } else {
            itemsIndexed(shown, key = { _, e -> "all-${e.key}" }) { i, entry ->
                HistoryEntryRow(
                    entry,
                    showDivider = i != shown.lastIndex,
                    onClick = {
                        keyboard?.hide()
                        openHistoryEntry(entry, viewModel::bump, ::runSearch, connection, nav)
                    },
                    onRemove = { viewModel.remove(entry) },
                    modifier = Modifier.appear(i.coerceAtMost(8)),
                )
            }
        }
    }
}

private fun entryText(e: SearchEntry): List<String> = when (e) {
    is SearchEntry.Query -> listOf(e.text)
    is SearchEntry.Collection -> listOfNotNull(e.item.title, e.item.subtitle)
    is SearchEntry.Song -> listOfNotNull(e.song.title, e.song.artists)
    is SearchEntry.Genre -> listOfNotNull(categoryNamed(e.name)?.name, e.name)
}

@Composable
private fun HistoryField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (c.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.055f))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(tr("Search your history", "Geçmişte ara"), style = AppTheme.type.body, color = c.secondaryLabel, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = AppTheme.type.body.copy(color = c.label),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close, tr("Clear", "Temizle"),
                tint = c.secondaryLabel,
                modifier = Modifier.size(20.dp).clickable { onValueChange("") },
            )
        }
    }
}

/**
 * One history entry: artwork (round for artists), name, what it is, and a small × to forget it.
 * Plain searches get a clock; genres get their own gradient chip.
 */
@Composable
internal fun HistoryEntryRow(
    entry: SearchEntry,
    showDivider: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A song in the history swipes like any song row: right adds to the queue, left plays next (menu on long press).
    if (entry is SearchEntry.Song) com.enes.liquidtube.ui.components.SwipeToQueue(entry.song, modifier) {
        HistoryEntryRowBody(entry, showDivider, onClick, onRemove, Modifier)
    } else HistoryEntryRowBody(entry, showDivider, onClick, onRemove, modifier)
}

@Composable
private fun HistoryEntryRowBody(
    entry: SearchEntry,
    showDivider: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier,
) {
    val c = AppTheme.colors
    val menus = com.enes.liquidtube.ui.components.LocalMenus.current
    val title: String
    val subtitle: String?
    when (entry) {
        is SearchEntry.Query -> { title = entry.text; subtitle = tr("Search", "Arama") }
        is SearchEntry.Genre -> {
            val cat = categoryNamed(entry.name)
            title = cat?.name ?: entry.name
            subtitle = tr("Genre", "Tür")
        }
        is SearchEntry.Song -> { title = entry.song.title; subtitle = tr("Song", "Şarkı") + " · " + entry.song.artists }
        is SearchEntry.Collection -> {
            title = entry.item.title
            val kind = when (entry.item.type) {
                CollectionType.ARTIST -> tr("Artist", "Sanatçı")
                CollectionType.ALBUM -> tr("Album", "Albüm")
                CollectionType.PLAYLIST -> tr("Playlist", "Çalma Listesi")
                CollectionType.PODCAST -> tr("Podcast", "Podcast")
            }
            subtitle = if (entry.item.type == CollectionType.ARTIST) kind else listOfNotNull(kind, entry.item.subtitle).joinToString(" · ")
        }
    }

    Row(
        modifier
            .fillMaxWidth()
            .pressMenu(
                onClick = onClick,
                menu = when (entry) {
                    is SearchEntry.Song -> ({ menus?.song(entry.song) })
                    is SearchEntry.Collection -> ({ menus?.collection(entry.item) })
                    else -> null
                },
                highlight = true,
            )
            .padding(start = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (entry) {
            is SearchEntry.Collection -> Artwork(
                entry.item.thumbnailUrl, Modifier.size(46.dp),
                corner = if (entry.item.type == CollectionType.ARTIST) 23.dp else 6.dp, small = true,
            )
            is SearchEntry.Song -> Artwork(com.enes.liquidtube.playback.knownCover(entry.song), Modifier.size(46.dp), corner = 6.dp, small = true)
            is SearchEntry.Genre -> {
                val cat = categoryNamed(entry.name)
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(cat?.colors ?: listOf(c.fill, c.fill))),
                    contentAlignment = Alignment.Center,
                ) {
                    cat?.let { Icon(it.icon, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                }
            }
            is SearchEntry.Query -> Box(
                Modifier.size(46.dp).clip(CircleShape).background(c.fill),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.History, null, tint = c.secondaryLabel, modifier = Modifier.size(22.dp)) }
        }
        Spacer(Modifier.width(13.dp))
        Box(Modifier.weight(1f).height(60.dp), contentAlignment = Alignment.CenterStart) {
            Column {
                Text(title, style = AppTheme.type.callout, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = AppTheme.type.subhead.copy(fontSize = 14.sp), color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (showDivider) HorizontalDivider(Modifier.align(Alignment.BottomStart), thickness = 0.5.dp, color = c.separator)
        }
        Icon(
            Icons.Rounded.Close, tr("Remove", "Kaldır"),
            tint = c.tertiaryLabel,
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove)
                .padding(8.dp),
        )
    }
}
