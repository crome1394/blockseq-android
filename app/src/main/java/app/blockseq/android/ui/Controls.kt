package app.blockseq.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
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
