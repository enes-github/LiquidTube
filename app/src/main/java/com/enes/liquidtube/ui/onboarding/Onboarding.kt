package com.enes.liquidtube.ui.onboarding

import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Podcasts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.R
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.sync.LiquidAccountPage
import com.enes.liquidtube.sync.rememberServerSync
import com.enes.liquidtube.ui.components.BackgroundPicker
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.help.GestureList
import com.enes.liquidtube.ui.theme.AccentPalette
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr

private const val STEPS = 9
private const val ACCOUNT = 7

/**
 * First-launch setup, one topic to a page, like the desktop browser's: make it yours, how to get
 * around, what's inside, your account. Every choice takes effect as it is made. Skippable.
 */
@Composable
fun OnboardingFlow(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val c = AppTheme.colors
    val signedIn = rememberServerSync().status.collectAsStateWithLifecycle().value.signedIn
    BackHandler { if (step > 0) step-- else onDone() }

    Box(
        Modifier.fillMaxSize().background(c.background).drawBehind {
            drawRect(Brush.radialGradient(listOf(c.accent.copy(alpha = 0.24f), Color.Transparent), center = Offset(size.width * 0.1f, 0f), radius = size.width * 1.1f))
            drawRect(Brush.radialGradient(listOf(Color(0xFFBF5AF2).copy(alpha = 0.14f), Color.Transparent), center = Offset(size.width, size.height * 0.45f), radius = size.width * 0.9f))
        }.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(320)) { way * it / 5 } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(tween(220)) { -way * it / 5 } + fadeOut(tween(160)))
                },
                label = "step",
            ) { shown ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    when (shown) {
                        0 -> Welcome()
                        1 -> MakeItYours()
                        2 -> {
                            Heading(tr("Getting around", "Gezinme"), tr("The player is built around gestures. Here they are, moving.", "Oynatıcı hareketler üzerine kurulu. İşte hareket hâlindeler."))
                            GestureList(0 until 5)
                        }
                        3 -> {
                            Heading(tr("Queue and lyrics", "Sıra ve sözler"), tr("Arrange what plays next, and sing along.", "Sıradakileri düzenleyin ve eşlik edin."))
                            GestureList(5 until 11)
                        }
                        4 -> Inside()
                        5 -> OnTheWeb()
                        6 -> PodcastsPage()
                        ACCOUNT -> {
                            Heading(tr("Your account", "Hesabınız"), tr("Sign in to YılanSoft to have your library on the web player and your other devices. You can do this later.", "Kitaplığınız web oynatıcıda ve diğer cihazlarınızda olsun diye YılanSoft'a giriş yapın. Sonra da yapabilirsiniz."))
                            LiquidAccountPage()
                        }
                        else -> AllSet()
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Back, where you are, onwards.
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                FooterButton(if (step == 0) tr("Skip", "Atla") else tr("Back", "Geri"), strong = false) { if (step == 0) onDone() else step-- }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                    repeat(STEPS) { i ->
                        val width by animateDpAsState(if (i == step) 18.dp else 7.dp, label = "dot")
                        Box(Modifier.padding(horizontal = 3.dp).height(7.dp).width(width).clip(CircleShape).background(if (i == step) c.accent else c.fill))
                    }
                }
                val last = step == STEPS - 1
                FooterButton(
                    when {
                        last -> tr("Start Listening", "Dinlemeye Başla")
                        step == ACCOUNT && !signedIn -> tr("Not Now", "Şimdi Değil")
                        else -> tr("Next", "İleri")
                    },
                    strong = true,
                ) { if (last) onDone() else step++ }
            }
        }
    }
}

@Composable
private fun FooterButton(label: String, strong: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier.height(46.dp).widthIn(min = 84.dp).bounceClick(onClick = onClick).clip(CircleShape)
            .background(if (strong) c.accent else c.fill).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = AppTheme.type.headline, color = if (strong) Color.White else c.label, maxLines = 1) }
}

@Composable
private fun Heading(title: String, about: String) {
    val c = AppTheme.colors
    Spacer(Modifier.height(28.dp))
    // The title style's line height (1.2×): on two lines "Hoş" no longer touches "Geldiniz".
    Text(title, color = c.label, style = AppTheme.type.title1, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 28.dp))
    Spacer(Modifier.height(8.dp))
    Text(about, color = c.secondaryLabel, style = AppTheme.type.subhead, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun Welcome() {
    val c = AppTheme.colors
    val float by rememberInfiniteTransition(label = "welcome").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float",
    )
    Spacer(Modifier.height(72.dp))
    Box(
        Modifier.size(140.dp).graphicsLayer { translationY = (float - 0.5f) * 18.dp.toPx() }
            .shadow(28.dp, RoundedCornerShape(34.dp)).clip(RoundedCornerShape(34.dp))
            .background(Brush.linearGradient(listOf(c.accent, c.accent.copy(alpha = 0.7f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(74.dp)) }
    Heading(
        tr("Welcome to LiquidTube", "LiquidTube'a Hoş Geldiniz"),
        tr("Your YouTube Music in a glass player. Let's set it up the way you like; it takes a minute.", "YouTube Music'iniz cam bir oynatıcıda. Zevkinize göre ayarlayalım; bir dakika sürer."),
    )
    listOf(
        Triple(Icons.Rounded.GraphicEq, tr("Great sound", "Harika ses"), tr("Premium quality, crossfade and an equalizer", "Premium kalite, geçiş ve ekolayzır")),
        Triple(Icons.Rounded.Lyrics, tr("Live lyrics", "Canlı sözler"), tr("Timed to the music, translated if you want", "Müzikle eşzamanlı, isterseniz çevirili")),
        Triple(Icons.Rounded.Devices, tr("Everywhere", "Her yerde"), tr("Carries on in the web player on your computer", "Bilgisayarınızdaki web oynatıcıda devam eder")),
    ).forEach { (icon, title, text) -> Fact(icon, title, text) }
}

@Composable
private fun Fact(icon: ImageVector, title: String, text: String) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(c.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.headline, color = c.label)
            Text(text, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
    }
}

@Composable
private fun Label(text: String) = Text(
    text, style = AppTheme.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = AppTheme.colors.secondaryLabel,
    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 16.dp, bottom = 8.dp),
)

@Composable
private fun MakeItYours() {
    val settings = LocalPlayerConnection.current?.settings ?: return
    val c = AppTheme.colors
    val accent by settings.accent.collectAsStateWithLifecycle()
    val language by settings.appLanguage.collectAsStateWithLifecycle()
    Heading(tr("Make it yours", "Size göre olsun"), tr("Pick a language, a theme, a colour and a background. You can change them any time in Settings.", "Dil, tema, renk ve arka plan seçin. İstediğiniz zaman Ayarlar'dan değiştirebilirsiniz."))

    Label(tr("Language", "Dil"))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        settings.languageOptions().forEach { option ->
            val selected = option.code == language
            Box(Modifier.clip(CircleShape).background(if (selected) c.accent else c.fill).clickable { settings.setAppLanguage(option.code) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                Text(com.enes.liquidtube.ui.account.languageLabel(option.code), style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (selected) Color.White else c.label)
            }
        }
    }

    // Light or dark too, on the first visit (the same choice as Settings → Appearance).
    Label(tr("Theme", "Tema"))
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val modes = listOf("system", "light", "dark")
    com.enes.liquidtube.ui.components.SegmentedControl(
        listOf(tr("System", "Sistem"), tr("Light", "Açık"), tr("Dark", "Koyu")),
        modes.indexOf(themeMode).coerceAtLeast(0),
        Modifier.padding(horizontal = 24.dp),
    ) { settings.setThemeMode(modes[it]) }

    Label(tr("Accent Color", "Vurgu Rengi"))
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        AccentPalette.forEachIndexed { i, (name, color) ->
            Box(
                Modifier.size(40.dp).border(2.dp, if (i == accent) c.label else Color.Transparent, CircleShape).padding(4.dp)
                    .clip(CircleShape).background(color).clickable { settings.setAccent(i) },
                contentAlignment = Alignment.Center,
            ) { if (i == accent) Icon(Icons.Rounded.Check, name, tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
    }

    Label(tr("Background", "Arka Plan"))
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.elevated)) {
        BackgroundPicker(settings)
    }
}

@Composable
private fun Inside() {
    val c = AppTheme.colors
    Heading(tr("What's inside", "İçinde neler var"), tr("More than a play button.", "Bir çalma tuşundan fazlası."))
    val items = listOf(
        Icons.Rounded.Celebration to (tr("Party mode", "Parti modu") to tr("Friends add songs from their phones", "Arkadaşlar kendi telefonlarından şarkı ekler")),
        Icons.Rounded.Devices to (tr("Play On", "Şurada Çal") to tr("Control the web player and move the music", "Web oynatıcıyı yönetin, müziği taşıyın")),
        Icons.Rounded.History to (tr("Continue Listening", "Dinlemeye Devam Et") to tr("Music and podcasts, from any device", "Müzik ve podcast’ler, her cihazdan")),
        Icons.Rounded.Podcasts to (tr("Podcasts", "Podcast") to tr("Follow, resume and get new episode alerts", "Takip edin, devam edin, yeni bölümlerden haberdar olun")),
        Icons.Rounded.Group to (tr("Together", "Birlikte") to tr("Shared playlists, friends and listening along", "Ortak listeler, arkadaşlar ve birlikte dinleme")),
        Icons.Rounded.Widgets to (tr("Widgets", "Araç takımları") to tr("Now playing and lyrics on the home screen", "Ana ekranda çalan şarkı ve sözler")),
        Icons.Rounded.Translate to (tr("Translated lyrics", "Çevrili sözler") to tr("Line by line, in your language", "Satır satır, kendi dilinizde")),
        Icons.Rounded.Lock to (tr("Lock-screen lyrics", "Kilit ekranı sözleri") to tr("Sing without unlocking", "Kilidi açmadan eşlik edin")),
        Icons.Rounded.Download to (tr("Offline", "Çevrimdışı") to tr("Downloads and an Offline Mix that fills itself", "İndirmeler ve kendini dolduran Çevrimdışı Karışım")),
        Icons.Rounded.AutoAwesome to (tr("Smart playlists", "Akıllı listeler") to tr("On Repeat, Forgotten Favorites and more", "Dönüp Duranlar, Unutulan Favoriler ve fazlası")),
        Icons.Rounded.Insights to (tr("Replay", "Replay") to tr("Your month as a story you can share", "Ayınız, paylaşabileceğiniz bir hikâye")),
        Icons.Rounded.PhoneAndroid to (tr("On This Phone", "Bu Telefonda") to tr("Your own music files", "Kendi müzik dosyalarınız")),
        Icons.Rounded.ImportExport to (tr("Import", "İçe aktarma") to tr("Playlists from Spotify or Apple Music", "Spotify veya Apple Music listeleri")),
        Icons.Rounded.Cast to (tr("Cast", "Yayın") to tr("Send it to a speaker or TV", "Hoparlöre veya TV'ye gönderin")),
        Icons.Rounded.Bedtime to (tr("Sleep timer", "Uyku zamanlayıcısı") to tr("Fall asleep to music", "Müzikle uykuya dalın")),
    )
    items.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 20.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (icon, words) ->
                Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(c.elevated).padding(14.dp)) {
                    Icon(icon, null, tint = c.accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(words.first, style = AppTheme.type.headline, color = c.label)
                    Text(words.second, style = AppTheme.type.footnote, color = c.secondaryLabel)
                }
            }
            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The web player, with pictures of it; the account page that follows is how you get into it. */
@Composable
private fun OnTheWeb() {
    Heading(tr("The web player", "Web oynatıcı"), tr("LiquidTube now lives on your computer too.", "LiquidTube artık bilgisayarınızda da."))
    listOf(R.drawable.whatsnew_web, R.drawable.whatsnew_player).forEach { picture ->
        Image(
            painterResource(picture), null, contentScale = ContentScale.FillWidth,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp).fillMaxWidth()
                .clip(RoundedCornerShape(18.dp)).border(1.dp, AppTheme.colors.separator, RoundedCornerShape(18.dp)),
        )
    }
    Spacer(Modifier.height(10.dp))
    Fact(Icons.Rounded.Computer, "yilansoft.com/liquidtube/webplayer", tr("The same glass look, made for a mouse and a big screen.", "Aynı cam görünüm; fare ve büyük ekran için."))
    Fact(Icons.Rounded.Devices, tr("Live control", "Canlı kontrol"), tr("Play, pause, seek and move the music between phone and computer.", "Telefon ve bilgisayar arasında oynatın, duraklatın, ilerletin, aktarın."))
    Fact(Icons.Rounded.Sync, tr("Everything in sync", "Her şey eşitlenir"), tr("Favorites, history, stats, searches and settings.", "Favoriler, geçmiş, istatistikler, aramalar ve ayarlar."))
    Fact(Icons.Rounded.QrCodeScanner, tr("Sign in with a QR code", "Karekodla giriş"), tr("Point your phone at the code on the website. No typing.", "Telefonu sitedeki koda tutun. Yazmaya gerek yok."))
}

/** Podcasts, with pictures of the tab drifting past. */
@Composable
private fun PodcastsPage() {
    Heading(tr("Podcasts", "Podcast"), tr("Shows picked for you, and your place in every episode.", "Size göre seçilmiş programlar ve her bölümde kaldığınız yer."))
    com.enes.liquidtube.ui.help.DriftingPictures(
        listOf(R.drawable.news_pod_1, R.drawable.news_pod_2, R.drawable.news_pod_3),
        Modifier.padding(vertical = 6.dp),
    )
    Spacer(Modifier.height(10.dp))
    Fact(Icons.Rounded.Podcasts, tr("A tab of their own", "Kendi sekmesi"), tr("Topic chips, popular shows and suggestions from what you play.", "Konu etiketleri, popüler programlar ve dinlediklerinize göre öneriler."))
    Fact(Icons.Rounded.History, tr("Carry on anywhere", "Her yerden devam"), tr("Each episode remembers where you stopped, on every device.", "Her bölüm kaldığınız yeri her cihazda hatırlar."))
    Fact(Icons.Rounded.FastForward, tr("Made for long listening", "Uzun dinleme için"), tr("15 and 30 second skips, and sponsor reads jumped over.", "15 ve 30 saniye atlama; reklamlar atlanır."))
}

@Composable
private fun AllSet() {
    val c = AppTheme.colors
    val settings = LocalPlayerConnection.current?.settings
    Spacer(Modifier.height(60.dp))
    Box(
        Modifier.size(112.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c.accent, c.accent.copy(alpha = 0.65f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(60.dp)) }
    Heading(
        tr("You're all set", "Her şey hazır"),
        tr("For your own playlists and likes, sign in to YouTube Music from your profile.", "Kendi listeleriniz ve beğenileriniz için profilinizden YouTube Music'e giriş yapın."),
    )
    Fact(Icons.Rounded.Help, tr("Forgot a gesture?", "Bir hareketi mi unuttunuz?"), tr("Settings → Help & Feedback has them all, and this tour again.", "Ayarlar → Yardım ve Geri Bildirim'de hepsi ve bu tur var."))
    if (settings != null) {
        val countPlays by settings.countPlays.collectAsStateWithLifecycle()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).clip(RoundedCornerShape(18.dp)).background(c.elevated).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Anonymous Usage Data", "Anonim Kullanım Verisi"), style = AppTheme.type.headline, color = c.label)
                Text(tr("Totals only; nothing says who you are.", "Yalnızca toplamlar; kim olduğunuz belli olmaz."), style = AppTheme.type.footnote, color = c.secondaryLabel)
            }
            Spacer(Modifier.width(12.dp))
            Switch(countPlays, settings::setCountPlays, colors = com.enes.liquidtube.ui.components.accentSwitchColors())
        }
    }
}
