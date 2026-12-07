package com.enes.liquidtube.ui.help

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
import androidx.compose.material.icons.rounded.AutoAwesome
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
        tr("If this phone is still signed in: Settings → YılanSoft Account → Change Password. The old one isn't needed.",
            "Bu telefonda oturum açıksa: Ayarlar → YılanSoft Hesabı → Şifre Değiştir. Eski şifre gerekmez."),
    tr("A change I made on the web isn't on YouTube Music yet.", "Web'de yaptığım değişiklik YouTube Music'te yok.") to
        tr("Likes and playlist edits from the web wait until this app is running and online, then it applies them.",
            "Web'deki beğeni ve liste değişiklikleri uygulama açık ve çevrimiçi olunca uygulanır."),
    tr("Does the server get my YouTube sign-in?", "Sunucu YouTube girişimi alıyor mu?") to
        tr("No. It stays on this phone. Only song lists and your library are copied.", "Hayır. Telefonda kalır. Yalnızca şarkı listeleri ve kitaplığınız kopyalanır."),
    tr("Why does the web sound different from the app?", "Web neden uygulamadan farklı ses veriyor?") to
        tr("The web uses YouTube's own player: no 256 kbps, crossfade, equalizer or downloads there, and phone browsers stop when the screen locks.",
            "Web, YouTube'un kendi oynatıcısını kullanır: 256 kbps, geçiş, ekolayzer ve indirme yoktur; telefon tarayıcısı ekran kilitlenince durur."),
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
    var confirmReset by remember { mutableStateOf(false) }
    val go = Icons.AutoMirrored.Rounded.KeyboardArrowRight
    val out = Icons.AutoMirrored.Rounded.OpenInNew

    GroupLabel(tr("Learn", "Öğrenin"))
    Group {
        ActionRow(tr("Gesture Guide", "Hareket Rehberi"), Icons.Rounded.TouchApp, chip = Color(0xFF5E5CE6)) { onGuide() }
        RowDivider()
        ActionRow(tr("What's New", "Yenilikler"), Icons.Rounded.AutoAwesome, chip = Color(0xFFFF9F0A)) { WhatsNew.show = true }
        RowDivider()
        ActionRow(tr("Welcome Tour", "Tanıtım Turu"), Icons.Rounded.Explore, chip = Color(0xFF30D158)) { onTour() }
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
                ProblemReport.clearAll(context)
                crash = null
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
        ActionRow(if (confirmReset) tr("Tap again to reset all settings", "Sıfırlamak için tekrar dokunun") else tr("Reset All Settings", "Tüm Ayarları Sıfırla"), null, destructive = true) {
            if (!confirmReset) confirmReset = true
            else {
                context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().putBoolean("onboarding_seen", true).commit()
                Backup.restart(context)
            }
        }
    }
    Note(tr("Resetting keeps your library, downloads and accounts. LiquidTube restarts.", "Sıfırlama kitaplığınızı, indirmeleri ve hesapları korur. LiquidTube yeniden başlar."))
    Spacer(Modifier.height(8.dp))
}
