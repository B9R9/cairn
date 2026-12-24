package dev.cairn.agent.domains.items

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTextTest {
    @Test fun `la premiere ligne sert de titre`() {
        assertEquals("Pain" to "Et du beurre\nsalé", splitNoteText("Pain\n\nEt du beurre\nsalé\n"))
        assertEquals("Pain" to "", splitNoteText(" Pain "))
    }

    @Test fun `un long paragraphe est abrege sans rien perdre`() {
        val text = "mot ".repeat(60).trim()
        val (title, details) = splitNoteText(text)

        assertTrue(title.length <= MAX_TITLE_CHARS && title.endsWith("mot…"))
        assertEquals(text, details)
        assertEquals(text, joinNoteText(title, details))
    }
}
