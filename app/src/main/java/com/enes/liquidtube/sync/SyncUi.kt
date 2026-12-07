package com.enes.liquidtube.sync

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncEntryPoint {
    fun serverSync(): ServerSync
}

@Composable
private fun rememberServerSync(): ServerSync {
    val context = LocalContext.current.applicationContext
    return remember { EntryPointAccessors.fromApplication(context, SyncEntryPoint::class.java).serverSync() }
}

@Composable
private fun Card(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppTheme.colors.elevated).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
private fun Note(text: String) = Text(text, style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel)

@Composable
private fun Action(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = AppTheme.colors
    Text(
        text, style = AppTheme.type.body, fontWeight = FontWeight.SemiBold, color = if (enabled) c.accent else c.tertiaryLabel,
        modifier = Modifier.bounceClick { if (enabled) onClick() }.padding(vertical = 4.dp),
    )
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    val c = AppTheme.colors
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = AppTheme.type.body.copy(color = c.label), cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Ascii, autoCorrectEnabled = false),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.fill).padding(horizontal = 12.dp, vertical = 11.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Text(hint, style = AppTheme.type.body, color = c.secondaryLabel)
            inner()
        },
    )
}

private fun problem(e: Throwable): String = when ((e as? ServerApi.HttpError)?.code) {
    401 -> tr("Wrong username or password", "Kullanıcı adı veya şifre yanlış")
    409 -> tr("That username is taken", "Bu kullanıcı adı alınmış")
    400 -> tr("Username: 3–32 letters or numbers. Password: at least 8.", "Kullanıcı adı: 3–32 harf veya rakam. Şifre: en az 8.")
    429 -> tr("Too many tries. Wait a few minutes.", "Çok fazla deneme. Birkaç dakika bekleyin.")
    404 -> tr("The code expired", "Kodun süresi doldu")
    else -> tr("Couldn't reach the server", "Sunucuya ulaşılamadı")
}

private data class Question(val title: String, val text: String, val yes: String, val onYes: () -> Unit, val onNo: () -> Unit = {})

/** Settings: your LiquidTube account, which keeps the app and the web player together. */
@Composable
fun SyncSettingsCard(modifier: Modifier = Modifier) {
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = AppTheme.colors
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var changing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf<Question?>(null) }

    fun run(block: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            runCatching { block() }.onFailure { message = problem(it) }
            busy = false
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
                val name = sync.accountName(claimed)
                question = Question(
                    tr("Sign this phone in?", "Bu telefonda giriş yapılsın mı?"),
                    name + "\n\n" + tr("Your library will sync to this account. Only continue if it is yours.", "Kitaplığınız bu hesapla eşitlenecek. Yalnızca sizinse devam edin."),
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

    Card(modifier) {
        Text(tr("Sync with the Web Player", "Web Oynatıcı ile Eşitle"), style = AppTheme.type.headline, color = c.label)
        if (status.signedIn) {
            Note(status.account + if (status.failed) " · " + tr("Couldn't reach the server", "Sunucuya ulaşılamadı") else "")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Show my YouTube Music on the web", "YouTube Music'imi web'de göster"), style = AppTheme.type.subhead, color = c.label)
                    Note(tr("Home, playlists and likes. Your YouTube sign-in never leaves this phone.", "Ana sayfa, listeler ve beğeniler. YouTube girişiniz bu telefondan çıkmaz."))
                }
                Switch(checked = status.shareYouTube, onCheckedChange = sync::setShareYouTube, colors = SwitchDefaults.colors(checkedTrackColor = c.accent))
            }
        } else {
            Note(tr(
                "One account for the app and yilansoft.com: favorites, history, searches and settings, and control of one device from the other.",
                "Uygulama ve yilansoft.com için tek hesap: favoriler, geçmiş, aramalar, ayarlar ve cihazlar arası kontrol.",
            ))
            Field(username, { username = it.trim() }, tr("Username", "Kullanıcı adı"))
            Field(password, { password = it }, tr("Password", "Şifre"), secret = true)
        }
        message?.let { Text(it, style = AppTheme.type.footnote, color = c.accent) }

        if (status.signedIn) {
            Action(tr("Scan QR code (sign in a browser)", "Karekod tara (tarayıcıda giriş)"), !busy) { scan() }
            if (changing) {
                Field(newPassword, { newPassword = it }, tr("New password (at least 8)", "Yeni şifre (en az 8)"), secret = true)
                Action(tr("Save new password", "Yeni şifreyi kaydet"), !busy && newPassword.length >= 8) {
                    val done = tr("Password changed. Other devices were signed out.", "Şifre değiştirildi. Diğer cihazlardan çıkış yapıldı.")
                    run {
                        sync.setPassword(newPassword)
                        newPassword = ""
                        changing = false
                        message = done
                    }
                }
            } else {
                Action(tr("Set a new password", "Yeni şifre belirle")) { changing = true }
            }
            Action(tr("Sign Out", "Çıkış Yap")) { sync.signOut() }
        } else {
            val ready = !busy && username.length >= 3 && password.length >= 8
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                Action(tr("Sign In", "Giriş Yap"), ready) { run { sync.signIn(username, password); password = "" } }
                Action(tr("Create Account", "Hesap Oluştur"), ready) { run { sync.register(username, password); password = "" } }
            }
            Action(tr("Scan QR code", "Karekod tara"), !busy) { scan() }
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

    Card(modifier) {
        Text(tr("Online Backup", "Çevrimiçi Yedekleme"), style = AppTheme.type.headline, color = c.label)
        if (!status.signedIn) {
            Note(tr("Sign in under Settings → Sync with the Web Player to keep a daily backup on your server.", "Sunucunuzda günlük yedek için Ayarlar → Web Oynatıcı ile Eşitle altından giriş yapın."))
            return@Card
        }
        Note(
            when {
                !backup.on -> tr("Keep a backup on your server, updated every day.", "Sunucunuzda her gün güncellenen bir yedek tutun.")
                backup.lastFailed -> tr("The last backup didn't work. It will be tried again.", "Son yedekleme başarısız. Tekrar denenecek.")
                backup.lastAt > 0 -> tr("Last backup: ", "Son yedek: ") + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(backup.lastAt))
                else -> tr("On", "Açık")
            },
        )
        if (backup.on) {
            Action(tr("Back Up Now", "Şimdi Yedekle"), !busy) { backUp { AutoBackup.runNow(context) } }
            Action(tr("Turn Off", "Kapat")) { AutoBackup.clear(context) }
        } else {
            Action(tr("Turn On", "Aç"), !busy) { backUp { AutoBackup.enable(context) } }
        }
        Action(tr("Restore from Server…", "Sunucudan Geri Yükle…"), !busy) { confirm = true }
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

/** In "Play On": your other devices, with remote control, and carrying on from them. */
@Composable
fun SyncDeviceChoices(currentId: String?, onDismiss: () -> Unit) {
    val sync = rememberServerSync()
    val status by sync.status.collectAsStateWithLifecycle()
    val devices by sync.devices.collectAsStateWithLifecycle()
    if (!status.signedIn) return
    val c = AppTheme.colors
    val from = sync.elsewhere(currentId)

    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("YOUR DEVICES", "CİHAZLARINIZ"), style = AppTheme.type.footnote, color = c.secondaryLabel)
        if (devices.isEmpty()) {
            Text(tr("Open the web player to see it here.", "Burada görmek için web oynatıcıyı açın."), style = AppTheme.type.subhead, color = c.secondaryLabel)
        }
        devices.forEach { device ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Devices, null, tint = c.label, modifier = Modifier.size(18.dp))
                    Text(device.name, style = AppTheme.type.body, color = c.label, maxLines = 1)
                }
                val state = device.state
                if (state != null) {
                    Text(state.song.title + " · " + state.song.artists, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(
                            Triple(Icons.Rounded.SkipPrevious, "previous", tr("Previous", "Önceki")),
                            Triple(
                                if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                if (state.playing) "pause" else "play",
                                if (state.playing) tr("Pause", "Duraklat") else tr("Play", "Çal"),
                            ),
                            Triple(Icons.Rounded.SkipNext, "next", tr("Next", "Sonraki")),
                        ).forEach { (icon, action, label) ->
                            Icon(icon, label, tint = c.label, modifier = Modifier.bounceClick { sync.command(device.id, action) }.padding(6.dp).size(28.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (state != null) {
                        Text(tr("Play here", "Burada çal"), color = c.accent, style = AppTheme.type.subhead,
                            modifier = Modifier.bounceClick { sync.continueFrom(device); onDismiss() })
                    }
                    if (currentId != null) {
                        Text(tr("Play there", "Orada çal"), color = c.accent, style = AppTheme.type.subhead,
                            modifier = Modifier.bounceClick { sync.playOn(device); onDismiss() })
                    }
                }
            }
        }
        if (from != null) {
            Row(
                Modifier.fillMaxWidth().bounceClick { sync.resume(from); onDismiss() }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.History, null, tint = c.accent, modifier = Modifier.size(20.dp))
                Column {
                    Text(tr("Continue Listening", "Dinlemeye Devam Et"), style = AppTheme.type.body, color = c.label)
                    Text(from.songs[from.index].title + " · " + from.name, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1)
                }
            }
        }
    }
}
