package dev.cairn.agent.domains.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadNoteScreenTest {

    @Test fun `frontmatter est retire, un --- dans le corps est conserve`() {
        val content = """
            |---
            |created: 2026-12-17T20:05:09
            |source: text
            |tags: [cairn]
            |---
            |
            |Voici le corps
            |---
            |Encore du texte
            |
        """.trimMargin()

        assertEquals("Voici le corps\n---\nEncore du texte\n", stripFrontmatter(content))
    }

    @Test fun `note sans frontmatter est retournee telle quelle`() {
        assertEquals("Simple texte\n---\nmais pas de frontmatter", stripFrontmatter("Simple texte\n---\nmais pas de frontmatter"))
    }

    @Test fun `frontmatter seul laisse une chaîne vide`() {
        assertEquals("", stripFrontmatter("---\ntags: [cairn]\n---\n"))
    }
}
