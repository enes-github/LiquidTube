package com.enes.liquidtube.sync

import android.content.Context
import android.widget.Toast
import com.enes.innertube.models.SongItem
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The party this phone is in as a guest, so any song menu can say "Add to queue in <party>". */
data class ActiveParty(val code: String, val name: String)

/** Where a swipe-to-add (and the menu's "Add to queue") sends a song right now. */
enum class SwipeTarget { Session, OwnQueue }

object PartyState {
    private val _active = MutableStateFlow<ActiveParty?>(null)
    val active: StateFlow<ActiveParty?> = _active.asStateFlow()

    private var context: Context? = null
    private var save: (ActiveParty?) -> Unit = {}
    private var send: (suspend (String, SongItem) -> Int)? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Called once by ServerSync: the saved party, how to save it, and how a song is sent to a party. */
    /** [send] answers with 200 when it worked, otherwise the server's error code (0: no connection). */
    fun init(app: Context, saved: ActiveParty?, save: (ActiveParty?) -> Unit, send: suspend (String, SongItem) -> Int) {
        context = app.applicationContext; this.save = save; this.send = send; _active.value = saved
    }

    fun join(party: ActiveParty) { _active.value = party; save(party) }
    fun leave() { _active.value = null; save(null) }

    /**
     * Songs go to the session's queue only while you are in one, and only real songs: a podcast episode or a file on the phone
     * never leaves it. Once the session ends or you leave, this answers [SwipeTarget.OwnQueue] again.
     */
    fun swipeTarget(song: SongItem, isLocal: Boolean): SwipeTarget =
        if (_active.value != null && !song.episode && !isLocal) SwipeTarget.Session else SwipeTarget.OwnQueue

    /** The one answer that takes you out of a session is the server saying it is gone (404). */
    internal fun endsSession(code: Int) = code == 404
    /** After a song was sent: a session that is gone is left, so the swipe goes back to the phone's own queue. */
    internal fun settle(code: Int) { if (endsSession(code)) leave() }

    fun toast(text: String) { context?.let { Toast.makeText(it, text, Toast.LENGTH_SHORT).show() } }

    /** Sends [song] to the party's queue (the host's player) from anywhere in the app, and says how it went. */
    fun addAsync(song: SongItem) {
        val party = _active.value ?: return
        scope.launch {
            val result = runCatching { send?.invoke(party.code, song) ?: 0 }.getOrDefault(0)
            settle(result)
            when (result) {
                200 -> toast(tr("Added to the queue in %s", "%s partisinin sırasına eklendi").format(party.name))
                404 -> toast(tr("The party has ended", "Parti sona erdi"))
                409 -> toast(tr("The host's player is offline", "Ev sahibinin oynatıcısı çevrimdışı"))
                403 -> toast(tr("The host has to say yes first", "Önce ev sahibi onaylamalı"))
                429 -> toast(tr("Slow down a little", "Biraz yavaşlayın"))
                else -> toast(tr("Couldn't add. Try again.", "Eklenemedi. Tekrar deneyin."))
            }
        }
    }
}
