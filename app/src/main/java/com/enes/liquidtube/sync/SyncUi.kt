package com.enes.liquidtube.sync

import com.enes.liquidtube.data.runSuspendCatching
import androidx.compose.foundation.layout.widthIn
import com.enes.liquidtube.ui.theme.upperInApp
import androidx.compose.material.icons.rounded.Celebration
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.enes.liquidtube.data.AutoBackup
import com.enes.liquidtube.data.Backup
import com.enes.liquidtube.ui.components.bounceClick
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.tr
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.put

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncEntryPoint {
    fun serverSync(): ServerSync
}

@Composable
internal fun rememberServerSync(): ServerSync {
    val context = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(context, SyncEntryPoint::class.java).serverSync() }
}

// ---------------------------------------------------------------- building blocks (as in LiquidSurf)

@Composable
internal fun GroupLabel(text: String) {
    Text(
        text.upperInApp(), style = AppTheme.type.caption.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
        color = AppTheme.colors.secondaryLabel, modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 22.dp, bottom = 7.dp),
    )
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppTheme.colors.elevated)) { content() }
}

@Composable
internal fun RowDivider() = HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = AppTheme.colors.separator.copy(alpha = 0.5f))

@Composable
internal fun ActionRow(label: String, icon: ImageVector?, destructive: Boolean = false, enabled: Boolean = true, chip: Color? = null, onClick: () -> Unit) {
    val c = AppTheme.colors
    val tint = if (destructive) Color(0xFFFF453A) else if (enabled) c.label else c.tertiaryLabel
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = if (chip != null) 11.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chip != null && icon != null) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(chip), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        Text(label, style = AppTheme.type.callout, color = tint, modifier = Modifier.weight(1f))
        if (chip == null && icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun AccentButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp))
            .background(AppTheme.colors.accent.copy(alpha = if (enabled) 1f else 0.5f)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = AppTheme.type.headline, color = Color.White) }
}

/** Who is signed in, centred at the top of an account page. Not a button, so no arrow. */
@Composable
fun AccountHeader(name: String, subtitle: String, monogram: String, photoUrl: String?, tint: Color) {
    val c = AppTheme.colors
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(92.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(tint.copy(alpha = 0.95f), tint.copy(alpha = 0.55f)))),
            contentAlignment = Alignment.Center,
        ) {
            Text(monogram, style = AppTheme.type.largeTitle, color = Color.White)
            photoUrl?.let { coil3.compose.AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.height(12.dp))
        Text(name, style = AppTheme.type.title2, color = c.label, maxLines = 1)
        Text(subtitle, style = AppTheme.type.subhead, color = c.secondaryLabel, maxLines = 1)
    }
}

private const val ACCOUNTS = "https://yilansoft.com/accounts"

private fun openPage(context: android.content.Context, url: String) {
    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
}

@Composable
private fun Pill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val accent = AppTheme.colors.accent
    Text(
        label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = accent,
        modifier = modifier.bounceClick(onClick = onClick).clip(CircleShape).background(accent.copy(alpha = 0.16f)).padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

@Composable
internal fun Note(text: String) = Text(
    text, style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
)

@Composable
private fun Problem(text: String) = Text(
    text, style = AppTheme.type.footnote, color = AppTheme.colors.accent,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp),
)

@Composable
private fun MainButton(label: String, busy: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(50.dp).bounceClick { if (!busy) onClick() }
            .clip(RoundedCornerShape(14.dp)).background(c.accent),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Text(label, style = AppTheme.type.headline, color = Color.White)
    }
}

@Composable
private fun Segments(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = AppTheme.colors
    Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.fill).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            val shade by androidx.compose.animation.animateColorAsState(if (i == selected) c.accent else Color.Transparent, label = "segment")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(shade).clickable { onSelect(i) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = AppTheme.type.subhead.copy(fontWeight = FontWeight.SemiBold), color = if (i == selected) Color.White else c.secondaryLabel) }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, type: KeyboardType = KeyboardType.Ascii) {
    val c = AppTheme.colors
    val secret = type == KeyboardType.Password
    var visible by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true,
            textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
            visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.weight(1f).padding(start = 16.dp, end = if (secret) 4.dp else 16.dp, top = 15.dp, bottom = 15.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(hint, style = AppTheme.type.body, color = c.secondaryLabel)
                inner()
            },
        )
        if (secret) {
            Box(Modifier.padding(end = 6.dp).size(42.dp).clip(CircleShape).clickable { visible = !visible }, contentAlignment = Alignment.Center) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    if (visible) tr("Hide password", "Şifreyi gizle") else tr("Show password", "Şifreyi göster"),
                    tint = if (visible) c.accent else c.secondaryLabel, modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

/**
 * Everything that can be carried on, newest first: this phone's place in the kind you aren't
 * playing (music or podcasts), and each other device's place in both.
 */
/**
 * The Continue Listening offers: this phone's places and other devices', newest first, without what is playing now.
 * The same song from two places is one offer, the newer. At most eight.
 */
internal fun continueOffers(here: List<ContinueFrom>, others: List<ContinueFrom>, currentId: String?): List<ContinueFrom> =
    (here + others)
        .filter { it.index in it.songs.indices }
        .sortedByDescending { it.at }
        .filter { it.songs[it.index].id != currentId }
        .distinctBy { it.songs[it.index].id }
        .take(8)

@Composable
fun ContinueCard() {
    val connection = com.enes.liquidtube.playback.LocalPlayerConnection.current ?: return
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val current by connection.current.collectAsStateWithLifecycle()
    val slots by connection.slots.collectAsStateWithLifecycle()
    val offers = remember(status.lastSync, status.signedIn, current?.id, slots) {
        val here = listOf(false, true).filter { current?.episode != it }.mapNotNull { podcast ->
            connection.slot(podcast)?.let { ContinueFrom("", it.songs, it.index, it.positionMs, it.at, podcast, "here") }
        }
        continueOffers(here, if (status.signedIn) sync.others() else emptyList(), current?.id)
    }
    if (offers.isEmpty()) return
    val c = AppTheme.colors
    Column {
        com.enes.liquidtube.ui.components.SectionHeader(tr("Continue Listening", "Dinlemeye Devam Et"))
        // One bar fills the width; several slide sideways, the next one peeking in.
        val state = androidx.compose.foundation.lazy.rememberLazyListState()
        // Something newer arrived: show it, rather than staying where the row was.
        val newest = offers.first().run { "$podcast:$device:$at" }
        androidx.compose.runtime.LaunchedEffect(newest) { state.scrollToItem(0) }
        androidx.compose.foundation.lazy.LazyRow(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state, androidx.compose.foundation.gestures.snapping.SnapPosition.Start),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            items(offers.size, key = { offers[it].run { "$podcast:$device" } }) { i ->
            val from = offers[i]
            val song = from.songs[from.index]
            Row(
                (if (offers.size == 1) Modifier.fillParentMaxWidth() else Modifier.fillParentMaxWidth(0.88f).widthIn(max = 380.dp))
                    .bounceClick { sync.resume(from) }
                    .clip(RoundedCornerShape(16.dp)).background(c.elevated).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.enes.liquidtube.ui.components.Artwork(com.enes.liquidtube.playback.knownCover(song), Modifier.size(60.dp), corner = 10.dp, small = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (from.podcast) tr("PODCAST", "PODCAST") else tr("MUSIC", "MÜZİK"),
                        style = AppTheme.type.caption2.copy(fontWeight = FontWeight.Bold), color = c.accent,
                    )
                    Text(song.title, style = AppTheme.type.headline, color = c.label, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(
                        listOf(song.artists, from.name).filter { it.isNotBlank() }.joinToString(" · "),
                        style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Rounded.PlayArrow, null, tint = c.accent, modifier = Modifier.padding(end = 6.dp).size(28.dp))
            }
            }
        }
    }
}

/** A row on the Settings home that leads to an account's own page. */
@Composable
fun AccountCard(title: String, subtitle: String, monogram: String, photoUrl: String?, tint: Color, avatarName: String? = null, onClick: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // An account's own avatar (its colour from the name, as in LiquidSurf and on the web), else a monogram.
        if (avatarName != null) com.enes.liquidtube.ui.components.Avatar(avatarName, 44.dp)
        else Box(Modifier.size(44.dp).clip(CircleShape).background(c.fill), contentAlignment = Alignment.Center) {
            Text(monogram, style = AppTheme.type.title3.copy(fontWeight = FontWeight.Bold), color = tint)
            photoUrl?.let { coil3.compose.AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.headline, color = c.label, maxLines = 1)
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun LiquidAccountCard(onClick: () -> Unit) {
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    // Signed in: "YılanSoft Account" with your avatar and name; signed out: the way in. The same entry as LiquidSurf's.
    AccountCard(
        title = if (status.signedIn) tr("YılanSoft Account", "YılanSoft Hesabı") else tr("Sign in to YılanSoft", "YılanSoft hesabına giriş yap"),
        subtitle = if (status.signedIn) listOfNotNull(status.account, status.email).joinToString(" · ")
        else tr("Sync with the web player and back up", "Web oynatıcıyla eşitle ve yedekle"),
        monogram = "Y",
        photoUrl = null, tint = AppTheme.colors.accent,
        avatarName = status.account.takeIf { status.signedIn && it.isNotBlank() },
        onClick = onClick,
    )
}

// ---------------------------------------------------------------- the account page

private data class Question(val title: String, val text: String, val yes: String, val onYes: () -> Unit, val onNo: () -> Unit = {})

private fun problem(e: Throwable): String = when ((e as? ServerApi.HttpError)?.code) {
    401 -> tr("Wrong username or password", "Kullanıcı adı veya şifre yanlış")
    409 -> tr("That username is taken", "Bu kullanıcı adı alınmış")
    400 -> tr("The server didn't accept that. Check what you typed.", "Sunucu bunu kabul etmedi. Yazdıklarınızı kontrol edin.")
    429 -> tr("Too many tries. Wait a few minutes.", "Çok fazla deneme. Birkaç dakika bekleyin.")
    404 -> tr("The code expired", "Kodun süresi doldu")
    else -> tr("Couldn't reach the server", "Sunucuya ulaşılamadı")
}

/** Settings → YılanSoft Account. */
@Composable
fun ColumnScope.LiquidAccountPage() {
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var devices by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf<Question?>(null) }

    LifecycleResumeEffect(Unit) {
        scope.launch { sync.refreshAccount() }
        onPauseOrDispose {}
    }

    fun run(block: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            runSuspendCatching { block() }.onFailure { message = problem(it) }
            busy = false
        }
    }

    fun submit() {
        val name = username.trim()
        // Say what is missing instead of greying the button out.
        message = when {
            name.isEmpty() || password.isEmpty() -> tr("Enter a username and a password", "Kullanıcı adı ve şifre girin")
            tab == 1 && !name.matches(Regex("[A-Za-z0-9_.-]{3,32}")) -> tr("Username: 3–32 letters, numbers, . _ - (no spaces or Turkish letters)", "Kullanıcı adı: 3–32 harf, rakam, . _ - (boşluk ve Türkçe harf olmadan)")
            tab == 1 && password.length < 8 -> tr("The password needs at least 8 characters", "Şifre en az 8 karakter olmalı")
            tab == 1 && password != repeat -> tr("The passwords don't match", "Şifreler eşleşmiyor")
            else -> null
        }
        if (message != null) return
        run {
            if (tab == 1) sync.register(name, password) else sync.signIn(name, password)
            password = ""
            repeat = ""
        }
    }

    // A QR code is only ever acted on after saying yes: someone else's code must not get in by accident.
    fun scanned(text: String) {
        val parsed = sync.parseQr(text)
        when {
            parsed == null -> message = tr("That isn't a LiquidTube code", "Bu bir LiquidTube kodu değil")
            parsed.first && !status.signedIn -> message = tr("Sign in here first, then scan.", "Önce burada giriş yapın, sonra tarayın.")
            !parsed.first && status.signedIn -> message = tr("This phone is already signed in.", "Bu telefonda zaten giriş yapılmış.")
            parsed.first -> run {
                val name = sync.browserName(parsed.second)
                question = Question(
                    tr("Sign in this browser?", "Bu tarayıcıda giriş yapılsın mı?"),
                    name + "\n\n" + tr("Only say yes if this code is on a screen in front of you. It gets full access to your account.", "Yalnızca bu kod önünüzdeki ekrandaysa evet deyin. Hesabınıza tam erişim alır."),
                    tr("Sign in", "Giriş yap"),
                    { run { sync.approveBrowser(parsed.second) } },
                )
            }
            else -> run {
                val claimed = sync.claim(parsed.second)
                question = Question(
                    tr("Sign this phone in?", "Bu telefonda giriş yapılsın mı?"),
                    sync.accountName(claimed) + "\n\n" + tr("Your library will sync to this account. Only continue if it is yours.", "Kitaplığınız bu hesapla eşitlenecek. Yalnızca sizinse devam edin."),
                    tr("Sign in", "Giriş yap"),
                    { sync.accept(claimed) },
                    { sync.discard(claimed) },
                )
            }
        }
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { code -> code.rawValue?.let(::scanned) }
            .addOnFailureListener {
                android.util.Log.w("LiquidTube", "QR scanner", it)
                message = tr("The scanner isn't ready yet. Try again in a moment.", "Tarayıcı henüz hazır değil. Birazdan tekrar deneyin.")
            }
    }

    Column(Modifier.fillMaxWidth().imePadding()) {
        Spacer(Modifier.height(8.dp))
        if (!status.signedIn) {
            Segments(listOf(tr("Sign In", "Giriş Yap"), tr("Create Account", "Hesap Oluştur")), tab) { tab = it; message = null }
            Spacer(Modifier.height(14.dp))
            Group {
                Field(username, { username = it }, tr("Username", "Kullanıcı adı"))
                RowDivider()
                Field(password, { password = it }, tr("Password", "Şifre"), KeyboardType.Password)
                if (tab == 1) {
                    RowDivider()
                    Field(repeat, { repeat = it }, tr("Repeat password", "Şifre (tekrar)"), KeyboardType.Password)
                }
            }
            if (tab == 1) Note(tr("3–32 letters or numbers for the name, at least 8 characters for the password.", "Ad için 3–32 harf veya rakam, şifre için en az 8 karakter."))
            message?.let { Problem(it) }
            Spacer(Modifier.height(14.dp))
            MainButton(if (tab == 1) tr("Create Account", "Hesap Oluştur") else tr("Sign In", "Giriş Yap"), busy) { submit() }
            Spacer(Modifier.height(12.dp))
            Pill(tr("Manage Account", "Hesabı Yönet"), Modifier.align(Alignment.CenterHorizontally)) { openPage(context, ACCOUNTS) }
            Note(tr("Forgotten passwords are reset on yilansoft.com/accounts. The email can land in your spam folder.", "Unutulan şifre yilansoft.com/accounts adresinden sıfırlanır. E-posta spam klasörüne düşebilir."))
            Spacer(Modifier.height(22.dp))
            Group { ActionRow(tr("Scan a QR Code Instead", "Bunun Yerine Karekod Tara"), Icons.Rounded.QrCodeScanner, enabled = !busy) { scan() } }
            Note(tr("One account for all YılanSoft apps. It is separate from your YouTube Music sign-in.", "Tüm YılanSoft uygulamaları için tek hesap. YouTube Music girişinizden ayrıdır."))
        } else {
            AccountHeader(
                status.account,
                if (status.failed) tr("Couldn't reach the server", "Sunucuya ulaşılamadı") else status.email ?: tr("YılanSoft account", "YılanSoft hesabı"),
                status.account.take(1).upperInApp(), null, AppTheme.colors.accent,
            )
            message?.let { Problem(it) }

            Spacer(Modifier.height(10.dp))
            Pill(tr("Manage Account", "Hesabı Yönet"), Modifier.align(Alignment.CenterHorizontally)) { openPage(context, ACCOUNTS) }
            Note(
                when {
                    status.email == null -> tr("Add an email on yilansoft.com/accounts, so you can reset a forgotten password.", "Şifrenizi unutursanız sıfırlayabilmek için yilansoft.com/accounts adresinden e-posta ekleyin.")
                    !status.emailVerified -> tr("Your email isn't confirmed yet. Open the link we sent you, and check your spam folder. Manage Account can send it again.", "E-postanız henüz doğrulanmadı. Gönderdiğimiz bağlantıyı açın; spam klasörüne de bakın. Hesabı Yönet'ten yeniden gönderebilirsiniz.")
                    else -> tr("Email, password, devices and your data are on yilansoft.com/accounts.", "E-posta, şifre, cihazlar ve verileriniz yilansoft.com/accounts adresinde.")
                },
            )

            GroupLabel(tr("Live Control", "Canlı Kontrol"))
            val online by sync.devices.collectAsStateWithLifecycle()
            Group {
                androidx.compose.foundation.layout.Box {
                    ActionRow(
                        if (online.isEmpty()) tr("No other devices online", "Çevrimiçi başka cihaz yok") else tr("Control Your Devices", "Cihazlarınızı Yönetin") + " (" + online.size + ")",
                        Icons.Rounded.Devices, chip = Color(0xFF30D158),
                    ) { devices = true }
                    if (devices) {
                        val playing = com.enes.liquidtube.playback.LocalPlayerConnection.current?.current?.collectAsStateWithLifecycle()?.value?.id
                        com.enes.liquidtube.ui.player.PlayOnSheet(playing, onDismiss = { devices = false })
                    }
                }
            }
            if (online.isEmpty()) Note(tr("Open the web player, signed in to this account, and it appears here.", "Bu hesapla web oynatıcıyı açın, burada görünsün."))

            GroupLabel(tr("Sync", "Eşitleme"))
            Group {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Show My YouTube Music on the Web", "YouTube Music'imi Web'de Göster"), style = AppTheme.type.callout, color = AppTheme.colors.label, modifier = Modifier.weight(1f))
                    Switch(checked = status.shareYouTube, onCheckedChange = sync::setShareYouTube, colors = com.enes.liquidtube.ui.components.accentSwitchColors())
                }
                RowDivider()
                ActionRow(tr("Sign In a Browser with QR", "Karekodla Tarayıcıda Giriş"), Icons.Rounded.QrCodeScanner, enabled = !busy, chip = Color(0xFFBF5AF2)) { scan() }
            }
            Note(tr("Home, playlists and likes. Your YouTube sign-in never leaves this phone.", "Ana sayfa, listeler ve beğeniler. YouTube girişiniz bu telefondan çıkmaz."))

            PartyAndDevices(sync)

            Spacer(Modifier.height(22.dp))
            Group { ActionRow(tr("Sign Out", "Çıkış Yap"), Icons.AutoMirrored.Rounded.Logout, destructive = true) {
                com.enes.liquidtube.ui.components.Confirm.signOut("YılanSoft", tr("This phone stops syncing with your account and the web player. Your library stays on the phone.", "Bu telefon hesabınızla ve web oynatıcıyla eşitlemeyi bırakır. Kitaplığınız telefonda kalır.")) { sync.signOut() }
            } }
        }
    }

    question?.let { q ->
        AlertDialog(
            onDismissRequest = { q.onNo(); question = null },
            title = { Text(q.title) },
            text = { Text(q.text) },
            confirmButton = { TextButton({ question = null; q.onYes() }) { Text(q.yes) } },
            dismissButton = { TextButton({ question = null; q.onNo() }) { Text(tr("Cancel", "Vazgeç")) } },
        )
    }
    if (status.signedIn && status.askShare) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Show your YouTube Music on the web?", "YouTube Music'iniz web'de gösterilsin mi?")) },
            text = { Text(tr("Your Home, playlists, likes, albums and history are copied to your account so the web player can show them. Your YouTube sign-in stays on this phone.", "Ana sayfa, listeler, beğeniler, albümler ve geçmiş, web oynatıcı gösterebilsin diye hesabınıza kopyalanır. YouTube girişiniz bu telefonda kalır.")) },
            confirmButton = { TextButton({ sync.setShareYouTube(true) }) { Text(tr("Show it", "Göster")) } },
            dismissButton = { TextButton({ sync.setShareYouTube(false) }) { Text(tr("Not now", "Şimdi değil")) } },
        )
    }
}

@Composable
private fun BackupNote(text: String) = Text(text, style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel)

@Composable
private fun BackupAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = AppTheme.colors
    Text(
        text, style = AppTheme.type.body, fontWeight = FontWeight.SemiBold, color = if (enabled) c.accent else c.tertiaryLabel,
        modifier = Modifier.bounceClick { if (enabled) onClick() }.padding(vertical = 5.dp),
    )
}

/** Settings → Backup: the backup file kept on your server. */
@Composable
fun ServerBackupCard(backup: AutoBackup.Status, modifier: Modifier = Modifier) {
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val saved = tr("Backed up", "Yedeklendi")
    val failed = tr("Couldn't back up", "Yedeklenemedi")
    val noRestore = tr("Couldn't restore. Is there a backup on the server?", "Geri yüklenemedi. Sunucuda yedek var mı?")

    fun backUp(block: suspend () -> Result<Unit>) {
        busy = true
        scope.launch {
            toast(if (block().isSuccess) saved else failed)
            busy = false
        }
    }

    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.elevated).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr("Online Backup", "Çevrimiçi Yedekleme"), style = AppTheme.type.headline, color = c.label)
        if (!status.signedIn) {
            BackupNote(tr("Sign in under Settings → YılanSoft Account to keep a daily backup on your server.", "Sunucunuzda günlük yedek için Ayarlar → YılanSoft Hesabı altından giriş yapın."))
            return@Column
        }
        BackupNote(
            when {
                !backup.on -> tr("Keep a backup on your server, updated every day.", "Sunucunuzda her gün güncellenen bir yedek tutun.")
                backup.lastFailed -> tr("The last backup didn't work. It will be tried again.", "Son yedekleme başarısız. Tekrar denenecek.")
                backup.lastAt > 0 -> tr("Last backup: ", "Son yedek: ") + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(backup.lastAt))
                else -> tr("On", "Açık")
            },
        )
        if (backup.on) {
            BackupAction(tr("Back Up Now", "Şimdi Yedekle"), !busy) { backUp { AutoBackup.runNow(context) } }
            BackupAction(tr("Turn Off", "Kapat")) { AutoBackup.clear(context) }
        } else {
            BackupAction(tr("Turn On", "Aç"), !busy) { backUp { AutoBackup.enable(context) } }
        }
        BackupAction(tr("Restore from Server…", "Sunucudan Geri Yükle…"), !busy) { confirm = true }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("Restore Backup?", "Yedek Geri Yüklensin mi?")) },
            text = { Text(tr("This replaces your favorites, stats, history and settings with the backup's. LiquidTube restarts afterwards.", "Favoriler, istatistikler, geçmiş ve ayarlar yedektekilerle değiştirilir. Ardından LiquidTube yeniden başlar.")) },
            confirmButton = {
                TextButton({
                    confirm = false
                    scope.launch { AutoBackup.restore(context).onSuccess { Backup.restart(context) }.onFailure { toast(noRestore) } }
                }) { Text(tr("Restore", "Geri Yükle")) }
            },
            dismissButton = { TextButton({ confirm = false }) { Text(tr("Cancel", "Vazgeç")) } },
        )
    }
}

/** The other device's position, moving while it plays; drag to seek there. */
@Composable
internal fun RemoteSeek(state: RemoteState, start: Long, onSeek: (Long) -> Unit) {
    val c = AppTheme.colors
    var position by remember(state) { mutableLongStateOf(start) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(state) {
        while (state.playing) {
            delay(500)
            position = (position + 500).coerceAtMost(state.durationMs.coerceAtLeast(1))
        }
    }
    fun clock(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)
    Slider(
        value = dragging ?: position.toFloat(),
        onValueChange = { dragging = it },
        onValueChangeFinished = { dragging?.let { position = it.toLong(); onSeek(it.toLong()) }; dragging = null },
        valueRange = 0f..state.durationMs.coerceAtLeast(1).toFloat(),
        colors = SliderDefaults.colors(thumbColor = c.label, activeTrackColor = c.label, inactiveTrackColor = c.separator),
        modifier = Modifier.height(28.dp),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(clock(dragging?.toLong() ?: position), style = AppTheme.type.caption, color = c.secondaryLabel)
        Text(clock(state.durationMs), style = AppTheme.type.caption, color = c.secondaryLabel)
    }
}


internal fun shareText(context: android.content.Context, text: String) {
    com.enes.liquidtube.data.Usage.feature("share")
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
    context.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun PartyAndDevices(sync: ServerSync) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val c = AppTheme.colors
    var sessions by remember { mutableStateOf(emptyList<AccountSession>()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { sessions = sync.sessions() }

    GroupLabel(tr("Party Mode", "Parti Modu"))
    Group {
        ActionRow(tr("Invite Friends to Add Songs", "Arkadaşları Şarkı Eklemeye Çağır"), Icons.Rounded.Celebration, chip = c.accent) {
            com.enes.liquidtube.ui.navigation.PendingNav.partySong.value = null
            com.enes.liquidtube.ui.navigation.PendingNav.link.value = "partyhost" to ""
        }
    }
    Note(tr("Sends a link. Songs your friends pick join the queue on this phone while LiquidTube is open or playing.",
        "Bir bağlantı gönderir. Arkadaşlarınızın seçtiği şarkılar, LiquidTube açık veya çalarken bu telefonun sırasına eklenir."))

    GroupLabel(tr("Signed-in Devices", "Oturum Açık Cihazlar"))
    Group {
        sessions.forEachIndexed { i, s ->
            if (i > 0) RowDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name.ifBlank { if (s.kind == "phone") tr("Phone app", "Telefon uygulaması") else tr("Browser", "Tarayıcı") }, style = AppTheme.type.callout, color = c.label)
                    Text(
                        if (s.current) tr("This phone", "Bu telefon") else android.text.format.DateUtils.getRelativeTimeSpanString(s.seen).toString(),
                        style = AppTheme.type.footnote, color = if (s.current) c.accent else c.secondaryLabel,
                    )
                }
                if (!s.current) {
                    Text(tr("Sign Out", "Çıkış Yap"), style = AppTheme.type.subhead, color = Color(0xFFFF453A),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                            com.enes.liquidtube.ui.components.Confirm.signOut(s.name.ifBlank { tr("that device", "o cihaz") }, tr("That device is signed out of your YılanSoft account and stops syncing.", "O cihazın YılanSoft hesabınızdan çıkışı yapılır ve eşitleme durur.")) { scope.launch { sync.removeSession(s.id); sessions = sync.sessions() } }
                        }.padding(8.dp))
                }
            }
        }
    }
}
