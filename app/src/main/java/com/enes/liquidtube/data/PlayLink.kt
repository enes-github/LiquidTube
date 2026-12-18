package com.enes.liquidtube.data

/**
 * "Play in LiquidTube" links from LiquidSurf:
 * https://yilansoft.com/liquidtube/webplayer/play/<kind>/<id>
 *
 * Songs and episodes play now, a station plays live, and podcasts, albums, playlists and artists open
 * their page. Anything else is not a play link (null), so a bad link never plays something wrong: the app just
 * opens on Home ([opensHome]), as docs/PLAY_IN_LIQUIDTUBE.md says for kinds it doesn't know (new ones may come).
 */
object PlayLink {
    enum class Kind { SONG, EPISODE, STATION, PODCAST, ALBUM, PLAYLIST, ARTIST }

    data class Link(val kind: Kind, val id: String) {
        val plays: Boolean get() = kind == Kind.SONG || kind == Kind.EPISODE || kind == Kind.STATION

        /** The page to open for the page kinds, as the collection route wants it; null for the kinds that play. */
        val browseId: String? get() = when (kind) {
            Kind.ARTIST -> id
            Kind.ALBUM -> if (id.startsWith("MPRE")) id else "VL" + id.removePrefix("VL")
            Kind.PLAYLIST -> "VL" + id.removePrefix("VL")
            Kind.PODCAST -> if (id.startsWith("MPSP")) id else "MPSP" + id.removePrefix("VL")
            else -> null
        }
    }

    private const val BASE = "liquidtube/webplayer/play"

    /** Ids are YouTube ids, browse ids, playlist ids or station uuids: letters, digits, '-' and '_'. */
    private val ID = Regex("[A-Za-z0-9_-]{1,128}")

    /**
     * Party, share and together links: .../liquidtube/webplayer/(party|share|together)/<id> as decoded path segments.
     * The id goes into the address of calls made with this phone's sign-in, so only a plain id is accepted: a link
     * like party/..%2F..%2Fsessions must not send the request somewhere else.
     */
    fun session(segments: List<String>): Pair<String, String>? {
        if (segments.size != 4 || segments[0] != "liquidtube" || segments[1] != "webplayer") return null
        val kind = segments[2].takeIf { it == "party" || it == "share" || it == "together" } ?: return null
        val id = segments[3].trim()
        return if (ID.matches(id)) kind to id else null
    }

    /** [path] is the link's path (encoded or not); a query string or fragment on it is ignored. */
    fun parse(path: String?): Link? {
        if (path.isNullOrBlank()) return null
        val clean = path.substringBefore('#').substringBefore('?')
        val parts = clean.split('/').filter { it.isNotEmpty() }.map(::decode)
        if (parts.any { it == null }) return null
        val p = parts.filterNotNull()
        // liquidtube / webplayer / play / <kind> / <id>: nothing more (a trailing slash is fine).
        if (p.size != 5 || p.take(3).joinToString("/") != BASE) return null
        val kind = Kind.entries.firstOrNull { it.name.equals(p[3], ignoreCase = true) } ?: return null
        val id = p[4].trim()
        if (!ID.matches(id)) return null
        return Link(kind, id)
    }

    /**
     * True for a /liquidtube/webplayer/play/... link (the app claims them all) that [parse] can't use: an unknown
     * kind, a missing or bad id. The app opens on Home for it instead of leaving you where you were.
     */
    fun opensHome(path: String?): Boolean {
        if (path == null || parse(path) != null) return false
        val parts = path.substringBefore('#').substringBefore('?').split('/').filter { it.isNotEmpty() }
        return parts.size >= 3 && parts.take(3).joinToString("/") == BASE
    }

    /** Percent-decoding that leaves '+' alone ('+' is not a space in a path); null when it is malformed. */
    private fun decode(s: String): String? {
        if ('%' !in s) return s
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%') {
                if (i + 2 >= s.length) return null
                val b = s.substring(i + 1, i + 3).toIntOrNull(16) ?: return null
                out.write(b); i += 3
            } else {
                out.write(ch.toString().toByteArray(Charsets.UTF_8)); i++
            }
        }
        return out.toString("UTF-8")
    }
}
