package com.enes.liquidtube.sync

import com.enes.liquidtube.data.runSuspendCatching
import androidx.compose.foundation.background
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.enes.innertube.InnerTube
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Picking songs for a party, for the host and for guests alike: suggestions from what the people in it like while
 * the box is empty, and results that follow the typing (no need to press search).
 */
internal class PartySongs(private val code: String, private val sync: ServerSync, private val scope: CoroutineScope) {
    var query by mutableStateOf("")
    var results by mutableStateOf(emptyList<SongItem>())
    var suggestions by mutableStateOf(emptyList<Pair<SongItem, List<String>>>())
    var added by mutableStateOf(emptySet<String>())
    var problem by mutableStateOf<String?>(null)
    var searching by mutableStateOf(false)
    private var job: Job? = null

    fun type(text: String) {
        query = text
        job?.cancel()
        if (text.isBlank()) { results = emptyList(); searching = false; return }
        job = scope.launch { delay(350); search() }
    }

    fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        job?.cancel()
        job = scope.launch {
            searching = true
            runSuspendCatching { withContext(Dispatchers.IO) { InnerTube.searchSongs(text) } }
                .onSuccess { results = it.take(25); problem = null }
                .onFailure { problem = tr("Couldn't load songs", "Şarkılar yüklenemedi") }
            searching = false
        }
    }

    suspend fun loadSuggestions() { runCatching { sync.partySuggest(code) }.onSuccess { suggestions = it } }
    fun markAdded(song: SongItem) { added = added + song.id; suggestions = suggestions.filterNot { it.first.id == song.id } }
}

@Composable
internal fun rememberPartySongs(code: String, sync: ServerSync, scope: CoroutineScope) = remember(code) { PartySongs(code, sync, scope) }

/** The search box, then results (or suggestions while it is empty), as rows of a list. */
internal fun LazyListScope.partySongItems(state: PartySongs, onAdd: suspend (SongItem) -> Boolean, scope: CoroutineScope) {
    item(key = "party-search") {
        val c = AppTheme.colors
        BasicTextField(
            value = state.query, onValueChange = { state.type(it) }, singleLine = true,
            textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { state.search() }),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().frosted(androidx.compose.foundation.shape.CircleShape).padding(horizontal = 18.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (state.query.isEmpty()) Text(tr("Search for a song", "Şarkı ara"), style = AppTheme.type.body, color = c.secondaryLabel)
                inner()
            },
        )
    }
    state.problem?.let { p -> item(key = "party-problem") { Status(p) } }
    val typing = state.query.isNotBlank()
    if (!typing && state.suggestions.isNotEmpty()) {
        item(key = "party-sugg-head") {
            Text(tr("Suggested for this party", "Bu parti için öneriler").upperInApp(), style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 2.dp))
        }
        items(state.suggestions, key = { "s-" + it.first.id }) { (song, likedBy) ->
            val note = if (likedBy.size > 1) tr("liked by ", "Beğenenler: ") + likedBy.joinToString(", ") else likedBy.firstOrNull()?.let { tr("%s's favourite", "%s favorisi").format(it) }.orEmpty()
            AddRow(song, song.copy(artists = if (note.isBlank()) song.artists else song.artists + " · " + note), state, onAdd, scope)
        }
    }
    if (typing) {
        if (state.results.isEmpty() && !state.searching) item(key = "party-none") { Status(tr("No songs found.", "Şarkı bulunamadı.")) }
        items(state.results, key = { "r-" + it.id }) { song -> AddRow(song, song, state, onAdd, scope) }
    }
}

@Composable
private fun AddRow(song: SongItem, shown: SongItem, state: PartySongs, onAdd: suspend (SongItem) -> Boolean, scope: CoroutineScope) {
    Line(shown) {
        Spacer(Modifier.width(8.dp))
        val done = song.id in state.added
        Action(if (done) tr("Added", "Eklendi") else tr("Add", "Ekle"), strong = !done) {
            if (!done) scope.launch { if (onAdd(song)) state.markAdded(song) }
        }
    }
}
