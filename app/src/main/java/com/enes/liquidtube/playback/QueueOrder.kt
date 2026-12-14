package com.enes.liquidtube.playback

/**
 * Where a song the listener picked goes in the queue: after everything already picked, before every song the
 * automatic queue (radio, similar songs) added. The listener's choices always play first, in the order they
 * were made; automatic songs only come after.
 */
object QueueOrder {
    /** [auto] is one flag per queue item; the new song goes at the returned index. */
    fun insertAfterChosen(auto: List<Boolean>, current: Int): Int {
        for (i in current + 1 until auto.size) if (auto[i]) return i
        return auto.size
    }

    /**
     * In a party each person's songs stay together: the host's on top, then everybody else's in the order they first
     * added something, and the automatic songs after all of them. [by] is who added each item (null: the host),
     * [who] is the one adding now.
     */
    fun partyIndex(by: List<String?>, auto: List<Boolean>, current: Int, who: String?): Int =
        partyIndex(by, auto, auto.map { !it }, current, who)

    /**
     * The same, when it is known which items were picked (Play Next, Add to Queue, a guest's add) as opposed to the rest
     * of the playlist the party started with: the picks play right after the current song, ahead of that playlist.
     */
    fun partyIndex(by: List<String?>, auto: List<Boolean>, picked: List<Boolean>, current: Int, who: String?): Int {
        var end = current + 1
        while (end < auto.size && picked[end] && !auto[end]) end++
        var last = -1
        for (i in current + 1 until end) if (by[i] == who) last = i
        if (last >= 0) return last + 1          // already has a group: its end
        return if (who == null) current + 1 else end   // the host starts at the top, a new guest after everyone
    }
}
