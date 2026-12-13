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
    private const val VERSION = "0.7.1"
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
                    0, Icons.Rounded.Radio, tr("Radio, for real", "Gerçek radyo"),
                    tr("On Air stations play on a shared clock: everyone tuned in hears the same song at the same moment, and there are more for where you live. Live radio from all over the world is here too, to search, browse by genre and save, and Next and Previous change channel.", "Canlı Yayın istasyonları ortak bir saatle çalar: dinleyen herkes aynı anda aynı şarkıyı duyar, yaşadığınız yere göre daha fazlası da var. Dünyanın dört bir yanından canlı radyo da burada: arayın, türe göre gezin, kaydedin; İleri ve Geri kanal değiştirir."),
                )
                DriftingPictures(listOf(R.drawable.news_radio_1, R.drawable.news_radio_2, R.drawable.news_radio_3))
                Spacer(Modifier.height(14.dp))
                Section(
                    1, Icons.Rounded.Group, tr("Group Sessions and Parties", "Grup Oturumları ve Partiler"),
                    tr("In a Group Session every phone plays the same music in sync, and the host controls it. In a Party the host plays and friends add songs, even while the host is away. Both are built like a playlist, with who added what and the autoplay songs shown. Add friends, the link and the QR code from the Invite tab.", "Grup Oturumunda her telefon aynı müziği eşzamanlı çalar, kontrol ev sahibindedir. Partide ev sahibi çalar, arkadaşlar şarkı ekler; ev sahibi uzaktayken bile. İkisi de bir liste gibidir; kimin neyi eklediği ve otomatik oynatma şarkıları görünür. Arkadaşları, bağlantıyı ve QR kodu Davet sekmesinden ekleyin."),
                )
                DriftingPictures(listOf(R.drawable.news_group_1, R.drawable.news_group_2, R.drawable.news_group_3))
                Spacer(Modifier.height(14.dp))
                Section(
                    2, Icons.Rounded.NotificationsActive, tr("Notifications", "Bildirimler"),
                    tr("Friend requests, answers, invitations, join requests, songs added to a shared playlist, and new versions with what changed, in your language. A dot on the friends button tells you when a request is waiting.", "Arkadaşlık istekleri, yanıtlar, davetler, katılma istekleri, ortak listeye eklenen şarkılar ve yeni sürümler (değişenlerle birlikte) kendi dilinizde. Bekleyen istek olduğunda arkadaş düğmesinde bir nokta görünür."),
                )
                Section(
                    3, Icons.Rounded.History, tr("Queue order", "Sıra düzeni"),
                    tr("Add to Queue and Play Next always come before autoplay songs, in the order you added them. In a party or group session, swiping a song to the right adds it to that session's queue, and the host swipes a queue song to the left to remove it.", "Sıraya Ekle ve Sıradaki Olarak Çal her zaman otomatik oynatma şarkılarından önce gelir, eklediğiniz sırayla. Bir parti veya grup oturumundayken şarkıyı sağa kaydırmak onu oturumun sırasına ekler; ev sahibi sıradaki bir şarkıyı sola kaydırarak kaldırır."),
                )
                Section(
                    4, Icons.Rounded.Build, tr("Fixed", "Düzeltildi"),
                    tr("The background no longer darkens at the end of a back swipe, and On This Phone has its cover and Play row like the other lists.", "Geri kaydırmanın sonunda arka plan artık kararmıyor; Bu Telefonda sayfasında diğer listeler gibi kapak ve Çal satırı var."),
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
