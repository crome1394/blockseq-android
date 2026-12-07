package app.blockseq.android

import app.blockseq.android.outline.Block
import app.blockseq.android.scratch.Line
import app.blockseq.android.scratch.PendingNote
import app.blockseq.android.scratch.ScratchRow
import app.blockseq.android.scratch.ScratchState
import app.blockseq.android.scratch.widgetLines
import app.blockseq.android.scratch.withPending
import org.junit.Assert.assertEquals
import org.junit.Test

class ScratchpadTest {
    private val d12 = "[[Nov 12th, 2026]]"
    private val d13 = "[[Nov 13th, 2026]]"
    private fun note(id: String, text: String, day: String) = PendingNote(id, text, 0, day)

    @Test fun notesGoUnderTheirDay() {
        val page = listOf(Block("a", null, d12), Block("b", "a", "Hello2day"), Block("c", "b", "deeper"), Block("x", null, "Loose row"))
        val out = withPending(page, listOf(note("n1", "Late note", d12), note("n2", "Hi There", d13), note("n3", "Final Note", d13)))
        // Nov 12th's note after its last descendant; Nov 13th made once at the end, both notes under it.
        assertEquals(listOf("a", "b", "c", "n1", "x"), out.take(5).map { it.id })
        assertEquals("a", out[3].parentId)
        val head = out[5]
        assertEquals(d13 to null, head.content to head.parentId)
        assertEquals(listOf("n2" to head.id, "n3" to head.id), out.drop(6).map { it.id to it.parentId })
    }

    @Test fun sameDayRowOnRetry() {
        val a = withPending(emptyList(), listOf(note("n1", "x", d13)))
        val b = withPending(emptyList(), listOf(note("n1", "x", d13)))
        assertEquals(a, b)
    }

    @Test fun treeAfterADayIsNotPartOfIt() {
        val rows = listOf(
            ScratchRow("a", d12), ScratchRow("b", "Under the day", 1, "a"),
            ScratchRow("x", "Separate tree"), ScratchRow("y", "its child", 1, "x"),
            ScratchRow("c", d13), ScratchRow("d", "Next day", 1, "c"),
        )
        fun show(l: Line) = when (l) { is Line.Day -> "# ${l.day}"; Line.Undated -> "---"; is Line.Note -> "  ".repeat(l.depth) + l.content }
        assertEquals(
            listOf("# Nov 12th, 2026", "Under the day", "---", "Separate tree", "  its child", "# Nov 13th, 2026", "Next day"),
            widgetLines(ScratchState(rows), newestFirst = false).map(::show),
        )
        // Newest first: the undated tree sits between the days, still under no heading.
        assertEquals(
            listOf("# Nov 13th, 2026", "Next day", "---", "Separate tree", "  its child", "# Nov 12th, 2026", "Under the day"),
            widgetLines(ScratchState(rows), newestFirst = true).map(::show),
        )
    }

    @Test fun noDateIsARowOfItsOwn() {
        val page = listOf(Block("a", null, d12), Block("b", "a", "Under the day"))
        val out = withPending(page, listOf(PendingNote("n1", "Loose", 0, day = null)))
        assertEquals(listOf("a", "b", "n1"), out.map { it.id })
        assertEquals(null, out.last().parentId)
    }

    @Test fun waitingPhotoShowsItsThumbnail() {
        val p = PendingNote("n1", "Look", 0, d13, photo = "n1.jpg")
        assertEquals("Look\n![photo](pending/pending-n1.jpg){:size \"small\"}", p.shown())
        assertEquals("![photo](pending/pending-n1.jpg){:size \"small\"}", p.copy(content = "").shown())
        assertEquals("Look", p.copy(photo = null).shown())
    }

    @Test fun pictureSizeIsKept() {
        val img = app.blockseq.android.render.parts("![p](../assets/p.jpg){:size \"small\"}").single() as app.blockseq.android.render.Part.Image
        assertEquals("small" to "../assets/p.jpg", img.size to img.src)
        val plain = app.blockseq.android.render.parts("Text ![p](../assets/q.jpg) more").filterIsInstance<app.blockseq.android.render.Part.Image>().single()
        assertEquals(null, plain.size)
    }
}
