package com.enes.liquidtube.ui.help

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.R
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.delay

/** The one-time tour of what changed. Bump [VERSION] to show a new one. */
object WhatsNew {
    private const val VERSION = "sync1"
    var show by mutableStateOf(false)

    private fun prefs(context: Context) = context.getSharedPreferences("whats_new", Context.MODE_PRIVATE)

    fun check(context: Context) {
        if (prefs(context).getString("seen", null) != VERSION) show = true
    }

    fun done(context: Context) {
        prefs(context).edit().putString("seen", VERSION).apply()
        show = false
    }
}

/** Fades and rises into place, a little after the one above it. */
@Composable
private fun Arrive(order: Int, content: @Composable () -> Unit) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(90L * order)
        shown.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 140f))
    }
    Box(Modifier.graphicsLayer { alpha = shown.value.coerceIn(0f, 1f); translationY = (1 - shown.value) * 60f }) { content() }
}

@Composable
private fun Picture(@DrawableRes image: Int) {
    Image(
        painterResource(image), null, contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, AppTheme.colors.separator, RoundedCornerShape(18.dp)),
    )
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(c.accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.headline, color = c.label)
            Text(text, style = AppTheme.type.subhead, color = c.secondaryLabel)
        }
    }
}

@Composable
private fun Heading(text: String) {
    Spacer(Modifier.height(30.dp))
    Text(text, style = AppTheme.type.title2, color = AppTheme.colors.label, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
}

@Composable
fun WhatsNewScreen() {
    val c = AppTheme.colors
    val context = LocalContext.current
    BackHandler { WhatsNew.done(context) }
    Box(
        Modifier.fillMaxSize().background(c.background)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    )
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.accent.copy(alpha = 0.28f), 0.4f to Color.Transparent)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .statusBarsPadding().padding(horizontal = 22.dp),
        ) {
            Spacer(Modifier.height(36.dp))
            Arrive(0) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr("What's New", "Yenilikler"), style = AppTheme.type.largeTitle, color = c.label)
                    Spacer(Modifier.height(6.dp))
                    Text(tr("LiquidTube now lives on your computer too.", "LiquidTube artık bilgisayarınızda da."), style = AppTheme.type.body, color = c.secondaryLabel, textAlign = TextAlign.Center)
                }
            }
            Arrive(1) {
                Column {
                    Heading(tr("The web player", "Web oynatıcı"))
                    Picture(R.drawable.whatsnew_web)
                    Spacer(Modifier.height(10.dp))
                    Feature(Icons.Rounded.Computer, "yilansoft.com/liquidtube/webplayer", tr("The same glass look, made for a mouse and a big screen.", "Aynı cam görünüm; fare ve büyük ekran için."))
                }
            }
            Arrive(2) {
                Column {
                    Picture(R.drawable.whatsnew_player)
                    Spacer(Modifier.height(10.dp))
                    Feature(Icons.Rounded.LibraryMusic, tr("Lyrics, queue and radio", "Sözler, sıra ve radyo"), tr("Synced lyrics, drag to reorder, and a full-screen player.", "Eşzamanlı sözler, sürükleyerek sıralama ve tam ekran oynatıcı."))
                }
            }
            Heading(tr("One account", "Tek hesap"))
            Picture(R.drawable.whatsnew_signin)
            Spacer(Modifier.height(10.dp))
            Feature(Icons.Rounded.Person, tr("YılanSoft Account", "YılanSoft Hesabı"), tr("Settings → YılanSoft Account. A username and password, used by all YılanSoft apps.", "Ayarlar → YılanSoft Hesabı. Tüm YılanSoft uygulamalarında geçerli kullanıcı adı ve şifre."))
            Feature(Icons.Rounded.QrCodeScanner, tr("Sign in with a QR code", "Karekodla giriş"), tr("Point your phone at the code on the website. No typing.", "Telefonu sitedeki koda tutun. Yazmaya gerek yok."))
            Heading(tr("Together", "Birlikte"))
            Feature(Icons.Rounded.Sync, tr("Everything in sync", "Her şey eşitlenir"), tr("Favorites, history, stats, searches and settings.", "Favoriler, geçmiş, istatistikler, aramalar ve ayarlar."))
            Feature(Icons.Rounded.Devices, tr("Live control", "Canlı kontrol"), tr("Play, pause, seek and move the music between phone and computer.", "Telefon ve bilgisayar arasında oynatın, duraklatın, ilerletin, aktarın."))
            Feature(Icons.Rounded.LibraryMusic, tr("Your YouTube Music on the web", "YouTube Music'iniz web'de"), tr("If you allow it, your phone copies your playlists and likes across. Your YouTube sign-in stays here.", "İzin verirseniz telefon listelerinizi ve beğenilerinizi kopyalar. YouTube girişiniz burada kalır."))
            Feature(Icons.Rounded.CloudUpload, tr("Backup on the server", "Sunucuda yedek"), tr("Replaces the Google Drive backup. Turn it on under Settings → Backup.", "Google Drive yedeğinin yerini alır. Ayarlar → Yedekleme'den açın."))
            Feature(Icons.Rounded.HelpOutline, tr("Help & Feedback", "Yardım ve Geri Bildirim"), tr("A gesture guide, answers about the web player, and crash reports you control.", "Hareket rehberi, web oynatıcı soruları ve sizin denetiminizdeki çökme raporları."))
            Spacer(Modifier.height(130.dp))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, c.background, c.background)))
                .navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(c.accent).clickable { WhatsNew.done(context) },
                contentAlignment = Alignment.Center,
            ) { Text(tr("Continue", "Devam"), style = AppTheme.type.headline, color = Color.White) }
        }
    }
}
