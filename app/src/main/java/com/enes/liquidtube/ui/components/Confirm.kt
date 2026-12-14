package com.enes.liquidtube.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.enes.liquidtube.ui.theme.AppTheme
import com.enes.liquidtube.ui.theme.Motion
import com.enes.liquidtube.ui.theme.tr

/** A question before an action that loses data or affects others: what happens, a red button for it, and Cancel. */
data class ConfirmSpec(val title: String, val message: String, val confirm: String, val onConfirm: () -> Unit)

/**
 * Confirmations, asked from anywhere (a menu, a settings row, the Friends dialog). Shown by the [ConfirmHost] that is on
 * top: the app's own, or the one inside the full-screen social dialog while it is open.
 */
object Confirm {
    var spec by mutableStateOf<ConfirmSpec?>(null)
        internal set
    /** True while the social (link) dialog is open: its host shows the question, above the dialog. */
    var inDialog by mutableStateOf(false)

    fun ask(title: String, message: String, confirm: String, onConfirm: () -> Unit) { spec = ConfirmSpec(title, message, confirm, onConfirm) }
    fun cancel() { spec = null }
    fun accept() { val s = spec ?: return; spec = null; s.onConfirm() }

    // The questions used in more than one place, worded once.
    fun removeFromPlaylist(song: String, then: () -> Unit) = ask(
        tr("Remove “%s”?", "“%1\$s” kaldırılsın mı?").format(song),
        tr("It is taken out of this playlist, for everyone who has it.", "Bu listeden, listeye sahip herkes için çıkarılır."),
        tr("Remove", "Kaldır"), then,
    )
    fun leavePlaylist(name: String, then: () -> Unit) = ask(
        tr("Leave “%s”?", "“%1\$s” listesinden ayrılınsın mı?").format(name),
        tr("It leaves your library. The songs you added stay in it for the others.", "Kitaplığınızdan çıkar. Eklediğiniz şarkılar diğerleri için listede kalır."),
        tr("Leave", "Ayrıl"), then,
    )
    fun endSession(group: Boolean, then: () -> Unit) = ask(
        if (group) tr("End the group session?", "Grup oturumu bitirilsin mi?") else tr("End the party?", "Parti bitirilsin mi?"),
        tr("Everyone in it is taken out, and the link and code stop working.", "İçindeki herkes çıkarılır; bağlantı ve kod artık çalışmaz."),
        tr("End", "Bitir"), then,
    )
    fun leaveSession(group: Boolean, then: () -> Unit) = ask(
        if (group) tr("Leave the group session?", "Grup oturumundan ayrılınsın mı?") else tr("Leave the party?", "Partiden ayrılınsın mı?"),
        tr("Your phone goes back to its own music. You can come back with the link or an invitation.", "Telefonunuz kendi müziğine döner. Bağlantıyla veya davetle geri gelebilirsiniz."),
        tr("Leave", "Ayrıl"), then,
    )
    fun signOut(of: String, what: String, then: () -> Unit) = ask(tr("Sign out of %s?", "%1\$s hesabından çıkış yapılsın mı?").format(of), what, tr("Sign Out", "Çıkış Yap"), then)
}

/** The app's alert look (title, explanation, Cancel and a red action), for [Confirm]. [dialog]: the host inside the social dialog. */
@Composable
fun ConfirmHost(dialog: Boolean = false) {
    val spec = Confirm.spec?.takeIf { Confirm.inDialog == dialog }
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = spec != null
    var shown by remember { mutableStateOf<ConfirmSpec?>(null) }
    if (spec != null) shown = spec
    val current = shown ?: return
    if (!visible.currentState && !visible.targetState && visible.isIdle) return
    val c = AppTheme.colors
    BackHandler(enabled = spec != null) { Confirm.cancel() }
    Box(Modifier.fillMaxSize().testTag("confirm"), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visibleState = visible, enter = fadeIn(Motion.quick()), exit = fadeOut(Motion.quick())) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(remember { MutableInteractionSource() }, null) { Confirm.cancel() })
        }
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(Motion.quick()) + scaleIn(Motion.bouncy(), initialScale = 1.15f),
            exit = fadeOut(Motion.quick()) + scaleOut(Motion.quick(), targetScale = 0.95f),
        ) {
            Column(
                Modifier.width(296.dp).clip(RoundedCornerShape(28.dp)).background(c.elevated).clickable(remember { MutableInteractionSource() }, null) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(22.dp))
                Text(current.title, style = AppTheme.type.headline, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 18.dp))
                Text(current.message, style = AppTheme.type.footnote, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ConfirmButton(tr("Cancel", "İptal"), danger = false, Modifier.weight(1f).testTag("confirm-cancel")) { Confirm.cancel() }
                    ConfirmButton(current.confirm, danger = true, Modifier.weight(1f).testTag("confirm-ok")) { Confirm.accept() }
                }
            }
        }
    }
}

@Composable
private fun ConfirmButton(label: String, danger: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (danger) Color(0xFFFF453A) else c.fill).bounceClick(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = AppTheme.type.headline, color = if (danger) Color.White else c.label, maxLines = 1) }
}
