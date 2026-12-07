package com.enes.liquidtube.ui.account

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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
    const val PLAYBACK = "settings/playback"
    const val LYRICS = "settings/lyrics"
    const val DOWNLOADS = "settings/downloads"
    const val APPEARANCE = "settings/appearance"
    const val IMPORT = "settings/import"
    const val BACKUP = "settings/backup"
    const val GENERAL = "settings/general"
    const val ABOUT = "settings/about"
}

private val SwitchGreen @Composable get() = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White)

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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackRow(tr("Back", "Geri"), onBack)
        LargeTitle(tr("Settings", "Ayarlar"), withStatusBar = false)
        Spacer(Modifier.height(20.dp))

        Column(
            Modifier.fillMaxWidth().padding(horizontal = Gutter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(c.fill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Person, null, tint = c.secondaryLabel, modifier = Modifier.size(56.dp))
                account?.photoUrl?.let {
                    AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(14.dp))

            if (loggedIn) {
                Text(account?.name ?: tr("Signed in", "Giriş yapıldı"), style = AppTheme.type.title2, color = c.label)
                account?.handle?.let { Text(it, style = AppTheme.type.subhead, color = c.secondaryLabel) }
                Spacer(Modifier.height(8.dp))
                Text(
                    tr("Home, Library and Liked Songs come from your YouTube Music account. Favoriting a song also likes it there.", "Ana Sayfa, Kitaplık ve Beğenilen Şarkılar YouTube Music hesabınızdan gelir. Bir şarkıyı favorilere eklemek onu orada da beğenir."),
                    style = AppTheme.type.footnote,
                    color = c.secondaryLabel,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                WideButton(tr("Sign Out", "Çıkış Yap"), destructive = true) { auth.logout() }
            } else {
                Text(tr("Not signed in", "Giriş yapılmadı"), style = AppTheme.type.title2, color = c.label)
                Spacer(Modifier.height(8.dp))
                Text(
                    tr("Sign in with your Google account to get your personal YouTube Music home, playlists, albums, artists and liked songs.", "Kişisel YouTube Music ana sayfanız, çalma listeleriniz, albümleriniz, sanatçılarınız ve beğendiğiniz şarkılar için Google hesabınızla giriş yapın."),
                    style = AppTheme.type.footnote,
                    color = c.secondaryLabel,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))
                WideButton(tr("Sign in with Google", "Google ile Giriş Yap"), onClick = onSignIn)
            }
        }

        Spacer(Modifier.height(30.dp))
        NavGroup {
            SettingsNavRow(Icons.Rounded.PlayArrow, Color(0xFF0A84FF), tr("Playback", "Oynatma"), tr("Audio quality, sound, crossfade, stations", "Ses kalitesi, ses, geçiş, istasyonlar")) { onOpen(SettingsRoute.PLAYBACK) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Lyrics, Color(0xFFBF5AF2), tr("Lyrics", "Şarkı Sözleri"), tr("Lock screen, translation, screen saver", "Kilit ekranı, çeviri, ekran koruyucu")) { onOpen(SettingsRoute.LYRICS) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Download, Color(0xFF30D158), tr("Downloads & Storage", "İndirmeler ve Depolama"), tr("Offline Mix, cache, mobile data", "Çevrimdışı Miks, önbellek, mobil veri")) { onOpen(SettingsRoute.DOWNLOADS) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Palette, Color(0xFFFF375F), tr("Appearance", "Görünüm"), tr("Accent color, glass, cover art", "Vurgu rengi, cam, kapak")) { onOpen(SettingsRoute.APPEARANCE) }
        }

        NavGroup {
            SettingsNavRow(Icons.Rounded.ImportExport, Color(0xFFFF9F0A), tr("Import Playlists", "Listeleri İçe Aktar"), tr("From Spotify or Apple Music", "Spotify veya Apple Music'ten")) { onOpen(SettingsRoute.IMPORT) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.CloudUpload, Color(0xFF32ADE6), tr("Backup", "Yedekleme"), tr("Favorites, stats, history & settings", "Favoriler, istatistikler, geçmiş ve ayarlar")) { onOpen(SettingsRoute.BACKUP) }
        }

        NavGroup {
            SettingsNavRow(Icons.Rounded.Settings, Color(0xFF8E8E93), tr("General", "Genel"), tr("Resume, alerts, language", "Devam etme, bildirimler, dil")) { onOpen(SettingsRoute.GENERAL) }
            NavDivider()
            SettingsNavRow(Icons.Rounded.Info, Color(0xFF8E8E93), tr("About", "Hakkında"), tr("Updates and help", "Güncellemeler ve yardım")) { onOpen(SettingsRoute.ABOUT) }
        }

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
                premiumOn, connection.settings::setPremiumAudio,
            )
            if (premiumOn) {
                val pending by connection.upgrader.pending.collectAsStateWithLifecycle()
                val upgrading by connection.upgrader.running.collectAsStateWithLifecycle()
                val upgraded = connection.quality.premiumIds.collectAsStateWithLifecycle().value.size
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(tr("Upgrade Saved Songs", "Kayıtlı Şarkıları Yükselt"), style = AppTheme.type.body, color = c.label)
                    Text(
                        when {
                            upgrading -> tr("Upgrading to 256kbps… $pending left", "256kbps'e yükseltiliyor… $pending kaldı")
                            pending > 0 -> tr("$pending saved songs will be upgraded to 256kbps on Wi-Fi. $upgraded already are.", "$pending kayıtlı şarkı Wi-Fi'da 256kbps'e yükseltilecek. $upgraded tanesi zaten yükseltildi.")
                            else -> tr("All saved songs are 256kbps ($upgraded).", "Tüm kayıtlı şarkılar 256kbps ($upgraded).")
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
                    if (crossfade == 0) tr("Off — gapless", "Kapalı — boşluksuz") else tr("$crossfade seconds", "$crossfade saniye"),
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
                com.enes.liquidtube.ui.components.FilterChips(
                    options = listOf("familiar", "balanced", "discovery"),
                    selected = style,
                    label = { it.replaceFirstChar { ch -> ch.uppercase() } },
                    onSelect = connection.settings::setStationStyle,
                    edge = 0.dp,
                )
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
        SettingsGroup(tr("LYRICS", "ŞARKI SÖZLERİ")) {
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
                    label = { tr(it.second, TRANSLATE_LANG_TR[it.first] ?: it.second) },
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
                    connection.settings.setSmartDownloads(on)
                    if (on) connection.smart.refresh() else { connection.downloads.pruneAuto(emptySet()); connection.smart.clearMix() }
                },
            )
            if (smart) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(tr("Mix Size", "Miks Boyutu"), style = AppTheme.type.body, color = c.label)
                    Spacer(Modifier.height(8.dp))
                    com.enes.liquidtube.ui.components.FilterChips(
                        options = listOf(25, 50, 100, 200),
                        selected = size,
                        label = { tr("$it songs", "$it şarkı") },
                        onSelect = { connection.settings.setSmartSize(it); connection.smart.refresh() },
                        edge = 0.dp,
                    )
                }
                SwitchRow(
                    tr("Use Mobile Data", "Mobil Veri Kullan"),
                    tr("Off: the mix only downloads on Wi-Fi.", "Kapalı: miks yalnızca Wi-Fi'da indirilir."),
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
                Text(tr("$usedText used · $cachedCount ${if (cachedCount == 1) "song" else "songs"} ready offline", "$usedText kullanılıyor · $cachedCount şarkı çevrimdışı hazır"), style = AppTheme.type.body, color = c.label)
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
                Text(
                    tr("Clear Cache", "Önbelleği Temizle"),
                    style = AppTheme.type.body,
                    color = c.accent,
                    modifier = Modifier.clickable { connection.playCache.clear() }.padding(vertical = 8.dp),
                )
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
        SettingsGroup(tr("APPEARANCE", "GÖRÜNÜM")) {
            val accent by connection.settings.accent.collectAsStateWithLifecycle()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Accent Color", "Vurgu Rengi"), style = AppTheme.type.body, color = c.label)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    com.enes.liquidtube.ui.theme.AccentPalette.forEachIndexed { i, (name, color) ->
                        Box(
                            Modifier
                                .size(34.dp)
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
                            .size(34.dp)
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
                if (accent == com.enes.liquidtube.ui.theme.ACCENT_ARTWORK) {
                    Spacer(Modifier.height(6.dp))
                    Text(tr("Follows the colours of the cover that’s playing.", "Çalan şarkının kapak renklerini izler."), style = AppTheme.type.footnote, color = c.secondaryLabel)
                }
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
                tr("A notification when artists you follow put out something new. They also show on the New tab.", "Takip ettiğiniz sanatçılar yeni bir şey çıkardığında bildirim gelir. Yeni sekmesinde de görünür."),
                alerts, connection.settings::setReleaseAlerts,
            )
        }

        SettingsGroup(tr("LANGUAGE", "DİL")) {
            val appLanguage by connection.settings.appLanguage.collectAsStateWithLifecycle()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("App Language", "Uygulama Dili"), style = AppTheme.type.body, color = c.label)
                Text(
                    tr("The language of the app, and of YouTube Music’s recommendations and charts.",
                        "Uygulamanın ve YouTube Music önerilerinin, listelerinin dili."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(10.dp))
                val options = remember { connection.settings.languageOptions() }
                com.enes.liquidtube.ui.components.FilterChips(
                    options = options,
                    selected = options.firstOrNull { it.code == appLanguage } ?: options.first(),
                    label = { opt -> if (opt.code.isEmpty()) tr("Phone Language", "Telefon Dili") else opt.nativeName },
                    onSelect = { opt -> connection.settings.setAppLanguage(opt.code) },
                    edge = 0.dp,
                )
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
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    tr("You’re on LiquidTube ", "LiquidTube ") +
                        com.enes.liquidtube.data.AppUpdater.currentVersionName(ctx) +
                        tr("", " sürümündesiniz"),
                    style = AppTheme.type.body, color = c.label,
                )
                Text(
                    available?.let { tr("Version ${it.versionName} is available.", "${it.versionName} sürümü hazır.") }
                        ?: tr("Updates install straight from GitHub, no store needed.", "Güncellemeler mağaza olmadan doğrudan GitHub’dan yüklenir."),
                    style = AppTheme.type.footnote,
                    color = if (available != null) c.accent else c.secondaryLabel,
                )
                Spacer(Modifier.height(12.dp))
                WideButton(
                    if (available != null) tr("Install Update", "Güncellemeyi Yükle")
                    else if (checking) tr("Checking…", "Kontrol ediliyor…")
                    else tr("Check for Updates", "Güncellemeleri Denetle"),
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
            }
            HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = c.separator)
            val autoUpdateScope = connection.settings
            SwitchRow(
                tr("Check Automatically", "Otomatik Denetle"),
                tr("Look for a new version in the background and notify you quietly.", "Arka planda yeni sürüm arar ve sessizce bildirir."),
                autoUpdate, autoUpdateScope::setAutoUpdateCheck,
            )
        }

        SettingsGroup(tr("HELP", "YARDIM")) {
            val ctx = LocalContext.current
            val helpScope = androidx.compose.runtime.rememberCoroutineScope()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    tr("Something not working? Send a report with your app version, phone model and recent log. It opens as a GitHub issue you can read and edit before sending. No account details are included.",
                        "Bir şey çalışmıyor mu? Uygulama sürümü, telefon modeli ve son kayıtlarla bir rapor gönderin. Göndermeden önce okuyup düzenleyebileceğiniz bir GitHub sayfası olarak açılır. Hesap bilgileri eklenmez."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(12.dp))
                WideButton(tr("Report a Problem", "Sorun Bildir")) {
                    helpScope.launch { com.enes.liquidtube.data.ProblemReport.send(ctx, null) }
                }
                val problem = androidx.compose.runtime.remember { com.enes.liquidtube.data.ProblemReport.lastProblem(ctx) }
                var showProblem by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                Spacer(Modifier.height(10.dp))
                WideButton(if (showProblem) tr("Hide Last Crash", "Son Çökmeyi Gizle") else tr("View Last Crash", "Son Çökmeyi Göster")) {
                    showProblem = !showProblem
                }
                if (showProblem) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        problem ?: tr("No crashes recorded.", "Kayıtlı çökme yok."),
                        style = AppTheme.type.caption2, color = c.secondaryLabel,
                    )
                    if (problem != null) {
                        Spacer(Modifier.height(10.dp))
                        WideButton(tr("Copy", "Kopyala")) {
                            ctx.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("LiquidTube crash", problem))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(140.dp))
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
    val autoTarget by com.enes.liquidtube.data.AutoBackup.target.collectAsStateWithLifecycle()
    val chooser = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) scope.launch {
            connection.library.saveStats()
            com.enes.liquidtube.data.AutoBackup.setTarget(context, uri)
                .onSuccess {
                    val t = com.enes.liquidtube.data.AutoBackup.target.value
                    if (t != null && com.enes.liquidtube.data.AutoBackup.isLocal(t)) {
                        toast(tr("That’s on this phone, not online. Tap Change… and pick Drive from the ☰ menu.", "Bu dosya çevrimiçi değil, telefonda. Değiştir…'e dokunup ☰ menüsünden Drive'ı seçin."))
                    } else toast(tr("Backing up to ${t?.where ?: "the cloud"} every day", "Her gün ${t?.where ?: "buluta"} yedekleniyor"))
                }
                .onFailure { toast(tr("Couldn’t write to that file", "Bu dosyaya yazılamadı")) }
        }
    }
    SettingsScaffold(tr("Backup", "Yedekleme"), onBack) {
        SettingsGroup(tr("BACKUP", "YEDEKLEME")) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Online Backup", "Çevrimiçi Yedekleme"), style = AppTheme.type.body, color = c.label)
                val t = autoTarget
                Text(
                    if (t == null) tr("Keep a backup in Google Drive, updated every day. On the next screen, tap ☰ (top left), choose Drive, pick a folder and tap Save.", "Google Drive'da her gün güncellenen bir yedek tutun. Sonraki ekranda ☰'ye (sol üst) dokunun, Drive'ı ve bir klasör seçip Kaydet'e dokunun.")
                    else buildString {
                        appendLine("${t.where.ifBlank { tr("Saved", "Kaydedildi") }} · ${t.name}")
                        append(
                            when {
                                t.lastFailed -> tr("The last backup didn’t go through. It’ll try again.", "Son yedekleme başarısız oldu. Tekrar denenecek.")
                                t.lastAt > 0 -> tr("Last backed up ", "Son yedekleme: ") + android.text.format.DateUtils.getRelativeTimeSpanString(t.lastAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)
                                else -> tr("Not backed up yet", "Henüz yedeklenmedi")
                            }
                        )
                    },
                    style = AppTheme.type.footnote, color = if (t?.lastFailed == true) c.accent else c.secondaryLabel,
                )
                if (t != null && com.enes.liquidtube.data.AutoBackup.isLocal(t)) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("This file is only on this phone, so it isn’t online. Tap Change… and choose Drive from the ☰ menu.", "Bu dosya yalnızca bu telefonda, çevrimiçi değil. Değiştir…'e dokunup ☰ menüsünden Drive'ı seçin."),
                        style = AppTheme.type.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        color = c.accent,
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (t == null) {
                    WideButton(tr("Set Up Online Backup", "Çevrimiçi Yedeklemeyi Kur")) { chooser.launch("LiquidTube Backup.json") }
                } else {
                    WideButton(tr("Back Up Now", "Şimdi Yedekle")) {
                        connection.library.saveStats()
                        scope.launch {
                            com.enes.liquidtube.data.AutoBackup.runNow(context)
                                .onSuccess { toast(tr("Backed up to ${t.where.ifBlank { "your backup file" }}", "${t.where.ifBlank { "Yedek dosyanıza" }} yedeklendi")) }
                                .onFailure { toast(tr("Couldn’t back up. Check that the file still exists.", "Yedeklenemedi. Dosyanın hâlâ var olduğunu kontrol edin.")) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { WideButton(tr("Change…", "Değiştir…"), destructive = true) { chooser.launch("LiquidTube Backup.json") } }
                        Box(Modifier.weight(1f)) { WideButton(tr("Turn Off", "Kapat"), destructive = true) { com.enes.liquidtube.data.AutoBackup.clear(context) } }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = c.separator)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(tr("Backup File", "Yedek Dosyası"), style = AppTheme.type.body, color = c.label)
                Text(
                    tr("Save a one-off copy anywhere (Drive, Files, email it to yourself), or restore from one. Includes favorites, play counts, Replay stats, Recently Played and settings.", "Tek seferlik bir kopyayı herhangi bir yere kaydedin (Drive, Dosyalar, kendinize e-posta) veya ondan geri yükleyin. Favoriler, çalma sayıları, Replay istatistikleri, Son Çalınanlar ve ayarlar dahildir."),
                    style = AppTheme.type.footnote, color = c.secondaryLabel,
                )
                Spacer(Modifier.height(12.dp))
                WideButton(tr("Upload a Copy to Google Drive", "Google Drive'a Kopya Yükle"), destructive = true) {
                    connection.library.saveStats()
                    scope.launch {
                        com.enes.liquidtube.data.AutoBackup.sendToDrive(context)
                            .onFailure { toast(tr("Couldn’t prepare the backup", "Yedek hazırlanamadı")) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                WideButton(tr("Save a Copy…", "Kopya Kaydet…"), destructive = true) {
                    connection.library.saveStats()
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                    exporter.launch("LiquidTube Backup $day.json")
                }
                Spacer(Modifier.height(10.dp))
                WideButton(tr("Restore from Backup…", "Yedekten Geri Yükle…"), destructive = true) {
                    importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }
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
                    WideButton(tr("Sign in with Google", "Google ile Giriş Yap"), onClick = onSignIn)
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
                        if (sourceName != null) tr("$sourceName playlist detected", "$sourceName listesi algılandı")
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
                            if (total > 0) tr("Matching songs… $done of $total", "Şarkılar eşleştiriliyor… $total içinden $done")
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
                        tr("Added ${result.matched} of ${result.total} songs to “${result.name}”.",
                            "“${result.name}” listesine ${result.total} şarkıdan ${result.matched} tanesi eklendi."),
                        style = AppTheme.type.body, color = c.label,
                    )
                    if (result.missed.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            tr("Couldn’t find ${result.missed.size}:", "${result.missed.size} tanesi bulunamadı:"),
                            style = AppTheme.type.footnote.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                            color = c.secondaryLabel,
                        )
                        result.missed.take(12).forEach {
                            Text("• $it", style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                        }
                        if (result.missed.size > 12) {
                            Text(tr("…and ${result.missed.size - 12} more", "…ve ${result.missed.size - 12} tane daha"), style = AppTheme.type.footnote, color = c.secondaryLabel)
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
private fun SettingsScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackRow(tr("Settings", "Ayarlar"), onBack)
        LargeTitle(title, withStatusBar = false)
        Spacer(Modifier.height(10.dp))
        content()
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
    HorizontalDivider(Modifier.padding(start = 60.dp), thickness = 0.5.dp, color = AppTheme.colors.separator)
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
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(22.dp))
    }
}

/** A labelled rounded group wrapping a block of settings controls. */
@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    val c = AppTheme.colors
    Spacer(Modifier.height(22.dp))
    Text(
        title,
        style = AppTheme.type.footnote,
        color = c.secondaryLabel,
        modifier = Modifier.padding(horizontal = Gutter + 16.dp, vertical = 6.dp),
    )
    Column(
        Modifier
            .padding(horizontal = Gutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.elevated),
    ) { content() }
}

/** A title/subtitle on the left and a green toggle on the right — the common settings line. */
@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = c.label)
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchGreen)
    }
}

@Composable
private fun WideButton(label: String, destructive: Boolean = false, onClick: () -> Unit) {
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
        Text(label, style = AppTheme.type.headline, color = if (destructive) c.accent else Color.White)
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
