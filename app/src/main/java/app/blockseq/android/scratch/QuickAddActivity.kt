package app.blockseq.android.scratch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.blockseq.android.ui.BlockseqTheme
import kotlinx.coroutines.launch
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.FileProvider
import app.blockseq.android.ui.CameraScreen
import app.blockseq.android.ui.journalName
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The widget's +: a card over the home screen with a text box, the day the
 * note goes under (today; tap to pick another or none) and a camera button.
 * The note is kept on the phone at once (so it works offline), shown on the
 * widget, and sent to the Scratchpad page when there is a connection (a photo
 * is uploaded first).
 */
class QuickAddActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BlockseqTheme {
                // Saveable: Android may close this card while the camera app is open.
                var text by rememberSaveable { mutableStateOf("") }
                // The day the note goes under (today unless picked); null: a row of its own, no date.
                var date by rememberSaveable { mutableStateOf<LocalDate?>(LocalDate.now()) }
                var picking by remember { mutableStateOf(false) }
                // A photo taken for the note (in the cache until Add keeps it), and the camera's target file.
                var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
                var shotPath by rememberSaveable { mutableStateOf<String?>(null) }
                val photo = photoPath?.let(::File)
                var builtInCamera by remember { mutableStateOf(false) }
                val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
                    val f = shotPath?.let(::File)
                    if (ok && f != null && f.length() > 0) { photoPath?.let { File(it).delete() }; photoPath = f.path } else f?.delete()
                }
                fun openCamera() {
                    val f = File(File(cacheDir, "camera").apply { mkdirs() }, "photo_${System.currentTimeMillis()}.jpg")
                    shotPath = f.path
                    // Some camera apps do not take "capture a photo" requests: the app's own camera stands in.
                    try {
                        takePhoto.launch(FileProvider.getUriForFile(this@QuickAddActivity, "$packageName.files", f))
                    } catch (_: android.content.ActivityNotFoundException) {
                        builtInCamera = true
                    } catch (_: SecurityException) {
                        // Camera permission declared but not granted yet: the app's camera asks for it.
                        builtInCamera = true
                    }
                }
                val scope = rememberCoroutineScope()
                val focus = remember { FocusRequester() }
                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) {
                    // The window over the home screen takes a moment to get focus; then the
                    // text box gets the cursor and the keyboard opens.
                    kotlinx.coroutines.delay(350)
                    focus.requestFocus()
                    keyboard?.show()
                }
                ModalBottomSheet(onDismissRequest = { photo?.delete(); finish() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).imePadding()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("Add to Scratchpad", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { photo?.delete(); finish() }) { Icon(Icons.Filled.Close, "Close") }
                        }
                        OutlinedTextField(
                            text, { text = it }, placeholder = { Text("Write a note…") }, minLines = 3, maxLines = 10,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).focusRequester(focus),
                        )
                        photo?.let { f ->
                            val thumb = remember(f) { decodeSmall(f) }
                            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.Top) {
                                if (thumb != null) Image(thumb.asImageBitmap(), "Photo", contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)))
                                IconButton(onClick = { f.delete(); photoPath = null }) { Icon(Icons.Filled.Close, "Remove the photo") }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            // Low profile: the day as a small text button; tap to pick another day or none.
                            TextButton(onClick = { picking = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Icon(Icons.Filled.CalendarToday, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(dayLabel(date), style = MaterialTheme.typography.labelLarge)
                            }
                            IconButton(onClick = ::openCamera) { Icon(Icons.Filled.PhotoCamera, "Take a photo") }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { photo?.delete(); finish() }) { Text("Cancel") }
                            Button(enabled = text.isNotBlank() || photo != null, onClick = {
                                ScratchpadStore.add(applicationContext, text, date, photo)
                                scope.launch {
                                    ScratchpadWidget.refresh(applicationContext)
                                    ScratchpadSync.request(applicationContext)
                                    finish()
                                }
                            }) { Text("Add") }
                        }
                    }
                }
                if (picking) {
                    val state = rememberDatePickerState(initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                    DatePickerDialog(
                        onDismissRequest = { picking = false },
                        confirmButton = {
                            TextButton(onClick = {
                                state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                                picking = false
                            }) { Text("OK") }
                        },
                        dismissButton = {
                            // A row of its own on the page, under no date.
                            TextButton(onClick = { date = null; picking = false }) { Text("No date") }
                        },
                    ) { DatePicker(state) }
                }
                val target = shotPath?.let(::File)
                if (builtInCamera && target != null) {
                    CameraScreen(target) { taken ->
                        builtInCamera = false
                        if (taken) { photo?.delete(); photoPath = target.path } else target.delete()
                    }
                }
            }
        }
    }
}

/** The day button's text: Today, Yesterday, a journal date, or No date. */
private fun dayLabel(date: LocalDate?): String = when (date) {
    null -> "No date"
    LocalDate.now() -> "Today"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> journalName(date)
}

/** A small, upright copy of a photo for the preview. */
private fun decodeSmall(f: File): android.graphics.Bitmap? {
    val t = File.createTempFile("preview", ".jpg", f.parentFile)
    return try {
        app.blockseq.android.scratch.ScratchpadSync.writeThumb(f.readBytes(), t)
        BitmapFactory.decodeFile(t.path)
    } catch (_: Exception) {
        null
    } finally {
        t.delete()
    }
}
