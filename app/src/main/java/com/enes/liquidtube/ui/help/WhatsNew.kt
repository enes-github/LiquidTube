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
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Podcasts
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
    private const val VERSION = "0.6.1"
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
                Spacer(Modifier.height(28.dp))
                Text(tr("What’s New", "Yenilikler"), style = AppTheme.type.largeTitle, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Section(
                    0, Icons.Rounded.Podcasts, tr("Podcasts", "Podcast"),
                    tr("A tab of their own, with shows picked for you and topic chips. Follow shows, carry on where you stopped, and skip back 15 or forward 30 seconds.", "Kendi sekmesinde, size göre öneriler ve konu etiketleriyle. Programları takip edin, kaldığınız yerden devam edin, 15 saniye geri veya 30 saniye ileri atlayın."),
                )
                DriftingPictures(listOf(R.drawable.news_pod_1, R.drawable.news_pod_2, R.drawable.news_pod_3))
                Spacer(Modifier.height(14.dp))
                Picture(R.drawable.news_player)
                Section(
                    1, Icons.Rounded.Search, tr("Find shows fast", "Programları hızlı bulun"),
                    tr("Search has Podcasts and Episodes filters, and the biggest shows come first. Try a topic, like true crime.", "Aramada Podcast ve Bölüm filtreleri var; en büyük programlar önce gelir. Suç hikâyeleri gibi bir konu deneyin."),
                )
                Section(
                    1, Icons.Rounded.FastForward, tr("Sponsors skipped", "Reklamlar atlanır"),
                    tr("Paid reads in podcasts are jumped over when listeners have marked them. Switch it off in Settings → Playback.", "Dinleyiciler işaretlediyse podcast reklamları atlanır. Ayarlar → Oynatma’dan kapatabilirsiniz."),
                )
                Section(
                    1, Icons.Rounded.History, tr("Continue Listening", "Dinlemeye Devam Et"),
                    tr("Music and podcasts keep their own place, on this phone and your other devices. Swipe the row on Home; the newest comes first.", "Müzik ve podcast’ler kendi yerlerini hatırlar; bu telefonda ve diğer cihazlarınızda. Ana Sayfa’daki satırı kaydırın; en yeni başta."),
                    R.drawable.news_continue,
                )
                Section(
                    2, Icons.Rounded.NotificationsActive, tr("New episode alerts", "Yeni bölüm bildirimleri"),
                    tr("A notification when a podcast you follow has a new episode. Turn it off in Settings → General.", "Takip ettiğiniz bir podcast yeni bölüm yayınladığında bildirim gelir. Ayarlar → Genel’den kapatabilirsiniz."),
                )
                Section(
                    3, Icons.Rounded.Group, tr("Together", "Birlikte"),
                    tr("Collaborate on any playlist (a button under Play), a friends button beside your account, friend mixes, and Listen Along from a party link. Friends see nothing until you turn sharing on.", "Her listede İşbirliği Yap (Çal’ın altında bir düğme), hesabınızın yanında arkadaşlar düğmesi, arkadaş karışımları ve parti bağlantısından Birlikte Dinle. Paylaşımı açmadan arkadaşlar hiçbir şey görmez."),
                    R.drawable.news_friends,
                )
                Section(
                    4, Icons.Rounded.PhoneAndroid, tr("On This Phone", "Bu Telefonda"),
                    tr("Play your own music files, from Library. Nothing about them leaves the phone.", "Kendi müzik dosyalarınızı Kitaplık’tan çalın. Hiçbir bilgisi telefondan çıkmaz."),
                    R.drawable.news_files,
                )
                Section(
                    5, Icons.Rounded.Contrast, tr("Light or dark", "Açık veya koyu"),
                    tr("Choose System, Light or Dark in Settings → Appearance. It follows your YılanSoft account.", "Ayarlar → Görünüm’den Sistem, Açık veya Koyu seçin. YılanSoft hesabınızı izler."),
                )
                Section(
                    5, Icons.Rounded.Widgets, tr("A better widget", "Daha iyi araç takımı"),
                    tr("Cover and title on top, controls below, now with shuffle and repeat.", "Üstte kapak ve ad, altta denetimler; artık karıştır ve tekrarla da var."),
                )
                Section(
                    6, Icons.Rounded.AccountBox, tr("Your account", "Hesabınız"),
                    tr("One YılanSoft account for the web player and your devices: theme, colour and background follow you, and passwords are changed by an emailed link from Manage Account.", "Web oynatıcı ve cihazlarınız için tek YılanSoft hesabı: tema, renk ve arka plan sizinle gelir; parola Hesabı Yönet’ten e-postayla gelen bağlantıyla değiştirilir."),
                )
                DriftingPictures(listOf(R.drawable.news_acct_1, R.drawable.news_acct_2, R.drawable.news_acct_3))
                Spacer(Modifier.height(14.dp))
                Section(
                    7, Icons.Rounded.Build, tr("Fixed", "Düzeltildi"),
                    tr("Cut-off menu words, squeezed lyric titles, album titles under buttons, and autoplay stopping early.", "Kesilen menü yazıları, sıkışan söz başlıkları, tuşların altında kalan albüm adları ve erken duran otomatik oynatma."),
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
