package app.blockseq.android.scratch

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.blockseq.android.MainActivity
import app.blockseq.android.R
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import app.blockseq.android.render.Part
import app.blockseq.android.render.TAG_REGEX
import app.blockseq.android.render.tagColors
import app.blockseq.android.render.parts
import app.blockseq.android.render.shownText
import java.io.File

/** Each widget's state: only a revision; the look is shared ([WidgetPrefs]). */
object WidgetLook {
    /** Bumped after every change to the phone's Scratchpad or the look, so the widget reads them again. */
    val REVISION = androidx.datastore.preferences.core.longPreferencesKey("revision")
}

/** One line of the widget: a day heading, or a row. */
internal sealed interface Line {
    data class Day(val day: String) : Line
    /** Ends the day above: the rows after it belong to no date. */
    data object Undated : Line
    data class Note(val content: String, val depth: Int, val waiting: Boolean) : Line
}

/** The widget's lines for [state]: day headings, notes, and breaks before rows that belong to no day. */
internal fun widgetLines(state: ScratchState, newestFirst: Boolean): List<Line> {
    // Rows as synced plus notes not sent yet; each top-level row keeps its children with it.
    // The page as it will be once the waiting notes are sent (each under its day).
    val waitingIds = state.pending.map { it.id }.toSet()
    val merged = withPending(state.rows.map { app.blockseq.android.outline.Block(it.id, it.parent, it.content) }, state.pending.map { it.copy(content = it.shown()) })
    val depthOf = HashMap<String, Int>()
    val groups = mutableListOf<MutableList<Line.Note>>()
    merged.forEach { b ->
        val d = b.parentId?.let { (depthOf[it] ?: 0) + 1 } ?: 0
        depthOf[b.id] = d
        val line = Line.Note(b.content, d, b.id in waitingIds)
        if (d == 0 || groups.isEmpty()) groups += mutableListOf(line) else groups.last() += line
    }
    // Days in page order: a date row alone ([[Nov 13th, 2026]]) starts a day and
    // becomes its heading, with its children as the day's notes; older rows carry
    // the date at their start. A top-level tree with no date of its own belongs to
    // no day, even right after one: it starts an undated section (no heading).
    val days = mutableListOf<Pair<String?, MutableList<List<Line.Note>>>>()
    for (g in groups) {
        val s = ScratchpadWidget.splitStamp(shownText(g.first().content))
        val dateRow = s.day != null && s.body.isBlank()
        if (days.isEmpty() || s.day != days.last().first) days += s.day to mutableListOf()
        if (!dateRow) days.last().second += g
        else {
            // A date row's children are that day's notes, shown one level up under the heading.
            val kids = g.drop(1).map { it.copy(depth = it.depth - 1) }
            kids.forEach { k -> if (k.depth == 0 || days.last().second.isEmpty()) days.last().second += listOf(k) else days.last().second[days.last().second.lastIndex] = days.last().second.last() + k }
        }
    }
    return buildList {
        for ((day, gs) in if (newestFirst) days.reversed() else days) {
            if (gs.isEmpty()) continue
            if (day != null) add(Line.Day(day)) else if (isNotEmpty()) add(Line.Undated)
            (if (newestFirst) gs.reversed() else gs).forEach { addAll(it) }
        }
    }
}

/**
 * The Scratchpad on the home screen: the page's rows (newest first unless the
 * widget is set otherwise), pictures as thumbnails, notes still waiting to be
 * sent marked ⏳, sync and + buttons, and a Blockseq title that opens the
 * app's home screen. Read only; tap a row to open the page in the app. Works offline
 * from the phone's copy.
 */
class ScratchpadWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val images = ScratchpadStore.imageDir(context)
        provideContent {
            val prefs = currentState<Preferences>()
            // Read again whenever the revision changes (a sync or a new note), not only at start.
            val rev = prefs[WidgetLook.REVISION]
            val state = androidx.compose.runtime.remember(rev) { ScratchpadStore.load(context) }
            val look = androidx.compose.runtime.remember(rev) { WidgetPrefs.load(context) }
            Content(context, state, images, look)
        }
    }

    @Composable
    private fun Content(context: Context, state: ScratchState, images: File, look: WidgetLookPrefs) {
        val text = Color(look.text)
        val fg = ColorProvider(text)
        val dim = ColorProvider(text.copy(alpha = 0.65f))
        val open = actionStartActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN_PAGE, SCRATCHPAD).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        val ordered = widgetLines(state, look.newestFirst)
        @Composable
        fun Buttons() {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // The app's home screen, not the Scratchpad (a row opens that).
                val home = actionStartActivity(Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN_HOME, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                // The app icon, small, then the name; both open the home screen.
                Row(GlanceModifier.defaultWeight().clickable(home), verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_widget_logo), null, modifier = GlanceModifier.size(18.dp))
                    Spacer(GlanceModifier.width(6.dp))
                    Text("Blockseq", style = TextStyle(color = fg, fontSize = 16.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(GlanceModifier.width(10.dp))
                Image(ImageProvider(R.drawable.ic_widget_sync), "Sync", colorFilter = ColorFilter.tint(fg), modifier = GlanceModifier.size(28.dp).padding(2.dp).clickable(actionRunCallback<SyncNow>()))
                Spacer(GlanceModifier.width(10.dp))
                Image(ImageProvider(R.drawable.ic_widget_add), "Add a note", colorFilter = ColorFilter.tint(fg), modifier = GlanceModifier.size(28.dp).padding(2.dp).clickable(actionStartActivity(Intent(context, QuickAddActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))))
            }
        }
        Column(GlanceModifier.fillMaxSize().background(Color(look.background)).cornerRadius(16.dp).padding(12.dp)) {
            if (!look.buttonsBottom) Buttons()
            val status = buildList {
                if (state.pending.isNotEmpty()) add("⏳ ${state.pending.size} waiting")
                state.error?.let { add(it) } ?: state.lastSync?.let { add("Synced ${syncedAt(it)}") }
            }.joinToString(" · ")
            // The sync status on the left, the page's name on the right (tap it to open the page).
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(status, style = TextStyle(color = dim, fontSize = 11.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                Text(SCRATCHPAD, style = TextStyle(color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1, modifier = GlanceModifier.padding(start = 8.dp).clickable(open))
            }
            Spacer(GlanceModifier.height(6.dp))
            val body = GlanceModifier.fillMaxWidth().defaultWeight()
            when {
                ordered.isEmpty() -> Column(body) { Text("Nothing yet. Tap + to add a note.", style = TextStyle(color = dim, fontSize = 13.sp)) }
                else -> LazyColumn(body) {
                    items(ordered) { line ->
                        when (line) {
                            Line.Undated -> androidx.glance.layout.Box(GlanceModifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
                                androidx.glance.layout.Box(GlanceModifier.fillMaxWidth().height(1.dp).background(dim)) {}
                            }
                            is Line.Day -> Text(line.day, style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold), modifier = GlanceModifier.padding(top = 8.dp, bottom = 2.dp))
                            is Line.Note -> Row(GlanceModifier.fillMaxWidth().padding(start = (line.depth * 14).dp, top = 3.dp, bottom = 3.dp).clickable(open)) {
                                RowContent(context, line.content, line.waiting, images, text, fg, dim)
                            }
                        }
                    }
                }
            }
            if (look.buttonsBottom) { Spacer(GlanceModifier.height(6.dp)); Buttons() }
        }
    }

    @Composable
    private fun RowContent(context: Context, content: String, waiting: Boolean, images: File, text: Color, fg: ColorProvider, dim: ColorProvider) {
        val (_, time, body) = splitStamp(shownText(content))
        Column(GlanceModifier.fillMaxWidth()) {
            if (time != null || waiting) Text(listOfNotNull(time, if (waiting) "⏳ not sent yet" else null).joinToString(" · "), style = TextStyle(color = dim, fontSize = 11.sp))
            parts(body).forEach { part ->
                when (part) {
                    is Part.Image -> {
                        val f = File(images, ScratchpadSync.thumbName(part.src))
                        val bmp = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
                        // Very small ({:size "small"}) is 96 wide, as in the web app; other pictures fill the width.
                        val sized = if (part.size == "small" && bmp != null) GlanceModifier.width(SMALL_PICTURE.dp).height((SMALL_PICTURE * bmp.height / bmp.width.coerceAtLeast(1)).dp) else GlanceModifier.fillMaxWidth()
                        if (bmp != null) Image(ImageProvider(bmp), part.alt, modifier = sized.cornerRadius(8.dp).padding(vertical = 2.dp))
                        else Text("🖼 ${part.alt.ifEmpty { "picture" }}", style = TextStyle(color = dim, fontSize = 13.sp))
                    }
                    is Part.Rule -> androidx.glance.layout.Box(GlanceModifier.fillMaxWidth().height(1.dp).background(dim)) {}
                    is Part.Code -> Text(part.code, style = TextStyle(color = fg, fontSize = 12.sp), maxLines = 8)
                    is Part.Text -> if (part.text.isNotBlank()) RichText(context, part.text, text, if (part.heading in 1..3) 16f else 14f, fg)
                    is Part.Table -> Text(part.rows.joinToString("\n") { it.joinToString("  ·  ") }, style = TextStyle(color = fg, fontSize = 12.sp))
                    is Part.Admonition -> RichText(context, part.text, text, 13f, fg)
                    is Part.Maths -> Text(part.tex, style = TextStyle(color = dim, fontSize = 12.sp))
                }
            }
            if (content.contains("encrypted:: ")) Text(if (WidgetLockState.unlocked) "🔓 Unlocked in the app. Open it to read." else "🔒 Encrypted. Open in the app to unlock.", style = TextStyle(color = dim, fontSize = 12.sp))
        }
    }

    /**
     * Block text with its #tags coloured as in the app (same colour per tag
     * name). Text without tags stays a plain Glance Text.
     */
    @Composable
    private fun RichText(context: Context, markdown: String, text: Color, sizeSp: Float, fg: ColorProvider) {
        if (!TAG_REGEX.containsMatchIn(markdown)) {
            Text(plain(markdown), style = TextStyle(color = fg, fontSize = sizeSp.sp))
            return
        }
        // Light text means a dark widget background: use the dark-theme tag colours.
        val dark = text.luminance() > 0.5f
        val rv = android.widget.RemoteViews(context.packageName, R.layout.widget_rich_text)
        rv.setTextViewText(R.id.rich_text, tagged(markdown, dark))
        rv.setTextColor(R.id.rich_text, text.toArgb())
        rv.setTextViewTextSize(R.id.rich_text, android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp)
        androidx.glance.appwidget.AndroidRemoteViews(rv, GlanceModifier.fillMaxWidth())
    }

    companion object {
        /** [plain] text, with each #tag in its colour on its tinted background. */
        fun tagged(markdown: String, dark: Boolean): CharSequence {
            val out = android.text.SpannableStringBuilder()
            var at = 0
            for (m in TAG_REGEX.findAll(markdown)) {
                out.append(plain(markdown.substring(at, m.range.first)))
                val name = m.groupValues[1].ifEmpty { m.groupValues[2] }
                val (tagFg, tagBg) = tagColors(name, dark)
                val start = out.length
                // Thin spaces pad the tinted background, like the app's tag chips.
                out.append("\u2009#").append(name).append("\u2009")
                out.setSpan(android.text.style.ForegroundColorSpan(tagFg.toArgb()), start, out.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(android.text.style.BackgroundColorSpan(tagBg.toArgb()), start, out.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                at = m.range.last + 1
            }
            out.append(plain(markdown.substring(at)))
            return out
        }

        /** The width of a very small picture ({:size "small"}), as the web app's 96 px. */
        private const val SMALL_PICTURE = 96

        /** Redraws every Scratchpad widget with the phone's current copy. */
        suspend fun refresh(context: Context) {
            val manager = androidx.glance.appwidget.GlanceAppWidgetManager(context)
            for (id in manager.getGlanceIds(ScratchpadWidget::class.java)) {
                androidx.glance.appwidget.state.updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { prefs ->
                    prefs.toMutablePreferences().apply { this[WidgetLook.REVISION] = System.nanoTime() }
                }
                ScratchpadWidget().update(context, id)
            }
        }

        // A day, then a time if the note has one (older notes); seconds are dropped.
        private val STAMP = Regex("""^\[\[([A-Z][a-z]{2} \d{1,2}(?:st|nd|rd|th), \d{4})\]\]\s*(?:(\d{1,2}:\d{2})(?::\d{2})?\s*)?""")

        data class Stamp(val day: String?, val time: String?, val body: String)

        /** "[[Nov 12th, 2026]] 21:48:05 Buy stakes" → ("Nov 12th, 2026", "21:48", "Buy stakes"); the time is optional. */
        fun splitStamp(text: String): Stamp {
            val m = STAMP.find(text) ?: return Stamp(null, null, text)
            return Stamp(m.groupValues[1], m.groupValues[2].ifEmpty { null }, text.substring(m.range.last + 1))
        }

        /**
         * When the copy was synced, as a clock time (a date when not today). Not
         * "5 minutes ago": the widget is only redrawn on a sync, so that text froze
         * and an old copy looked fresh.
         */
        fun syncedAt(time: Long): String = android.text.format.DateUtils.formatSameDayTime(
            time, System.currentTimeMillis(), java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).toString()

        /** Markdown made readable as plain widget text. */
        fun plain(text: String): String = text
            .replace(Regex("""\[\[([^\]]+)\]\]"""), "$1")
            .replace(Regex("""\[([^\]]+)\]\((https?://[^)\s]+)\)"""), "$1")
            .replace(Regex("""\*\*(.+?)\*\*|__(.+?)__"""), "$1$2")
            .replace(Regex("""``(.+?)``|`([^`]+)`"""), "$1$2")
            .replace(Regex("""~~(.+?)~~|==(.+?)=="""), "$1$2")
    }
}

/** The widget's sync button. */
class SyncNow : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        ScratchpadStore.update(context) { it.copy(error = "Syncing…") }
        ScratchpadWidget.refresh(context)
        ScratchpadSync.sync(context)
    }
}

class ScratchpadWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ScratchpadWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ScratchpadSync.schedule(context)
        ScratchpadSync.request(context)
    }

    // Also when a widget is added or the phone restarts: the interval may have changed with no widget around.
    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        ScratchpadSync.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        ScratchpadSync.unschedule(context)
    }
}

