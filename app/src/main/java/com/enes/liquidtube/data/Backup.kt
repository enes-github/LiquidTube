package com.enes.liquidtube.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.system.exitProcess

/**
 * Backup and restore of what's yours in LiquidTube: favorites, play counts and Replay
 * stats, Recently Played, settings, search history, what you were listening to and
 * the release history. Not included: your sign-in (sign in again after restoring) and
 * the downloaded music itself (it re-downloads).
 */
object Backup {
    /** The stores worth keeping (SharedPreferences file names). */
    private val STORES = listOf("library", "settings", "search", "session", "new_releases")
    private val json = Json { prettyPrint = false }

    suspend fun export(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val root = buildJsonObject {
                put("app", "LiquidTube")
                // Your downloads: the ones you made, and the Offline Mix's. A restore
                // downloads them again (the mix as automatic, so it keeps updating itself).
                runCatching {
                    val dl = dagger.hilt.android.EntryPointAccessors
                        .fromApplication(context.applicationContext, com.enes.liquidtube.download.DownloadEntryPoint::class.java)
                        .downloadUtil()
                    val auto = dl.autoIds.value
                    val done = dl.downloads.value.values.filter { it.isDone }.map { it.song }
                    val songs = kotlinx.serialization.builtins.ListSerializer(com.enes.innertube.models.SongItem.serializer())
                    put("downloads", json.encodeToJsonElement(songs, done.filter { it.id !in auto }))
                    put("mixDownloads", json.encodeToJsonElement(songs, done.filter { it.id in auto }))
                }
                // Saved lyrics, so they show offline again right after a restore.
                put("lyrics", buildJsonObject {
                    // Lyrics of files on the phone and of stations stay here (their file name is the song id).
                    LyricsStore.exportRaw().filterKeys { !LocalMusic.isLocal(it) }.forEach { (name, text) ->
                        runCatching { json.parseToJsonElement(text) }.getOrNull()?.let { put(name, it) }
                    }
                })
                put("version", 1)
                put("createdAt", System.currentTimeMillis())
                put("stores", buildJsonObject {
                    for (name in STORES) {
                        val stored = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
                        // The backup also goes to the server: no files on the phone or stations in it.
                        val all = if (name == "session") outboundSession(stored) else stored
                        put(name, buildJsonObject {
                            for ((key, value) in all) {
                                val typed = when (value) {
                                    is String -> buildJsonObject { put("t", "s"); put("v", value) }
                                    is Int -> buildJsonObject { put("t", "i"); put("v", value) }
                                    is Long -> buildJsonObject { put("t", "l"); put("v", value) }
                                    is Float -> buildJsonObject { put("t", "f"); put("v", value) }
                                    is Boolean -> buildJsonObject { put("t", "b"); put("v", value) }
                                    is Set<*> -> buildJsonObject {
                                        put("t", "set")
                                        put("v", JsonArray(value.filterIsInstance<String>().map { JsonPrimitive(it) }))
                                    }
                                    else -> null
                                } ?: continue
                                put(key, typed)
                            }
                        })
                    }
                })
            }
            val out = if (uri.scheme == "file") java.io.FileOutputStream(uri.path!!) else context.contentResolver.openOutputStream(uri, "wt")!!
            out.use {
                it.write(json.encodeToString(JsonObject.serializer(), root).toByteArray())
            }
        }
    }

    /**
     * The session store (what was playing, and the music and podcast places) without files on the phone and radio
     * stations. The saved index follows the song it pointed at; a queue or place whose current song is one of them is
     * left out.
     */
    internal fun outboundSession(all: Map<String, *>): Map<String, Any?> {
        val out = all.toMutableMap<String, Any?>()
        fun id(e: kotlinx.serialization.json.JsonElement) = ((e as? JsonObject)?.get("id") as? JsonPrimitive)?.content.orEmpty()
        fun kept(list: List<kotlinx.serialization.json.JsonElement>, index: Int): Pair<List<kotlinx.serialization.json.JsonElement>, Int>? {
            val current = list.getOrNull(index) ?: return null
            if (LocalMusic.isLocal(id(current))) return null
            val rest = list.filterNot { LocalMusic.isLocal(id(it)) }
            return rest to rest.indexOf(current)
        }
        (all["queue"] as? String)?.let { text ->
            val list = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull()
            val index = (all["index"] as? Int) ?: 0
            val result = list?.let { kept(it, index) }
            val flags = (all["queue_flags"] as? String)?.takeIf { list != null && it.length == list.size }
            if (result == null) { out.remove("queue"); out.remove("index"); out.remove("position"); out.remove("queue_flags") }
            else {
                out["queue"] = JsonArray(result.first).toString(); out["index"] = result.second
                // The kind of each entry stays next to its song.
                if (flags != null) out["queue_flags"] = list!!.indices.filterNot { LocalMusic.isLocal(id(list[it])) }.map { flags[it] }.joinToString("")
                else out.remove("queue_flags")
            }
        }
        for (key in listOf("slot_music", "slot_podcast")) {
            val text = all[key] as? String ?: continue
            val slot = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            val songs = (slot?.get("songs") as? JsonArray).orEmpty()
            val index = (slot?.get("index") as? JsonPrimitive)?.content?.toIntOrNull() ?: -1
            val result = kept(songs, index)
            if (slot == null || result == null) out.remove(key)
            else out[key] = JsonObject(slot + mapOf("songs" to JsonArray(result.first), "index" to JsonPrimitive(result.second))).toString()
        }
        return out
    }

    /**
     * Replaces the current data with the backup's. The app restarts afterwards. Everything is read and checked
     * first: a damaged backup fails without changing anything (it used to replace the stores before the broken one).
     */
    suspend fun restore(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            val root = json.parseToJsonElement(text).jsonObject
            // "AppleTube": backups made before the app was renamed.
            require(root["app"]?.jsonPrimitive?.content in setOf("LiquidTube", "AppleTube")) { "Not a LiquidTube backup" }
            val lyrics = root["lyrics"]?.jsonObject?.mapValues { (_, v) -> v.toString() }
            val stores = requireNotNull(root["stores"]) { "No stores in the backup" }.jsonObject
            // Read every value before writing any.
            val staged = stores.filterKeys { it in STORES }.mapValues { (_, entries) ->
                entries.jsonObject.mapNotNull { (key, typed) ->
                    val o = typed.jsonObject
                    val v = o["v"] ?: return@mapNotNull null
                    val value: Any = when (o["t"]?.jsonPrimitive?.content) {
                        "s" -> v.jsonPrimitive.content
                        "i" -> v.jsonPrimitive.content.toInt()
                        "l" -> v.jsonPrimitive.content.toLong()
                        "f" -> v.jsonPrimitive.content.toFloat()
                        "b" -> v.jsonPrimitive.booleanOrNull ?: false
                        "set" -> v.jsonArray.map { it.jsonPrimitive.content }.toSet()
                        else -> return@mapNotNull null
                    }
                    key to value
                }
            }
            // Downloads to fetch again: handed to the download manager on the next start.
            context.getSharedPreferences("downloads_meta", Context.MODE_PRIVATE).edit().apply {
                root["downloads"]?.let { putString("restore_queue", it.toString()) }
                root["mixDownloads"]?.let { putString("restore_mix", it.toString()) }
            }.commit()
            lyrics?.let { LyricsStore.importRaw(it) }
            java.io.File(context.filesDir, "server_sync.json").delete()
            for ((name, entries) in staged) {
                val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                for ((key, value) in entries) {
                    @Suppress("UNCHECKED_CAST")
                    when (value) {
                        is String -> editor.putString(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                        is Set<*> -> editor.putStringSet(key, value as Set<String>)
                    }
                }
                editor.commit()
            }
        }
    }

    /** Start fresh so every store reloads what was just restored. */
    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        val restart = Intent.makeRestartActivityTask(launch.component)
        context.startActivity(restart)
        exitProcess(0)
    }
}
