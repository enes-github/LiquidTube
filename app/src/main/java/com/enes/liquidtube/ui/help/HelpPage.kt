package com.enes.liquidtube.ui.help

import androidx.compose.material.icons.rounded.NewReleases
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.data.AppUpdater
import com.enes.liquidtube.data.Backup
import com.enes.liquidtube.data.ProblemReport
import com.enes.liquidtube.sync.ActionRow
import com.enes.liquidtube.sync.Group
import com.enes.liquidtube.sync.GroupLabel
import com.enes.liquidtube.sync.Note
import com.enes.liquidtube.sync.RowDivider
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.launch

private const val REPO = "https://github.com/enes-github/LiquidTube"
private const val WEB = "https://yilansoft.com/liquidtube/webplayer"

private fun open(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun issue(context: Context, title: String, label: String) {
    val body = "**What happened, or what would you like?**\n\n\n---\nLiquidTube ${AppUpdater.currentVersionName(context)}\n" +
        "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n"
    open(context, "$REPO/issues/new?title=" + Uri.encode(title) + "&labels=" + Uri.encode(label) + "&body=" + Uri.encode(body))
}

private fun listening() = listOf(
    tr("How does crossfade work?", "Geçiş nasıl çalışır?") to
        tr("Set a length in Settings → Playback. Near the end of a song the next one starts beside it and the two blend; the song playing is never interrupted. Off plays albums gaplessly.", "Ayarlar → Oynatma’dan bir süre seçin. Şarkının sonuna doğru sıradaki yanında başlar ve ikisi karışır; çalan şarkı hiç kesilmez. Kapalıyken albümler boşluksuz çalar."),
    tr("Why does a song show a different cover than its video?", "Bir şarkı neden videosundan farklı bir kapak gösteriyor?") to
        tr("Music videos and uploads only come with a frame of the video, so LiquidTube shows the song’s album cover instead, as the web player does. When there is no album cover, the video frame stays.", "Müzik videoları ve yüklemeler yalnızca videodan bir kare getirir; bu yüzden LiquidTube, web oynatıcı gibi şarkının albüm kapağını gösterir. Albüm kapağı yoksa video karesi kalır."),
    tr("How do I jump through a long song list?", "Uzun bir şarkı listesinde nasıl atlarım?") to
        tr("Scroll it: an A–Z index appears at the right edge. Slide along the letters to jump; sorted by Recently Added it is a thumb you drag.", "Kaydırın: sağ kenarda bir A–Z dizini çıkar. Atlamak için harflerin üzerinde kaydırın; Son Eklenenler sıralamasında sürüklediğiniz bir tutamaçtır."),
    tr("What if a song won’t start or a download failed?", "Bir şarkı başlamazsa ya da indirme başarısız olursa?") to
        tr("A song stuck at 0:00 is restarted on a fresh stream after a few seconds, and skipped with a message if it still won’t play. A failed download is tried again when the app opens, and its ••• menu offers Download again.", "0:00’da takılan bir şarkı birkaç saniye sonra yeni bir akışla yeniden başlatılır, yine çalmazsa bir mesajla atlanır. Başarısız indirme uygulama açılınca yeniden denenir ve ••• menüsünde yine İndir çıkar."),
    tr("How do podcasts work?", "Podcast’ler nasıl çalışır?") to
        tr("The Podcasts tab suggests shows from the start, with topic chips; the Search button finds any other. Tap Follow on a show. Episodes carry on where you stopped, and the player's side buttons go back 15 or forward 30 seconds.",
            "Podcast sekmesi baştan öneriler ve konu etiketleri gösterir; diğerlerini Ara tuşu bulur. Bir programda Takip Et’e dokunun. Bölümler kaldığınız yerden sürer; oynatıcının yan tuşları 15 saniye geri, 30 saniye ileri alır."),
    tr("Why are parts of a podcast skipped?", "Podcast’in bazı kısımları neden atlanıyor?") to
        tr("Paid reads that listeners marked in SponsorBlock are jumped over. Seek back to hear one, or turn it off in Settings → Playback. Many episodes, especially smaller or non-English shows, have no marks.",
            "Dinleyicilerin SponsorBlock’ta işaretlediği reklamlar atlanır. Dinlemek için geri sarın veya Ayarlar → Oynatma’dan kapatın. Birçok bölümde, özellikle küçük veya İngilizce olmayan programlarda işaret yoktur."),
    tr("What is in Continue Listening?", "Dinlemeye Devam Et’te neler var?") to
        tr("Where you left music and podcasts, on this phone and on your other signed-in devices, newest first. Swipe sideways to see them all. Tapping one brings back its queue.",
            "Müzik ve podcast’lerde kaldığınız yerler; bu telefonda ve giriş yaptığınız diğer cihazlarda, en yeni başta. Tümünü görmek için yana kaydırın. Dokununca sırası geri gelir."),
    tr("What can my friends see?", "Arkadaşlarım neyi görebilir?") to
        tr("Only people you accept as friends see your current or last song, and they can make a mix from both of your favorites. Turn off “Show friends what I play” in Library → Friends and they see nothing.",
            "Yalnızca arkadaş olarak kabul ettiğiniz kişiler çalan veya son şarkınızı görür ve favorilerinizden karışım yapabilir. Kitaplık → Arkadaşlar’da “Dinlediklerimi arkadaşlarıma göster”i kapatırsanız hiçbir şey görmezler."),
    tr("How do playlists with friends work?", "Arkadaşlarla listeler nasıl çalışır?") to
        tr("Make a playlist in Library → Playlists → New Playlist, then tap Collaborate (or Invite under Play) to send its link. Signed-in people can add songs. You can remove your own songs, and the owner any. Suggestions come from YouTube Music.",
            "Kitaplık → Çalma Listeleri → Yeni Liste ile bir liste yapın, sonra bağlantısını göndermek için İşbirliği Yap’a (veya Çal’ın altındaki Davet Et’e) dokunun. Giriş yapanlar şarkı ekleyebilir. Kendi eklediklerinizi, sahibi ise hepsini kaldırabilir. Öneriler YouTube Music’ten gelir."),
    tr("Why does a YouTube Music playlist make a copy when I tap Collaborate?", "YouTube Music listesinde İşbirliği Yap’a dokununca neden kopya oluşuyor?") to
        tr("YouTube Music playlists can't be shared from outside YouTube. LiquidTube makes a separate playlist with the same songs, and syncs from that copy from then on. The original is not changed.",
            "YouTube Music listeleri YouTube dışından paylaşılamaz. LiquidTube aynı şarkılarla ayrı bir liste oluşturur ve bundan sonra o kopyadan eşitler. Asıl liste değişmez."),
    tr("Can I play my own music files?", "Kendi müzik dosyalarımı çalabilir miyim?") to
        tr("Yes: Library → On This Phone. They stay on the phone: they aren't synced, and can't be favorited or cast.",
            "Evet: Kitaplık → Bu Telefonda. Telefonda kalırlar: eşitlenmez, favoriye eklenemez ve yayınlanamaz."),
)

private fun questions() = listOf(
    tr("How do I connect the web player?", "Web oynatıcıyı nasıl bağlarım?") to
        tr("1. Open Settings → YılanSoft Account here and sign in or create an account.\n2. On your computer open yilansoft.com/liquidtube/webplayer and sign in with the same account.\nOr scan the code on the website with “Sign In a Browser with QR”.",
            "1. Burada Ayarlar → YılanSoft Hesabı'ndan giriş yapın veya hesap oluşturun.\n2. Bilgisayarda yilansoft.com/liquidtube/webplayer adresini açıp aynı hesapla giriş yapın.\nYa da sitedeki kodu “Karekodla Tarayıcıda Giriş” ile okutun."),
    tr("Why don't my YouTube Music playlists show on the web?", "YouTube Music listelerim web'de neden görünmüyor?") to
        tr("This app has to be signed in to YouTube Music and to your YılanSoft account, with “Show My YouTube Music on the Web” on. Keep the app open for a minute the first time.",
            "Uygulamada hem YouTube Music hem YılanSoft hesabına giriş yapılmalı ve “YouTube Music'imi Web'de Göster” açık olmalı. İlk seferde uygulamayı bir dakika açık tutun."),
    tr("How do I control one device from another?", "Bir cihazı diğerinden nasıl yönetirim?") to
        tr("On the phone: the Play On button in the player, or Settings → YılanSoft Account. On the web: the devices button. The phone can be reached while LiquidTube is open or playing.",
            "Telefonda: oynatıcıdaki Şurada Çal tuşu veya Ayarlar → YılanSoft Hesabı. Web'de: cihazlar tuşu. Telefona LiquidTube açıkken veya çalarken ulaşılır."),
    tr("I forgot my password.", "Şifremi unuttum.") to
        tr("Open Manage Account (or yilansoft.com/accounts) and use \"Forgot your password?\". We email you a link, so your account needs a confirmed email. Check your spam folder too.",
            "Hesabı Yönet'i (veya yilansoft.com/accounts) açıp \"Parolanızı mı unuttunuz?\" bağlantısını kullanın. E-postanıza bir bağlantı göndeririz; hesabınızda onaylı bir e-posta olmalı. Spam klasörüne de bakın."),
    tr("A change I made on the web isn't on YouTube Music yet.", "Web'de yaptığım değişiklik YouTube Music'te yok.") to
        tr("Likes and playlist edits from the web wait until this app is running and online, then it applies them.",
            "Web'deki beğeni ve liste değişiklikleri uygulama açık ve çevrimiçi olunca uygulanır."),
    tr("Does the server get my YouTube sign-in?", "Sunucu YouTube girişimi alıyor mu?") to
        tr("No. It stays on this phone. Only song lists and your library are copied.", "Hayır. Telefonda kalır. Yalnızca şarkı listeleri ve kitaplığınız kopyalanır."),
    tr("Why does the web sound different from the app?", "Web neden uygulamadan farklı ses veriyor?") to
        tr("The web uses YouTube's own player: no 256 kbps, crossfade, equalizer or downloads there, and phone browsers stop when the screen locks.",
            "Web, YouTube'un kendi oynatıcısını kullanır: 256 kbps, geçiş, ekolayzır ve indirme yoktur; telefon tarayıcısı ekran kilitlenince durur."),
)

@Composable
private fun Question(question: String, answer: String) {
    val c = AppTheme.colors
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, style = AppTheme.type.callout, color = c.label, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ExpandMore, null, tint = c.tertiaryLabel, modifier = Modifier.size(20.dp).rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open) {
            Text(answer, style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Settings → Help & Feedback. */
@Composable
fun ColumnScope.HelpPage(onGuide: () -> Unit, onTour: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var crash by remember { mutableStateOf(ProblemReport.lastProblem(context)) }
    var showCrash by remember { mutableStateOf(false) }
    val go = Icons.AutoMirrored.Rounded.KeyboardArrowRight
    val out = Icons.AutoMirrored.Rounded.OpenInNew

    GroupLabel(tr("Learn", "Öğrenin"))
    Group {
        ActionRow(tr("What’s New", "Yenilikler"), Icons.Rounded.NewReleases, chip = Color(0xFFFF375F)) { WhatsNew.show = true }
        RowDivider()
        ActionRow(tr("Gesture Guide", "Hareket Rehberi"), Icons.Rounded.TouchApp, chip = Color(0xFF5E5CE6)) { onGuide() }
        RowDivider()
        ActionRow(tr("Welcome Tour", "Tanıtım Turu"), Icons.Rounded.Explore, chip = Color(0xFF30D158)) { onTour() }
    }

    GroupLabel(tr("Listening", "Dinleme"))
    Group {
        listening().forEachIndexed { i, (q, a) ->
            if (i > 0) RowDivider()
            Question(q, a)
        }
    }

    GroupLabel(tr("Web Player & Account", "Web Oynatıcı ve Hesap"))
    Group {
        questions().forEachIndexed { i, (q, a) ->
            if (i > 0) RowDivider()
            Question(q, a)
        }
        RowDivider()
        ActionRow(tr("Open the Web Player", "Web Oynatıcıyı Aç"), Icons.Rounded.Computer, chip = Color(0xFF0A84FF)) { open(context, WEB) }
    }

    GroupLabel(tr("Last Crash", "Son Çökme"))
    Group {
        val last = crash
        if (last == null) {
            ActionRow(tr("No crashes recorded", "Kayıtlı çökme yok"), null, enabled = false) {}
        } else {
            ActionRow(tr("Report This Crash", "Bu Çökmeyi Bildir"), out) { scope.launch { ProblemReport.send(context, last) } }
            RowDivider()
            ActionRow(if (showCrash) tr("Hide Details", "Ayrıntıları Gizle") else tr("View Details", "Ayrıntıları Göster"), go) { showCrash = !showCrash }
            if (showCrash) {
                Text(last, style = AppTheme.type.caption2, color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                ActionRow(tr("Copy", "Kopyala"), Icons.Rounded.ContentCopy) {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("LiquidTube crash", last))
                }
            }
            RowDivider()
            ActionRow(tr("Clear Crash Log", "Çökme Kaydını Sil"), Icons.Rounded.Close, destructive = true) {
                com.enes.liquidtube.ui.components.Confirm.ask(tr("Clear the crash log?", "Çökme kaydı silinsin mi?"), tr("The saved crash details are deleted and can no longer be sent.", "Kaydedilen çökme ayrıntıları silinir ve artık gönderilemez."), tr("Clear", "Sil")) {
                    ProblemReport.clearAll(context)
                    crash = null
                }
            }
        }
    }
    Note(tr("A crash is kept on this phone only. It is shared only if you tap Report, and you see the text before sending.",
        "Çökme yalnızca bu telefonda tutulur. Sadece Bildir'e dokunursanız paylaşılır ve göndermeden önce metni görürsünüz."))

    GroupLabel(tr("Feedback", "Geri Bildirim"))
    Group {
        ActionRow(tr("Report a Problem", "Sorun Bildir"), Icons.Rounded.BugReport, chip = Color(0xFFFF453A)) { scope.launch { ProblemReport.send(context, null) } }
        RowDivider()
        ActionRow(tr("Suggest a Feature", "Özellik Öner"), Icons.Rounded.Lightbulb, chip = Color(0xFFFF9F0A)) { issue(context, "Idea: ", "enhancement") }
        RowDivider()
        ActionRow(tr("Browse Open Issues", "Açık Sorunlara Göz At"), Icons.Rounded.Forum, chip = Color(0xFF0A84FF)) { open(context, "$REPO/issues") }
        RowDivider()
        ActionRow(tr("LiquidTube on GitHub", "GitHub'da LiquidTube"), Icons.Rounded.Code, chip = Color(0xFF8E8E93)) { open(context, REPO) }
    }
    Note(tr("Opens a GitHub page already filled in with your app and Android version. You need a GitHub account to submit it.",
        "Uygulama ve Android sürümünüzle doldurulmuş bir GitHub sayfası açar. Göndermek için GitHub hesabı gerekir."))

    GroupLabel(tr("Advanced", "Gelişmiş"))
    Group {
        ActionRow(tr("App Info (Android Settings)", "Uygulama Bilgisi (Android Ayarları)"), out) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        RowDivider()
        ActionRow(tr("Reset All Settings", "Tüm Ayarları Sıfırla"), null, destructive = true) {
            com.enes.liquidtube.ui.components.Confirm.ask(tr("Reset all settings?", "Tüm ayarlar sıfırlansın mı?"), tr("Every setting goes back to how it was at first. Your library, downloads and accounts stay. LiquidTube restarts.", "Tüm ayarlar ilk hâline döner. Kitaplığınız, indirmeler ve hesaplar kalır. LiquidTube yeniden başlar."), tr("Reset", "Sıfırla")) {
                context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().putBoolean("onboarding_seen", true).commit()
                Backup.restart(context)
            }
        }
    }
    Note(tr("Resetting keeps your library, downloads and accounts. LiquidTube restarts.", "Sıfırlama kitaplığınızı, indirmeleri ve hesapları korur. LiquidTube yeniden başlar."))
    Spacer(Modifier.height(8.dp))
}
