package com.enes.liquidtube.ui.help

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Widgets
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
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import kotlinx.coroutines.delay

/**
 * What changed, shown once after an update (and any time from Help). For each release with
 * something to see: change [VERSION], the items and their pictures.
 */
object WhatsNew {
    private const val VERSION = "0.8.0"
    var show by mutableStateOf(false)

    private fun prefs(context: Context) = context.getSharedPreferences("whats_new", Context.MODE_PRIVATE)

    fun check(context: Context) {
        if (prefs(context).getString("seen", null) == VERSION) return
        // A fresh install has the welcome tour; "new" means nothing to someone who has just arrived.
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (info.firstInstallTime == info.lastUpdateTime) done(context) else show = true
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
        delay(80L * order)
        shown.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 140f))
    }
    Box(Modifier.graphicsLayer { alpha = shown.value.coerceIn(0f, 1f); translationY = (1 - shown.value) * 60f }) { content() }
}

@Composable
private fun Picture(@DrawableRes image: Int) {
    Image(
        painterResource(image), null, contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, AppTheme.colors.separator, RoundedCornerShape(18.dp)),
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
private fun Section(order: Int, icon: ImageVector, title: String, text: String, @DrawableRes picture: Int? = null) {
    Arrive(order) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Feature(icon, title, text)
            picture?.let { Picture(it) }
        }
    }
}

@Composable
fun WhatsNewScreen() {
    val context = LocalContext.current
    val c = AppTheme.colors
    BackHandler { WhatsNew.done(context) }
    // Swallows touches, so nothing underneath reacts.
    Column(Modifier.fillMaxSize().background(c.background).pointerInput(Unit) {}.statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp)) {
                Spacer(Modifier.height(com.enes.liquidtube.ui.components.FirstRowTop))
                Text(tr("What’s New", "Yenilikler"), style = AppTheme.type.largeTitle, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Section(
                    0, Icons.Rounded.GraphicEq, tr("Crossfade without the cut", "Kesintisiz geçiş"),
                    tr("The song playing is never interrupted any more: the next one starts beside it and the two blend, one fading out as the other comes in. Loud and quiet songs are matched, and Repeat One crossfades into itself.", "Çalan şarkı artık hiç kesilmez: sıradaki yanında başlar ve ikisi karışır; biri kısılırken diğeri açılır. Yüksek ve alçak sesli şarkılar dengelenir, Tekini Tekrarla kendine geçişle döner."),
                )
                Section(
                    1, Icons.Rounded.Album, tr("Real album covers", "Gerçek albüm kapakları"),
                    tr("Music videos and uploads show the song’s square album cover, as on the web: in Now Playing, the mini player, the queue, the notification and the widget.", "Müzik videoları ve yüklemeler, web’deki gibi şarkının kare albüm kapağını gösterir: Şimdi Çalıyor’da, mini oynatıcıda, sırada, bildirimde ve widget’ta."),
                    R.drawable.news_covers,
                )
                Section(
                    2, Icons.Rounded.SortByAlpha, tr("A–Z and swipes", "A–Z ve kaydırmalar"),
                    tr("Long song lists get an A–Z index while you scroll. Swipe a song left to play it next, right to add it to the queue, in Search History too.", "Uzun şarkı listelerinde kaydırırken bir A–Z dizini çıkar. Bir şarkıyı sola kaydırınca sıradaki olur, sağa kaydırınca sıraya eklenir; Arama Geçmişinde de."),
                    R.drawable.news_az,
                )
                Section(
                    3, Icons.Rounded.DeleteOutline, tr("It asks first", "Önce sorar"),
                    tr("Anything that deletes, or affects your friends, asks before it happens: removing a friend, ending a party, clearing the cache, signing out and more.", "Silen ya da arkadaşlarınızı etkileyen her şey önce sorar: arkadaşı çıkarmak, partiyi bitirmek, önbelleği temizlemek, çıkış yapmak ve daha fazlası."),
                    R.drawable.news_confirm,
                )
                Section(
                    4, Icons.Rounded.Palette, tr("A calmer look", "Daha sakin bir görünüm"),
                    tr("Colours and backgrounds change smoothly, every page starts at the same height with the back button beside its title, choices slide, and Language has its own page.", "Renkler ve arka planlar yumuşakça değişir, her sayfa aynı yükseklikte başlar ve geri düğmesi başlığın yanındadır, seçimler kayar, Dil kendi sayfasında."),
                    R.drawable.news_look,
                )
                Section(
                    5, Icons.Rounded.Group, tr("Friends and parties", "Arkadaşlar ve partiler"),
                    tr("Friends, parties and group sessions open with what you saw last and never flicker while loading, and the back gesture works on every Friends page.", "Arkadaşlar, partiler ve grup oturumları en son gördüğünüzle açılır, yüklenirken titremez ve geri hareketi tüm Arkadaşlar sayfalarında çalışır."),
                )
                Section(
                    6, Icons.Rounded.Build, tr("Fixed", "Düzeltildi"),
                    tr("A song that never starts is restarted on a fresh stream, then skipped. Downloads that failed or lost their file are downloaded again. The app uses far less power on a still screen.", "Hiç başlamayan bir şarkı yeni bir akışla yeniden başlatılır, olmazsa atlanır. Başarısız olan ya da dosyası kaybolan indirmeler yeniden indirilir. Uygulama durağan ekranda çok daha az pil kullanır."),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp).bounceClick { WhatsNew.done(context) }
                .clip(RoundedCornerShape(16.dp)).background(c.accent).padding(vertical = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Continue", "Devam"), style = AppTheme.type.headline, color = Color.White)
        }
    }
}
