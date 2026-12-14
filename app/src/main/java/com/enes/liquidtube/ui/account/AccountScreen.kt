package com.enes.liquidtube.ui.account

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.fillMaxHeight
import com.enes.liquidtube.sync.LiquidAccountPage
import com.enes.liquidtube.ui.help.HelpPage
import androidx.compose.material.icons.rounded.HelpOutline

import androidx.compose.foundation.layout.imePadding
import com.enes.liquidtube.ui.theme.tr
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.HorizontalDivider
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Image
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import com.enes.liquidtube.ui.components.SegmentedControl
import com.enes.liquidtube.ui.glass.glassSource
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Language
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.enes.liquidtube.playback.LocalPlayerConnection
import com.enes.liquidtube.ui.components.Gutter
import com.enes.liquidtube.ui.components.LargeTitle
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.library.BackRow
import com.enes.liquidtube.ui.theme.AppTheme

/** Settings sub-screen routes, shared with the navigation graph. */
object SettingsRoute {
    const val ACCOUNT = "settings/account"
    const val YOUTUBE = "settings/youtube"
    const val PLAYBACK = "settings/playback"
    const val LYRICS = "settings/lyrics"
    const val DOWNLOADS = "settings/downloads"
    const val APPEARANCE = "settings/appearance"
    const val IMPORT = "settings/import"
    const val BACKUP = "settings/backup"
    const val GENERAL = "settings/general"
    const val ABOUT = "settings/about"
    const val HELP = "settings/help"
    const val GUIDE = "settings/guide"
    const val LANGUAGE = "settings/language"
}

private val SwitchGreen @Composable get() = com.enes.liquidtube.ui.components.accentSwitchColors()

// ============================================================ Settings hub

/**
 * The settings home: the account at the top, then rows that open a focused screen for each
 * area. Keeps the long list of toggles off one endless page.
 */
@Composable
fun AccountScreen(onBack: () -> Unit, onSignIn: () -> Unit, onOpen: (String) -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val auth = connection.auth
    val loggedIn by auth.isLoggedIn.collectAsStateWithLifecycle()
    val account by auth.account.collectAsStateWithLifecycle()
    val c = AppTheme.colors

    SettingsScaffold(tr("Settings", "Ayarlar"), onBack, backLabel = tr("Back", "Geri")) {
        Spacer(Modifier.height(10.dp))

        NavGroup {
            com.enes.liquidtube.sync.LiquidAccountCard { onOpen(SettingsRoute.ACCOUNT) }
            NavDivider()
            com.enes.liquidtube.sync.AccountCard(
                title = if (loggedIn) account?.name ?: tr("Signed in", "Giriş yapıldı") else tr("Sign in to YouTube Music", "YouTube Music'e giriş yap"),
                subtitle = if (loggedIn) account?.handle ?: "YouTube Music" else tr("Your home, playlists and likes", "Ana sayfanız, listeleriniz ve beğenileriniz"),
                monogram = "▶", photoUrl = account?.photoUrl, tint = Color(0xFFFF0033),
            ) { onOpen(SettingsRoute.YOUTUBE) }
        }
        NavGroup {
            SettingsNavRow(Icons.Rounded.PlayArrow, Color(0xFF0A84FF), tr("Playback", "Oynatma"), tr("Audio quality, sound, crossfade, stations", "Ses kalitesi, ses, geçiş, istasyonlar")) { onOpen(SettingsRoute.PLAYBACK) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Lyrics, Color(0xFFBF5AF2), tr("Lyrics", "Şarkı Sözleri"), tr("Lock screen, translation, screen saver", "Kilit ekranı, çeviri, ekran koruyucu")) { onOpen(SettingsRoute.LYRICS) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Download, Color(0xFF30D158), tr("Downloads & Storage", "İndirmeler ve Depolama"), tr("Offline Mix, cache, mobile data", "Çevrimdışı Karışım, önbellek, mobil veri")) { onOpen(SettingsRoute.DOWNLOADS) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Palette, Color(0xFFFF375F), tr("Appearance", "Görünüm"), tr("Theme, accent, background", "Tema, vurgu, arka plan")) { onOpen(SettingsRoute.APPEARANCE) }
        }

        NavGroup {
            SettingsNavRow(Icons.Rounded.ImportExport, Color(0xFFFF9F0A), tr("Import Playlists", "Listeleri İçe Aktar"), tr("From Spotify or Apple Music", "Spotify veya Apple Music'ten")) { onOpen(SettingsRoute.IMPORT) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.CloudUpload, Color(0xFF32ADE6), tr("Backup", "Yedekleme"), tr("Favorites, stats, history & settings", "Favoriler, istatistikler, geçmiş ve ayarlar")) { onOpen(SettingsRoute.BACKUP) }
        }

        NavGroup {
            SettingsNavRow(Icons.Rounded.Settings, Color(0xFF8E8E93), tr("General", "Genel"), tr("Resume, alerts", "Devam etme, bildirimler")) { onOpen(SettingsRoute.GENERAL) }
            NavDivider()
            // The language has its own page (as in LiquidSurf); the row says which one is in use.
            val appLanguage by connection.settings.appLanguage.collectAsStateWithLifecycle()
            SettingsNavRow(Icons.Rounded.Language, Color(0xFF0A84FF), tr("Language", "Dil"), languageLabel(appLanguage)) { onOpen(SettingsRoute.LANGUAGE) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.HelpOutline, Color(0xFF5E5CE6), tr("Help & Feedback", "Yardım ve Geri Bildirim"), tr("Gesture guide, web player, report a problem", "Hareket rehberi, web oynatıcı, sorun bildir")) { onOpen(SettingsRoute.HELP) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Info, Color(0xFF8E8E93), tr("About", "Hakkında"), tr("Version and updates", "Sürüm ve güncellemeler")) { onOpen(SettingsRoute.ABOUT) }
        }

        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Accounts

@Composable
fun LiquidAccountScreen(onBack: () -> Unit) {
    SettingsScaffold(tr("YılanSoft Account", "YılanSoft Hesabı"), onBack) {
        LiquidAccountPage()
        Spacer(Modifier.height(140.dp))
    }
}

@Composable
fun YouTubeAccountScreen(onBack: () -> Unit, onSignIn: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val loggedIn by connection.auth.isLoggedIn.collectAsStateWithLifecycle()
    val account by connection.auth.account.collectAsStateWithLifecycle()
    val c = AppTheme.colors
    SettingsScaffold("YouTube Music", onBack) {
        com.enes.liquidtube.sync.AccountHeader(
            if (loggedIn) account?.name ?: tr("Signed in", "Giriş yapıldı") else tr("Not signed in", "Giriş yapılmadı"),
            account?.handle ?: "YouTube Music", "▶", account?.photoUrl, Color(0xFFFF0033),
        )
        Text(
            if (loggedIn) tr("Home, Library and Liked Songs come from your YouTube Music account. Favoriting a song also likes it there.", "Ana Sayfa, Kitaplık ve Beğenilen Şarkılar YouTube Music hesabınızdan gelir. Bir şarkıyı favorilere eklemek onu orada da beğenir.")
            else tr("Sign in with your Google account to get your personal YouTube Music home, playlists, albums, artists and liked songs.", "Kişisel YouTube Music ana sayfanız, çalma listeleriniz, albümleriniz, sanatçılarınız ve beğendiğiniz şarkılar için Google hesabınızla giriş yapın."),
            style = AppTheme.type.footnote, color = c.secondaryLabel,
            modifier = Modifier.padding(horizontal = Gutter + 4.dp, vertical = 10.dp),
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)) {
            if (loggedIn) WideButton(tr("Sign Out", "Çıkış Yap"), destructive = true, danger = true) {
                com.enes.liquidtube.ui.components.Confirm.signOut("YouTube Music", tr("Home, your playlists and likes stop loading until you sign in again. Downloads stay.", "Yeniden giriş yapana kadar ana sayfa, listeleriniz ve beğenileriniz yüklenmez. İndirmeler kalır.")) { connection.auth.logout() }
            }
            else WideButton(tr("Sign in to YouTube Music", "YouTube Music'e giriş yap"), onClick = onSignIn)
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Help

@Composable
fun HelpScreen(onBack: () -> Unit, onGuide: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    SettingsScaffold(tr("Help & Feedback", "Yardım ve Geri Bildirim"), onBack) {
        HelpPage(onGuide = onGuide, onTour = { connection.settings.replayOnboarding() })
        Spacer(Modifier.height(140.dp))
    }
}

@Composable
fun GestureGuideScreen(onBack: () -> Unit) {
    SettingsScaffold(tr("Gesture Guide", "Hareket Rehberi"), onBack) {
        com.enes.liquidtube.ui.help.GestureList()
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Playback

@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val loggedIn by connection.auth.isLoggedIn.collectAsStateWithLifecycle()
    val c = AppTheme.colors
    SettingsScaffold(tr("Playback", "Oynatma"), onBack) {
        SettingsGroup(tr("AUDIO QUALITY", "SES KALİTESİ")) {
            val premiumOn by connection.settings.premiumAudio.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Premium Audio (256kbps)", "Premium Ses (256kbps)"),
                tr("Uses your YouTube Music Premium streams. Falls back to standard quality (~150kbps) whenever YouTube blocks them.", "YouTube Music Premium yayınlarınızı kullanır. YouTube engellediğinde standart kaliteye (~150kbps) döner."),
                // Signed out it cannot work: shown off and not switchable (the setting itself is kept for when you sign in).
                premiumOn && loggedIn, connection.settings::setPremiumAudio, enabled = loggedIn,
            )
            if (premiumOn && loggedIn) {
                val pending by connection.upgrader.pending.collectAsStateWithLifecycle()
                val upgrading by connection.upgrader.running.collectAsStateWithLifecycle()
                val upgraded = connection.quality.premiumIds.collectAsStateWithLifecycle().value.size
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(tr("Upgrade Saved Songs", "Kayıtlı Şarkıları Yükselt"), style = AppTheme.type.body, color = c.label)
                    Text(
                        when {
                            upgrading -> tr("Upgrading to 256kbps… %s left", "256kbps'e yükseltiliyor… %1\$s kaldı").format(pending)
                            pending > 0 -> tr("%s saved songs will be upgraded to 256kbps on Wi-Fi. %s already are.", "%1\$s kayıtlı şarkı Wi-Fi'da 256kbps'e yükseltilecek. %2\$s tanesi zaten yükseltildi.").format(pending, upgraded)
                            else -> tr("All saved songs are 256kbps (%s).", "Tüm kayıtlı şarkılar 256kbps (%1\$s).").format(upgraded)
                        },
                        style = AppTheme.type.footnote, color = c.secondaryLabel,
                    )
                }
            }
        }
        Text(
            if (loggedIn) tr("Premium Audio needs a signed-in YouTube Music Premium account.", "Premium Ses için YouTube Music Premium hesabıyla giriş yapılmalı.")
            else tr("Sign in to use Premium Audio.", "Premium Ses için giriş yapın."),
            style = AppTheme.type.footnote,
            color = c.secondaryLabel,
            modifier = Modifier.padding(horizontal = Gutter + 16.dp, vertical = 8.dp),
        )

        SettingsGroup(tr("SOUND", "SES")) {
            val eq by connection.settings.eqPreset.collectAsStateWithLifecycle()
            val soundCheck by connection.settings.soundCheck.collectAsStateWithLifecycle()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Equalizer", "Ekolayzır"), style = AppTheme.type.body, color = c.label)
                Spacer(Modifier.height(10.dp))
                com.enes.liquidtube.ui.components.FilterChips(
                    options = com.enes.liquidtube.playback.AudioFx.PRESETS,
                    selected = com.enes.liquidtube.playback.AudioFx.PRESETS.firstOrNull { it.id == eq } ?: com.enes.liquidtube.playback.AudioFx.PRESETS.first(),
                    label = { it.label },
                    onSelect = { connection.settings.setEqPreset(it.id) },
                    edge = 0.dp,
                )
            }
            SwitchRow(
                tr("Sound Check", "Ses Dengeleme"),
                tr("Plays every song at the same volume, using YouTube’s loudness data.", "YouTube'un ses yüksekliği verisiyle her şarkıyı aynı seviyede çalar."),
                soundCheck, connection.settings::setSoundCheck,
            )
        }

        SettingsGroup(tr("CROSSFADE", "GEÇİŞ EFEKTİ")) {
            val crossfade by connection.settings.crossfadeSeconds.collectAsStateWithLifecycle()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    if (crossfade == 0) tr("Off — gapless", "Kapalı — boşluksuz") else tr("%s seconds", "%1\$s saniye").format(crossfade),
                    style = AppTheme.type.body, color = c.label,
                )
                Text(
                    tr("Fade songs into each other, like AutoMix. Off plays albums gaplessly.", "Şarkıları AutoMix gibi birbirine geçirir. Kapalıyken albümler boşluksuz çalar."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(10.dp))
                com.enes.liquidtube.ui.components.FilterChips(
                    options = listOf(0, 3, 6, 9, 12),
                    selected = crossfade,
                    label = { if (it == 0) tr("Off", "Kapalı") else "${it}s" },
                    onSelect = connection.settings::setCrossfadeSeconds,
                    edge = 0.dp,
                )
            }
        }

        SettingsGroup(tr("SKIPPING", "ATLAMA")) {
            val autoSkip by connection.settings.autoSkip.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Skip Automatically", "Otomatik Atla"),
                tr("Skips long intros, instrumental breaks and silence. Off shows a Skip button instead.", "Uzun girişleri, enstrümantal araları ve sessizliği atlar. Kapalıyken bunun yerine Atla düğmesi gösterilir."),
                autoSkip, connection.settings::setAutoSkip,
            )
            val skipSponsors by connection.settings.skipSponsors.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Skip Sponsors in Podcasts", "Podcast Reklamlarını Atla"),
                tr("Jumps over paid reads that listeners have marked. Timings from SponsorBlock (sponsor.ajay.app); not every episode has them.", "Dinleyicilerin işaretlediği reklam bölümlerini atlar. Zamanlamalar SponsorBlock’tan (sponsor.ajay.app); her bölümde bulunmaz."),
                skipSponsors, connection.settings::setSkipSponsors,
            )
        }

        SettingsGroup(tr("AUTOPLAY", "OTOMATİK OYNATMA")) {
            val autoplay by connection.settings.autoplay.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Keep Playing", "Çalmaya Devam Et"),
                tr("When the queue ends, keep the music going with similar songs.", "Sıra bittiğinde benzer şarkılarla müziği sürdürür."),
                autoplay, connection.settings::setAutoplay,
            )
        }

        SettingsGroup(tr("STATIONS", "İSTASYONLAR")) {
            val style by connection.settings.stationStyle.collectAsStateWithLifecycle()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    when (style) {
                        "familiar" -> tr("Familiar", "Tanıdık")
                        "discovery" -> tr("Discovery", "Keşif")
                        else -> tr("Balanced", "Dengeli")
                    },
                    style = AppTheme.type.body, color = c.label,
                )
                Text(
                    when (style) {
                        "familiar" -> tr("Stations and Autoplay mix in your favorites and most-played songs.", "İstasyonlar ve Otomatik Oynatma, favorilerinizi ve en çok dinlediklerinizi karıştırır.")
                        "discovery" -> tr("Stations and Autoplay skip songs you already play a lot, so you hear new music.", "İstasyonlar ve Otomatik Oynatma çok dinlediğiniz şarkıları atlar, böylece yeni müzik duyarsınız.")
                        else -> tr("Stations play YouTube Music’s radio as it is.", "İstasyonlar YouTube Music radyosunu olduğu gibi çalar.")
                    },
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(10.dp))
                // Three short options: a segmented control (chips are for longer lists).
                val styles = listOf("familiar", "balanced", "discovery")
                SegmentedControl(
                    listOf(tr("Familiar", "Tanıdık"), tr("Balanced", "Dengeli"), tr("Discovery", "Keşif")),
                    styles.indexOf(style).let { if (it < 0) 1 else it },
                ) { connection.settings.setStationStyle(styles[it]) }
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Lyrics

@Composable
fun LyricsSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    SettingsScaffold(tr("Lyrics", "Şarkı Sözleri"), onBack) {
        SettingsGroup(tr("ON THE LOCK SCREEN AND IN LYRICS", "KİLİT EKRANI VE SÖZLER")) {
            val lockLyrics by connection.settings.lockScreenLyrics.collectAsStateWithLifecycle()
            val translateTo by connection.settings.translateTo.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Lyrics on Lock Screen", "Kilit Ekranında Sözler"),
                tr("The line being sung shows under the song title on the lock screen and in the notification.", "Söylenen satır, kilit ekranında ve bildirimde şarkı adının altında görünür."),
                lockLyrics, connection.settings::setLockScreenLyrics,
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Translate Lyrics To", "Sözleri Şu Dile Çevir"), style = AppTheme.type.body, color = c.label)
                Text(
                    tr("Tap the translate button above the lyrics to show a translation under each line.", "Her satırın altında çeviri görmek için sözlerin üstündeki çeviri düğmesine dokunun."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(10.dp))
                com.enes.liquidtube.ui.components.FilterChips(
                    options = com.enes.liquidtube.data.LyricsTranslator.LANGUAGES,
                    selected = com.enes.liquidtube.data.LyricsTranslator.LANGUAGES.firstOrNull { it.first == translateTo }
                        ?: com.enes.liquidtube.data.LyricsTranslator.LANGUAGES.first(),
                    // Each language by its own name, as in App Language ("Deutsch", "Türkçe").
                    label = { languageLabel(it.first) },
                    onSelect = { connection.settings.setTranslateTo(it.first) },
                    edge = 0.dp,
                )
            }
            val context = LocalContext.current
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_DREAM_SETTINGS))
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(tr("Screen Saver While Charging", "Şarj Olurken Ekran Koruyucu"), style = AppTheme.type.body, color = c.accent)
                Text(
                    tr("Shows the cover and the lyrics while your phone charges. Tap, then choose LiquidTube as the screen saver.", "Telefonunuz şarj olurken kapağı ve sözleri gösterir. Dokunun, ardından ekran koruyucu olarak LiquidTube'u seçin."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Downloads & Storage

@Composable
fun DownloadsSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    SettingsScaffold(tr("Downloads & Storage", "İndirmeler ve Depolama"), onBack) {
        SettingsGroup(tr("MOBILE DATA", "MOBİL VERİ")) {
            val dataSaver by connection.settings.dataSaver.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Data Saver", "Veri Tasarrufu"),
                tr("Stream at the lowest quality to save mobile data.", "Mobil veriden tasarruf için en düşük kalitede çal."),
                dataSaver, connection.settings::setDataSaver,
            )
        }

        SettingsGroup(tr("OFFLINE MIX", "ÇEVRİMDIŞI MİKS")) {
            val smart by connection.settings.smartDownloads.collectAsStateWithLifecycle()
            val size by connection.settings.smartSize.collectAsStateWithLifecycle()
            val cellular by connection.settings.smartOnCellular.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Smart Downloads", "Akıllı İndirmeler"),
                tr("Keeps your favorites, liked and most-played songs downloaded automatically, so there is always music offline.", "Favorilerinizi, beğendiklerinizi ve en çok dinlediklerinizi otomatik indirir; böylece çevrimdışıyken de hep müzik olur."),
                smart,
                { on ->
                    if (on) { connection.settings.setSmartDownloads(true); connection.smart.refresh() }
                    // Turning it off deletes the Offline Mix's songs from the phone: asked first.
                    else com.enes.liquidtube.ui.components.Confirm.ask(
                        tr("Turn off Smart Downloads?", "Akıllı İndirmeler kapatılsın mı?"),
                        tr("The Offline Mix’s songs are deleted from the phone. Songs you downloaded yourself stay.", "Çevrimdışı Karışım'ın şarkıları telefondan silinir. Kendi indirdiğiniz şarkılar kalır."),
                        tr("Turn Off", "Kapat"),
                    ) { connection.settings.setSmartDownloads(false); connection.downloads.pruneAuto(emptySet()); connection.smart.clearMix() }
                },
            )
            if (smart) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(tr("Mix Size", "Karışım Boyutu"), style = AppTheme.type.body, color = c.label)
                    Spacer(Modifier.height(8.dp))
                    val sizes = listOf(25, 50, 100, 200)
                    SegmentedControl(sizes.map { tr("%s songs", "%1\$s şarkı").format(it) }, sizes.indexOf(size).coerceAtLeast(0)) { connection.settings.setSmartSize(sizes[it]); connection.smart.refresh() }
                }
                SwitchRow(
                    tr("Use Mobile Data", "Mobil Veri Kullan"),
                    tr("Off: the mix only downloads on Wi-Fi.", "Kapalı: karışım yalnızca Wi-Fi'da indirilir."),
                    cellular,
                    { connection.settings.setSmartOnCellular(it); if (it) connection.smart.refresh() },
                )
            }
        }

        SettingsGroup(tr("LISTENING CACHE", "DİNLEME ÖNBELLEĞİ")) {
            val cacheMb by connection.settings.cacheSizeMb.collectAsStateWithLifecycle()
            val used by connection.playCache.bytesUsed.collectAsStateWithLifecycle()
            val cachedCount = connection.playCache.cached.collectAsStateWithLifecycle().value.size
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                val mb = used / 1_048_576f
                val usedText = if (mb >= 1024f) "%.1f GB".format(mb / 1024f) else "%.0f MB".format(mb)
                Text(tr("%s used · %s %s ready offline", "%1\$s kullanılıyor · %2\$s şarkı çevrimdışı hazır").format(usedText, cachedCount, if (cachedCount == 1) tr("song", "şarkı") else tr("songs", "şarkı")), style = AppTheme.type.body, color = c.label)
                Text(
                    tr("Every song you play is saved as it streams, so it works offline afterwards. The least recently played go first when it’s full.", "Çaldığınız her şarkı çalarken kaydedilir, böylece sonra çevrimdışı da çalar. Dolunca en uzun süredir çalınmayanlar silinir."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(10.dp))
                com.enes.liquidtube.ui.components.FilterChips(
                    options = listOf(512, 1024, 2048, 4096, 8192),
                    selected = cacheMb,
                    label = { if (it < 1024) "$it MB" else "${it / 1024} GB" },
                    onSelect = { connection.settings.setCacheSizeMb(it); connection.playCache.trim() },
                    edge = 0.dp,
                )
                Spacer(Modifier.height(6.dp))
                // Destructive: system red with a bin, so it never looks like the page's ordinary (accent) actions.
                Row(Modifier.clickable {
                    com.enes.liquidtube.ui.components.Confirm.ask(tr("Clear the cache?", "Önbellek temizlensin mi?"), tr("Songs saved while playing are deleted from the phone and stream again next time. Downloads stay.", "Çalarken kaydedilen şarkılar telefondan silinir ve bir dahaki sefere yeniden akışla çalınır. İndirmeler kalır."), tr("Clear", "Temizle")) { connection.playCache.clear() }
                }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = DangerRed, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("Clear Cache", "Önbelleği Temizle"), style = AppTheme.type.body, color = DangerRed)
                }
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Appearance

@Composable
fun AppearanceSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    SettingsScaffold(tr("Appearance", "Görünüm"), onBack) {
        SettingsGroup(tr("THEME AND COLOUR", "TEMA VE RENK")) {
            val accent by connection.settings.accent.collectAsStateWithLifecycle()
            val wash by connection.settings.background.collectAsStateWithLifecycle()
            val themeMode by connection.settings.themeMode.collectAsStateWithLifecycle()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 12.dp)) {
                Text(tr("Theme", "Tema"), style = AppTheme.type.body, color = c.label)
                Spacer(Modifier.height(10.dp))
                val modes = listOf("system", "light", "dark")
                SegmentedControl(
                    listOf(tr("System", "Sistem"), tr("Light", "Açık"), tr("Dark", "Koyu")),
                    selected = modes.indexOf(themeMode).coerceAtLeast(0),
                ) { connection.settings.setThemeMode(modes[it]) }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Accent Color", "Vurgu Rengi"), style = AppTheme.type.body, color = c.label)
                Spacer(Modifier.height(10.dp))
                // All the swatches (the palette and From Artwork) fit the card: smaller and closer on a narrow screen,
                // rather than the last one cut at the edge.
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val count = com.enes.liquidtube.ui.theme.AccentPalette.size + 1
                val (swatch, gap) = com.enes.liquidtube.ui.components.swatchFit(maxWidth, count)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    com.enes.liquidtube.ui.theme.AccentPalette.forEachIndexed { i, (name, color) ->
                        Box(
                            Modifier
                                .size(swatch)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { connection.settings.setAccent(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (i == accent) Icon(Icons.Rounded.Check, name, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    val artwork = com.enes.liquidtube.ui.theme.ACCENT_ARTWORK
                    Box(
                        Modifier
                            .size(swatch)
                            .clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Brush.sweepGradient(com.enes.liquidtube.ui.theme.AccentPalette.map { it.second } + com.enes.liquidtube.ui.theme.AccentPalette.first().second))
                            .clickable { connection.settings.setAccent(artwork) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (accent == artwork) Icons.Rounded.Check else Icons.Rounded.Image,
                            tr("From Artwork", "Kapaktan"), tint = Color.White, modifier = Modifier.size(if (accent == artwork) 20.dp else 17.dp),
                        )
                    }
                }
                }
                if (accent == com.enes.liquidtube.ui.theme.ACCENT_ARTWORK) {
                    Spacer(Modifier.height(6.dp))
                    Text(tr("Follows the colours of the cover that’s playing.", "Çalan şarkının kapak renklerini izler."), style = AppTheme.type.footnote, color = c.secondaryLabel)
                }
            }
            Column {
                Text(tr("Background", "Arka Plan"), style = AppTheme.type.body, color = c.label, modifier = Modifier.padding(start = 16.dp, top = 16.dp))
                com.enes.liquidtube.ui.components.BackgroundPicker(connection.settings)
            }
            val refractionState by connection.settings.glassRefraction.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Glass Refraction", "Cam Kırılması"),
                tr("Bend light at the edges of glass. Turn off for plain frosted glass and longer battery life.", "Camın kenarlarında ışığı büker. Düz buzlu cam ve daha uzun pil ömrü için kapatın."),
                refractionState, connection.settings::setGlassRefraction,
            )
            val boxyArt by connection.settings.boxyNowPlaying.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Boxy Cover Art", "Kutu Kapak"),
                tr(
                    "Portrait Now Playing shows a smaller square cover over a blurred background, like the landscape view, instead of the full-screen artwork.",
                    "Dikey Çalınıyor ekranı, tam ekran kapak yerine yatay görünümdeki gibi bulanık arka plan üzerinde daha küçük kare bir kapak gösterir.",
                ),
                boxyArt, connection.settings::setBoxyNowPlaying,
            )
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ General

@Composable
fun GeneralSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    SettingsScaffold(tr("General", "Genel"), onBack) {
        SettingsGroup(tr("PRIVACY", "GİZLİLİK")) {
            val countPlays by connection.settings.countPlays.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Anonymous Usage Data", "Anonim Kullanım Verisi"),
                tr("How long and when you use the app, which features, and while signed out which songs. Nothing says who you are.", "Uygulamayı ne kadar ve ne zaman kullandığınız, hangi özellikler ve oturum kapalıyken hangi şarkılar. Kim olduğunuz belli olmaz."),
                countPlays, connection.settings::setCountPlays,
            )
        }
        SettingsGroup(tr("AUTOMATIC", "OTOMATİK")) {
            val autoResume by connection.settings.autoResume.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val needsPermission = android.os.Build.VERSION.SDK_INT >= 31
            var btGranted by remember {
                mutableStateOf(!needsPermission || androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED)
            }
            val askBluetooth = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            ) { btGranted = it }
            SwitchRow(
                tr("Resume Automatically", "Otomatik Devam Et"),
                tr("Pick up where you left off when you connect headphones, a Bluetooth speaker or your car (if you paused in the last 4 hours).", "Kulaklık, Bluetooth hoparlör veya araba bağlandığında kaldığınız yerden devam eder (son 4 saat içinde durdurduysanız)."),
                autoResume,
                {
                    connection.settings.setAutoResume(it)
                    if (it && !btGranted && needsPermission) askBluetooth.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                },
            )
            if (autoResume && !btGranted) {
                Text(
                    tr("Allow Nearby devices so it also works when LiquidTube is closed", "LiquidTube kapalıyken de çalışması için Yakındaki cihazlar iznini verin"),
                    style = AppTheme.type.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = c.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { askBluetooth.launch(android.Manifest.permission.BLUETOOTH_CONNECT) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
            val alerts by connection.settings.releaseAlerts.collectAsStateWithLifecycle()
            SwitchRow(
                tr("New Release Alerts", "Yeni Çıkış Bildirimleri"),
                tr("A notification when artists you follow put out something new, or a podcast you follow has a new episode.", "Takip ettiğiniz sanatçılar yeni bir şey çıkardığında veya takip ettiğiniz bir podcast yeni bölüm yayınladığında bildirim gelir."),
                alerts, connection.settings::setReleaseAlerts,
            )
            val social by connection.settings.socialAlerts.collectAsStateWithLifecycle()
            SwitchRow(
                tr("Friend & Playlist Alerts", "Arkadaş ve Liste Bildirimleri"),
                tr("A notification for friend requests, and when a friend joins or adds songs to a playlist you share.", "Arkadaşlık istekleri ve bir arkadaşınız ortak listenize katıldığında ya da şarkı eklediğinde bildirim."),
                social, connection.settings::setSocialAlerts,
            )
        }

        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Language

/** The name a language choice is shown by: "System language" for following the phone, else its own name. */
internal fun languageLabel(code: String): String =
    if (code.isEmpty()) tr("System language", "Sistem dili") else com.enes.liquidtube.data.Translations.nativeName(code)

@Composable
fun LanguageSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    val appLanguage by connection.settings.appLanguage.collectAsStateWithLifecycle()
    val options = remember { connection.settings.languageOptions() }
    SettingsScaffold(tr("Language", "Dil"), onBack) {
        Text(
            tr("The language of the app, and of YouTube Music’s recommendations and charts.", "Uygulamanın ve YouTube Music önerilerinin, listelerinin dili."),
            style = AppTheme.type.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Gutter + 16.dp, vertical = 6.dp),
        )
        SettingsGroup("") {
            options.forEach { opt ->
                val chosen = opt.code == appLanguage
                Row(
                    Modifier.fillMaxWidth().clickable { connection.settings.setAppLanguage(opt.code) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(languageLabel(opt.code), style = AppTheme.type.body, color = c.label)
                        // Its name in English too, for someone who landed in a language they do not read.
                        if (opt.code.isNotEmpty() && opt.displayName != opt.nativeName) Text(opt.displayName, style = AppTheme.type.footnote, color = c.secondaryLabel)
                    }
                    if (chosen) Icon(Icons.Rounded.Check, null, tint = c.accent, modifier = Modifier.size(22.dp))
                }
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ About

@Composable
fun AboutSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    SettingsScaffold(tr("About", "Hakkında"), onBack) {
        SettingsGroup(tr("UPDATES", "GÜNCELLEMELER")) {
            val ctx = LocalContext.current
            val updScope = androidx.compose.runtime.rememberCoroutineScope()
            val autoUpdate by connection.settings.autoUpdateCheck.collectAsStateWithLifecycle()
            val available by com.enes.liquidtube.data.AppUpdater.available.collectAsStateWithLifecycle()
            var checking by remember { mutableStateOf(false) }
            // Rows, as in LiquidSurf: what you have, what you can do, then where to read more.
            AboutRow(tr("Version", "Sürüm"), com.enes.liquidtube.data.AppUpdater.currentVersionName(ctx))
            AboutRow(
                if (available != null) tr("Install Update", "Güncellemeyi Yükle") else tr("Check for Updates", "Güncellemeleri Denetle"),
                when {
                    available != null -> tr("Version %s is available.", "%1\$s sürümü hazır.").format(available!!.versionName)
                    checking -> tr("Checking…", "Kontrol ediliyor…")
                    else -> tr("Updates install straight from GitHub, no store needed.", "Güncellemeler mağaza olmadan doğrudan GitHub’dan yüklenir.")
                },
                action = true, below = true,
            ) {
                if (available != null) {
                    com.enes.liquidtube.data.AppUpdater.requestPrompt()
                } else if (!checking) {
                    checking = true
                    updScope.launch {
                        val found = com.enes.liquidtube.data.AppUpdater.check(ctx, notify = false)
                        checking = false
                        if (found == null) Toast.makeText(
                            ctx, tr("You’re up to date", "En son sürümdesiniz"), Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            val autoUpdateScope = connection.settings
            SwitchRow(
                tr("Check Automatically", "Otomatik Denetle"),
                tr("Look for a new version in the background and notify you quietly.", "Arka planda yeni sürüm arar ve sessizce bildirir."),
                autoUpdate, autoUpdateScope::setAutoUpdateCheck,
            )
        }
        SettingsGroup("") {
            val ctx = LocalContext.current
            fun open(url: String) = runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            AboutRow(tr("What’s Changed", "Neler Değişti"), "yilansoft.com/liquidtube/changelog", action = true, below = true) { open("https://yilansoft.com/liquidtube/changelog") }
            AboutRow(tr("Source Code and Licence", "Kaynak Kodu ve Lisans"), "github.com/enes-github/LiquidTube", action = true, below = true) { open("https://github.com/enes-github/LiquidTube") }
        }

        Spacer(Modifier.height(140.dp))
    }
}

/** A row of About: a title and its value (beside it, or [below] it), or an action with a chevron. */
@Composable
private fun AboutRow(title: String, value: String, action: Boolean = false, below: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = if (action) c.accent else c.label)
            if (below && value.isNotEmpty()) Text(value, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (!below) Text(value, style = AppTheme.type.body, color = c.secondaryLabel)
        if (action) Icon(Icons.Rounded.ChevronRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(22.dp))
    }
}

// ============================================================ Backup

@Composable
fun BackupSettingsScreen(onBack: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val c = AppTheme.colors
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val overlay = com.enes.liquidtube.ui.components.LocalOverlay.current
    val toast = { msg: String -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    val exporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) scope.launch {
            com.enes.liquidtube.data.Backup.export(context, uri)
                .onSuccess { toast(tr("Backup saved", "Yedek kaydedildi")) }
                .onFailure { toast(tr("Couldn’t save the backup", "Yedek kaydedilemedi")) }
        }
    }
    val importer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) overlay.prompt(
            com.enes.liquidtube.ui.components.PromptSpec(
                title = tr("Restore Backup?", "Yedek Geri Yüklensin mi?"),
                message = tr("This replaces your favorites, stats, history and settings with the backup’s. LiquidTube restarts afterwards. Type RESTORE to continue.", "Favorileriniz, istatistikleriniz, geçmişiniz ve ayarlarınız yedektekilerle değiştirilir. Ardından LiquidTube yeniden başlar. Devam etmek için RESTORE yazın."),
                placeholder = "RESTORE",
                confirm = tr("Restore", "Geri Yükle"),
                destructive = true,
                onConfirm = { typed ->
                    if (typed.trim().equals("restore", ignoreCase = true)) scope.launch {
                        com.enes.liquidtube.data.Backup.restore(context, uri)
                            .onSuccess { com.enes.liquidtube.data.Backup.restart(context) }
                            .onFailure { toast(tr("That file isn’t an LiquidTube backup", "Bu dosya bir LiquidTube yedeği değil")) }
                    }
                },
            )
        )
    }
    val backup by com.enes.liquidtube.data.AutoBackup.status.collectAsStateWithLifecycle()
    SettingsScaffold(tr("Backup", "Yedekleme"), onBack) {
        com.enes.liquidtube.sync.ServerBackupCard(backup, Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(18.dp))
        SettingsGroup(tr("BACKUP FILE", "YEDEK DOSYASI")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    tr("Save a one-off copy anywhere (Files, email it to yourself), or restore from one. Includes favorites, play counts, Replay stats, Recently Played and settings.", "Tek seferlik bir kopyayı herhangi bir yere kaydedin (Dosyalar, kendinize e-posta) veya ondan geri yükleyin. Favoriler, çalma sayıları, Replay istatistikleri, Son Çalınanlar ve ayarlar dahildir."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
            }
            // Left-aligned action rows, like the rest of Settings (they were centred buttons).
            AboutRow(tr("Save a Copy…", "Kopya Kaydet…"), "", action = true, below = true) {
                connection.library.saveStats()
                val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                exporter.launch("LiquidTube Backup $day.json")
            }
            AboutRow(tr("Restore from Backup…", "Yedekten Geri Yükle…"), "", action = true, below = true) {
                importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ Import Playlists

/**
 * Import a public Spotify / Apple Music playlist: paste its link, and each song is looked up
 * on YouTube Music and gathered into a new playlist on your account. No accounts or keys —
 * it reads the public page the link points at.
 */
@Composable
fun ImportScreen(onBack: () -> Unit, onOpenCollection: (String) -> Unit, onSignIn: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val loggedIn by connection.auth.isLoggedIn.collectAsStateWithLifecycle()
    val c = AppTheme.colors
    val context = LocalContext.current

    var url by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf<com.enes.liquidtube.playback.ImportOutcome?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val source = remember(url) { com.enes.innertube.PlaylistImport.detect(url.trim()) }
    val sourceName = when (source) {
        com.enes.innertube.ImportedPlaylist.Source.SPOTIFY -> "Spotify"
        com.enes.innertube.ImportedPlaylist.Source.APPLE_MUSIC -> "Apple Music"
        null -> null
    }

    SettingsScaffold(tr("Import Playlists", "Listeleri İçe Aktar"), onBack) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)) {
            Text(
                tr("Paste the link to a public Spotify or Apple Music playlist. Each song is found on YouTube Music and saved into a new playlist on your account.",
                    "Herkese açık bir Spotify veya Apple Music çalma listesinin bağlantısını yapıştırın. Her şarkı YouTube Music'te bulunur ve hesabınızda yeni bir çalma listesine kaydedilir."),
                style = AppTheme.type.footnote, color = c.secondaryLabel,
            )
        }

        if (!loggedIn) {
            SettingsGroup(tr("SIGN IN REQUIRED", "GİRİŞ GEREKLİ")) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        tr("Importing creates a playlist on your YouTube Music account, so you need to be signed in.",
                            "İçe aktarma, YouTube Music hesabınızda bir çalma listesi oluşturur; bu yüzden giriş yapmanız gerekir."),
                        style = AppTheme.type.footnote, color = c.secondaryLabel,
                    )
                    Spacer(Modifier.height(12.dp))
                    WideButton(tr("Sign in to YouTube Music", "YouTube Music'e giriş yap"), onClick = onSignIn)
                }
            }
            Spacer(Modifier.height(140.dp))
            return@SettingsScaffold
        }

        SettingsGroup(tr("PLAYLIST LINK", "ÇALMA LİSTESİ BAĞLANTISI")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (c.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.055f))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (url.isEmpty()) {
                            Text("open.spotify.com/playlist/…", style = AppTheme.type.body, color = c.secondaryLabel, maxLines = 1)
                        }
                        BasicTextField(
                            value = url,
                            onValueChange = { url = it; error = null; outcome = null },
                            singleLine = true,
                            enabled = !importing,
                            textStyle = AppTheme.type.body.copy(color = c.label),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.fill)
                            .clickable {
                                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                                clip?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.let { url = it.trim(); error = null; outcome = null }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.ContentPaste, tr("Paste", "Yapıştır"), tint = c.label, modifier = Modifier.size(20.dp))
                    }
                }
                if (url.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (sourceName != null) tr("%s playlist detected", "%1\$s listesi algılandı").format(sourceName)
                        else tr("That doesn’t look like a Spotify or Apple Music playlist link.", "Bu bir Spotify veya Apple Music liste bağlantısına benzemiyor."),
                        style = AppTheme.type.footnote,
                        color = if (sourceName != null) Color(0xFF34C759) else c.secondaryLabel,
                    )
                }
                Spacer(Modifier.height(14.dp))
                WideButton(
                    if (importing) tr("Importing…", "İçe aktarılıyor…") else tr("Import", "İçe Aktar"),
                ) {
                    if (importing || source == null) return@WideButton
                    importing = true; error = null; outcome = null; done = 0; total = 0
                    connection.importPlaylist(
                        url.trim(),
                        onProgress = { d, t, name -> done = d; total = t; working = name },
                        onResult = { res ->
                            importing = false
                            res.onSuccess { outcome = it }
                                .onFailure {
                                    error = when (it) {
                                        is com.enes.innertube.PlaylistImport.ImportError.Unsupported ->
                                            tr("That isn’t a supported playlist link.", "Bu desteklenen bir liste bağlantısı değil.")
                                        else ->
                                            tr("Couldn’t read that playlist. Make sure the link is public and try again.", "Bu çalma listesi okunamadı. Bağlantının herkese açık olduğundan emin olup tekrar deneyin.")
                                    }
                                }
                        },
                    )
                }
            }
        }

        if (importing) {
            SettingsGroup(tr("PROGRESS", "İLERLEME")) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = c.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (total > 0) tr("Matching songs… %s of %s", "Şarkılar eşleştiriliyor… %2\$s içinden %1\$s").format(done, total)
                            else tr("Reading the playlist…", "Çalma listesi okunuyor…"),
                            style = AppTheme.type.body, color = c.label,
                        )
                        if (working.isNotBlank()) Text(working, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                    }
                }
            }
        }

        error?.let { msg ->
            SettingsGroup(tr("COULDN’T IMPORT", "İÇE AKTARILAMADI")) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = c.accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(msg, style = AppTheme.type.body, color = c.label)
                }
            }
        }

        outcome?.let { result ->
            SettingsGroup(tr("DONE", "TAMAMLANDI")) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        tr("Added %s of %s songs to “%s”.", "“%3\$s” listesine %2\$s şarkıdan %1\$s tanesi eklendi.").format(result.matched, result.total, result.name),
                        style = AppTheme.type.body, color = c.label,
                    )
                    if (result.missed.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tr("Couldn’t find %s:", "%1\$s tanesi bulunamadı:").format(result.missed.size),
                            style = AppTheme.type.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                            color = c.secondaryLabel,
                        )
                        result.missed.take(12).forEach {
                            Text("• $it", style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                        }
                        if (result.missed.size > 12) {
                            Text(tr("…and %s more", "…ve %1\$s tane daha").format(result.missed.size - 12), style = AppTheme.type.footnote, color = c.secondaryLabel)
                        }
                    }
                    if (result.playlistId != null) {
                        Spacer(Modifier.height(14.dp))
                        WideButton(tr("Open Playlist", "Listeyi Aç")) {
                            onOpenCollection("VL" + result.playlistId.removePrefix("VL"))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    WideButton(tr("Import Another", "Başka Birini Aktar"), destructive = true) {
                        url = ""; outcome = null; error = null
                    }
                }
            }
        }
        Spacer(Modifier.height(140.dp))
    }
}

// ============================================================ shared pieces

/** Back row + large title + a scrolling column: the frame every settings sub-screen uses. */
@Composable
private fun SettingsScaffold(title: String, onBack: () -> Unit, backLabel: String = tr("Settings", "Ayarlar"), content: @Composable ColumnScope.() -> Unit) {
    // The app's page header (as ScreenScaffold): the back button stays put, and content scrolling under the status bar
    // is blurred behind a frosted edge with the compact title, instead of sliding under the clock.
    val backdrop = com.enes.liquidtube.ui.glass.rememberGlassBackdrop()
    val scroll = rememberScrollState()
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 50.dp.toPx() }
    val collapsed by remember { androidx.compose.runtime.derivedStateOf { scroll.value > threshold } }
    val scrolled by remember { androidx.compose.runtime.derivedStateOf { scroll.value > 4 } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().glassSource(backdrop, AppTheme.colors.background).verticalScroll(scroll)) {
            // The large title on the back button's row; the small title takes the same row once it scrolls away.
            LargeTitle(title, withStatusBar = true, besideBack = true)
            Spacer(Modifier.height(10.dp))
            content()
        }
        com.enes.liquidtube.ui.components.InlineTitleBar(title, visible = collapsed, backdrop = backdrop, scrolled = scrolled)
        com.enes.liquidtube.ui.components.GlassIconButton(
            backdrop, Icons.Rounded.ChevronLeft, backLabel, onBack,
            Modifier.statusBarsPadding().padding(start = 14.dp, top = com.enes.liquidtube.ui.components.BackButtonTop),
        )
    }
}

/** A rounded card holding navigation rows on the hub. */
@Composable
private fun NavGroup(content: @Composable ColumnScope.() -> Unit) {
    val c = AppTheme.colors
    Spacer(Modifier.height(18.dp))
    Column(
        Modifier
            .padding(horizontal = Gutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.elevated),
    ) { content() }
}

@Composable
private fun NavDivider() {
    HorizontalDivider(Modifier.padding(start = 60.dp), thickness = 0.5.dp, color = AppTheme.colors.separator.copy(alpha = SeparatorAlpha))
}

/** iOS-style settings row: a colored icon chip, a title with a subtitle, and a chevron. */
@Composable
private fun SettingsNavRow(icon: ImageVector, chip: Color, title: String, subtitle: String, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().bounceClick(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(chip),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = c.label)
            // Long translations and big fonts: two lines, then "…", never cut mid-word.
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(22.dp))
    }
}

/** A labelled rounded group wrapping a block of settings controls. */
@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    val c = AppTheme.colors
    Spacer(Modifier.height(if (title.isEmpty()) 8.dp else 22.dp))
    if (title.isNotEmpty()) Text(
        title,
        style = AppTheme.type.footnote,
        color = c.secondaryLabel,
        modifier = Modifier.padding(horizontal = Gutter + 16.dp, vertical = 6.dp),
    )
    // Thin lines between the rows of a card (inset like iOS), drawn by the card itself so every page gets the same ones.
    com.enes.liquidtube.ui.components.DividedColumn(
        Modifier
            .padding(horizontal = Gutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.elevated),
        color = c.separator.copy(alpha = SeparatorAlpha), inset = 16.dp,
    ) { content() }
}

/** A title/subtitle on the left and a green toggle on the right — the common settings line. */
@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = c.label)
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
        Spacer(Modifier.width(14.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, colors = SwitchGreen)
    }
}

@Composable
private fun WideButton(label: String, destructive: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .bounceClick(onClick = onClick)
            .clip(RoundedCornerShape(12.dp))
            .background(if (destructive) c.elevated else c.accent),
        contentAlignment = Alignment.Center,
    ) {
        // A danger action (sign out, erase) reads as one: system red, whatever the accent colour is.
        Text(label, style = AppTheme.type.headline, color = if (danger) DangerRed else if (destructive) c.accent else Color.White)
    }
}

/**
 * Google sign-in inside a WebView. Once the flow lands back on music.youtube.com
 * with a session cookie, the cookie is handed to AuthStore and we close.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onDone: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var finished by remember { mutableStateOf(false) }
    val c = AppTheme.colors

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDone,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
    val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    androidx.compose.runtime.SideEffect {
        dialogWindow?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
    Column(Modifier.fillMaxSize().background(c.background).imePadding()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackRow(tr("Cancel", "İptal"), onDone)
            Spacer(Modifier.weight(1f))
            if (loading) {
                CircularProgressIndicator(
                    color = c.secondaryLabel, strokeWidth = 2.dp,
                    modifier = Modifier.padding(end = Gutter).size(20.dp),
                )
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    val cookies = CookieManager.getInstance()
                    cookies.setAcceptCookie(true)
                    cookies.setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            loading = true
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            loading = false
                            if (finished || url == null || !url.startsWith("https://music.youtube.com")) return
                            val cookie = cookies.getCookie("https://music.youtube.com") ?: return
                            if ("SAPISID" !in cookie) return
                            finished = true
                            cookies.flush()
                            if (connection.auth.login(cookie)) {
                                Toast.makeText(context, tr("Signed in", "Giriş yapıldı"), Toast.LENGTH_SHORT).show()
                            }
                            onDone()
                        }
                    }
                    loadUrl(LOGIN_URL)
                }
            },
        )
    }
    }
}

private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=" +
        "https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

/** Names of the lyrics translation languages, in Turkish. */
private val TRANSLATE_LANG_TR = mapOf(
    "" to "Telefon Dili", "en" to "İngilizce", "tr" to "Türkçe", "es" to "İspanyolca",
    "de" to "Almanca", "fr" to "Fransızca", "it" to "İtalyanca", "pt" to "Portekizce",
    "ru" to "Rusça", "ar" to "Arapça", "ja" to "Japonca", "ko" to "Korece",
)

/** One bar with the chosen part filled, as in LiquidSurf. */
/** Destructive actions (clear, sign out): the system red, apart from the accent colour (red by default). */
internal val DangerRed = Color(0xFFFF3B30)

/** How strong the thin row separators in settings cards are. */
private const val SeparatorAlpha = 0.6f
