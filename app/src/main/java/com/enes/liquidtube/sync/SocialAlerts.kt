package com.enes.liquidtube.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.enes.liquidtube.MainActivity
import com.enes.liquidtube.R
import com.enes.liquidtube.data.SettingsStore
import com.enes.liquidtube.ui.theme.AppLanguage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.TimeUnit

/**
 * Notifications about friends: a request, an accepted request, an invitation to a playlist, someone joining it or
 * adding songs. There is no Google push here: the phone asks our server every so often (as often as Android allows
 * a background job to run) and shows what is new. The same notices make the dot on the friends button.
 */
object SocialAlerts {
    private const val WORK = "social-alerts"
    private const val CHANNEL = "social"
    private const val PREFS = "social_alerts"

    fun init(context: Context) {
        val request = PeriodicWorkRequestBuilder<SocialWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** One look at the server; returns how many notifications it raised. */
    suspend fun check(context: Context): Int {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, SocialEntryPoint::class.java)
        val sync = entry.serverSync()
        if (!sync.status.value.signedIn) { forget(context); return 0 }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Counting goes on even with the alerts off, so turning them on does not bring back old news. The very first
        // look (just signed in) still shows what happened in the last half hour, so nothing fresh is missed.
        val last = prefs.getString("last", null)
        val reply = sync.notices(last ?: "0")
        val seen = reply["last"]?.prim?.content ?: last ?: "0"
        val freshSince = System.currentTimeMillis() - 30 * 60_000
        val notices = (reply["notices"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .filter { last != null || (it["at"]?.prim?.content?.toLongOrNull() ?: 0L) > freshSince }
        prefs.edit().putString("last", seen).apply()
        if (!entry.settings().socialAlerts.value) return 0
        var shown = 0
        for (n in notices) if (show(context, n)) shown++
        return shown
    }

    /** Signed out: the next account starts from now. */
    private fun forget(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("last").apply() }

    private fun show(context: Context, n: JsonObject): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val id = n["id"]?.prim?.intOrNull ?: return false
        val kind = n["kind"]?.prim?.content ?: return false
        val text = Words.text(AppLanguage.effective, kind, n["by"]?.prim?.content.orEmpty(), n["title"]?.prim?.content.orEmpty(), n["n"]?.prim?.intOrNull ?: 1) ?: return false
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, Words.channel(AppLanguage.effective), NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_FRIENDS, kind.startsWith("friend") || kind == "party_invited" || kind == "party_accepted" || kind.startsWith("group_"))
            .putExtra(MainActivity.EXTRA_OPEN_PARTY, kind == "party_request")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(Words.title(AppLanguage.effective, kind))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setGroup(CHANNEL)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
        return true
    }
}

/** The wording, in the four languages of the app (a background job cannot count on the screens' language files). */
object Words {
    /** What happened, in a few words: the title of the notification. */
    fun title(lang: String, kind: String): String = when (lang.take(2)) {
        "tr" -> when (kind) { "friend_request" -> "Arkadaşlık isteği"; "friend_accepted" -> "İstek kabul edildi"; "collab_invited" -> "Liste daveti"; "collab_joined" -> "Listene biri katıldı"; "party_invited" -> "Parti daveti"; "party_request" -> "Katılma isteği"; "party_accepted" -> "Partiye girdin"; "group_invited" -> "Grup oturumu daveti"; "group_request" -> "Katılma isteği"; "group_accepted" -> "Oturuma girdin"; else -> "Ortak listede yeni şarkılar" }
        "de" -> when (kind) { "friend_request" -> "Freundschaftsanfrage"; "friend_accepted" -> "Anfrage angenommen"; "collab_invited" -> "Playlist-Einladung"; "collab_joined" -> "Neues Mitglied in deiner Playlist"; "party_invited" -> "Party-Einladung"; "party_request" -> "Beitrittsanfrage"; "party_accepted" -> "Du bist in der Party"; "group_invited" -> "Einladung zur Gruppensitzung"; "group_request" -> "Beitrittsanfrage"; "group_accepted" -> "Du bist in der Sitzung"; else -> "Neue Songs in einer geteilten Playlist" }
        "es" -> when (kind) { "friend_request" -> "Solicitud de amistad"; "friend_accepted" -> "Solicitud aceptada"; "collab_invited" -> "Invitación a una lista"; "collab_joined" -> "Alguien se unió a tu lista"; "party_invited" -> "Invitación a una fiesta"; "party_request" -> "Solicitud para unirse"; "party_accepted" -> "Ya estás en la fiesta"; "group_invited" -> "Invitación a una sesión de grupo"; "group_request" -> "Solicitud para unirse"; "group_accepted" -> "Ya estás en la sesión"; else -> "Canciones nuevas en una lista compartida" }
        else -> when (kind) { "friend_request" -> "Friend request"; "friend_accepted" -> "Friend request accepted"; "collab_invited" -> "Playlist invitation"; "collab_joined" -> "Someone joined your playlist"; "party_invited" -> "Party invitation"; "party_request" -> "Join request"; "party_accepted" -> "You're in the party"; "group_invited" -> "Group session invitation"; "group_request" -> "Join request"; "group_accepted" -> "You're in the session"; else -> "New songs in a shared playlist" }
    }

    fun channel(lang: String) = when (lang.take(2)) { "tr" -> "Arkadaşlar ve listeler"; "de" -> "Freunde und Listen"; "es" -> "Amigos y listas"; else -> "Friends and playlists" }

    fun text(lang: String, kind: String, by: String, title: String, n: Int): String? = when (lang.take(2)) {
        "tr" -> when (kind) {
            "friend_request" -> "$by sana arkadaşlık isteği gönderdi"
            "friend_accepted" -> "$by arkadaşlık isteğini kabul etti"
            "collab_invited" -> "$by seni “$title” listesine davet etti"
            "collab_joined" -> "$by, “$title” listesine katıldı"
            "collab_added" -> if (n > 1) "$by, “$title” listesine $n şarkı ekledi" else if (n == 1) "$by, “$title” listesine bir şarkı ekledi" else "$by, “$title” listesine şarkılar ekledi"
            "party_invited" -> "$by seni “$title” partisine davet etti"
            "party_request" -> "$by, “$title” partine katılmak istiyor"
            "party_accepted" -> "$by onayladı: “$title” partisindesin"
            "group_invited" -> "$by seni “$title” grup oturumuna davet etti"
            "group_request" -> "$by, “$title” grup oturumuna katılmak istiyor"
            "group_accepted" -> "$by onayladı: “$title” oturumundasın"
            else -> null
        }
        "de" -> when (kind) {
            "friend_request" -> "$by hat dir eine Freundschaftsanfrage geschickt"
            "friend_accepted" -> "$by hat deine Anfrage angenommen"
            "collab_invited" -> "$by hat dich zu „$title“ eingeladen"
            "collab_joined" -> "$by ist „$title“ beigetreten"
            "collab_added" -> if (n > 1) "$by hat $n Songs zu „$title“ hinzugefügt" else if (n == 1) "$by hat einen Song zu „$title“ hinzugefügt" else "$by hat Songs zu „$title“ hinzugefügt"
            "party_invited" -> "$by hat dich zur Party „$title“ eingeladen"
            "party_request" -> "$by möchte deiner Party „$title“ beitreten"
            "party_accepted" -> "$by hat zugesagt: Du bist in „$title“"
            "group_invited" -> "$by hat dich zur Gruppensitzung „$title“ eingeladen"
            "group_request" -> "$by möchte deiner Gruppensitzung „$title“ beitreten"
            "group_accepted" -> "$by hat zugesagt: Du bist in „$title“"
            else -> null
        }
        "es" -> when (kind) {
            "friend_request" -> "$by te envió una solicitud de amistad"
            "friend_accepted" -> "$by aceptó tu solicitud"
            "collab_invited" -> "$by te invitó a “$title”"
            "collab_joined" -> "$by se unió a “$title”"
            "collab_added" -> if (n > 1) "$by añadió $n canciones a “$title”" else if (n == 1) "$by añadió una canción a “$title”" else "$by añadió canciones a “$title”"
            "party_invited" -> "$by te invitó a su fiesta “$title”"
            "party_request" -> "$by quiere unirse a tu fiesta “$title”"
            "party_accepted" -> "$by dijo que sí: estás en “$title”"
            "group_invited" -> "$by te invitó a la sesión de grupo “$title”"
            "group_request" -> "$by quiere unirse a tu sesión de grupo “$title”"
            "group_accepted" -> "$by dijo que sí: estás en “$title”"
            else -> null
        }
        else -> when (kind) {
            "friend_request" -> "$by sent you a friend request"
            "friend_accepted" -> "$by accepted your friend request"
            "collab_invited" -> "$by invited you to “$title”"
            "collab_joined" -> "$by joined “$title”"
            "collab_added" -> if (n > 1) "$by added $n songs to “$title”" else if (n == 1) "$by added a song to “$title”" else "$by added songs to “$title”"
            "party_invited" -> "$by invited you to their party “$title”"
            "party_request" -> "$by asked to join your party “$title”"
            "party_accepted" -> "$by said yes: you're in “$title”"
            "group_invited" -> "$by invited you to the group session “$title”"
            "group_request" -> "$by asked to join your group session “$title”"
            "group_accepted" -> "$by said yes: you're in “$title”"
            else -> null
        }
    }
}

/** Asks the server for notices: "latest" says where things stand, a number asks for what came after it. */
internal suspend fun ServerSync.notices(since: String): JsonObject = api("/notices?since=$since")
private fun JsonObject.last(): Long = this["last"]?.prim?.content?.toLongOrNull() ?: 0L

class SocialWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { SocialAlerts.check(applicationContext) }
        return Result.success()
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SocialEntryPoint {
    fun serverSync(): ServerSync
    fun settings(): SettingsStore
}
