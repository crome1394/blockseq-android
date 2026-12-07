package app.blockseq.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.VpnKeyOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag

/** Settings → Controls at the bottom: action buttons sit along the bottom edge. */
val LocalControlsAtBottom = staticCompositionLocalOf { true }

/** Settings → Code blocks: how long code blocks fold. */
val LocalCodeFold = staticCompositionLocalOf { app.blockseq.android.data.CodeFold() }

/**
 * The padlock for #Encrypted blocks, coloured so its state reads at a glance:
 * bright green and closed while locked (secure), bright red and open while
 * unlocked.
 */
@Composable
fun LockButton(unlocked: Boolean, onLock: () -> Unit, onUnlock: () -> Unit) {
    if (unlocked) {
        IconButton(onClick = onLock, modifier = Modifier.testTag("lock")) { Icon(Icons.Filled.LockOpen, "Lock encrypted blocks", tint = Color(0xFFFF1744)) }
    } else {
        IconButton(onClick = onUnlock, modifier = Modifier.testTag("unlock-button")) { Icon(Icons.Filled.Lock, "Unlock encrypted blocks", tint = Color(0xFF00E676)) }
    }
}

/**
 * The Tailscale key for the top bar, left of the padlock: a key while the VPN
 * is up, struck through while it is down, coloured by [tailscaleColor]; tap to connect or disconnect by hand
 * (as the key in the ☰ menu). Shown while Settings → Show Tailscale button is on.
 */
@Composable
fun TailscaleButton(model: app.blockseq.android.AppModel) {
    if (!model.showTailscaleButton) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val on by androidx.compose.runtime.remember { app.blockseq.android.net.Tailscale.vpnActiveFlow(context) }
        .collectAsState(initial = app.blockseq.android.net.Tailscale.isVpnActive(context))
    val label = when {
        model.tailscale.connecting -> "Tailscale connecting"
        on -> "Disconnect Tailscale"
        else -> "Connect Tailscale"
    }
    IconButton(onClick = {
        if (app.blockseq.android.net.Tailscale.isInstalled(context)) model.tailscale.toggle()
        else android.widget.Toast.makeText(context, "Tailscale is not installed", android.widget.Toast.LENGTH_SHORT).show()
    }, modifier = Modifier.testTag("tailscale")) {
        Icon(
            if (on) Icons.Filled.VpnKey else Icons.Filled.VpnKeyOff, label,
            tint = tailscaleColor(on, model.tailscale.connecting),
        )
    }
}

/**
 * The Tailscale key's colour: bright blue while connected, amber while
 * connecting, grey while off. Kept apart from the padlock's green and red.
 */
@Composable
fun tailscaleColor(on: Boolean, connecting: Boolean): Color = when {
    connecting -> Color(0xFFFFC400)
    on -> Color(0xFF40C4FF)
    else -> androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
}

/** Copies text to the clipboard and says so. */
fun copyText(context: android.content.Context, text: String) {
    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
    cm.setPrimaryClip(android.content.ClipData.newPlainText("code", text))
    android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
}

/** A card's title with an X at the top right that closes it. */
@androidx.compose.runtime.Composable
fun TitleWithClose(title: String, onClose: () -> Unit, tag: String = "card-close") {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.Text(title, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose, modifier = Modifier.testTag(tag)) { Icon(androidx.compose.material.icons.Icons.Filled.Close, "Close") }
    }
}
