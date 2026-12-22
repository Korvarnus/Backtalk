package off.kys.backtalk.util

import off.kys.backtalk.data.local.entity.PersonaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MentionSuggestionsTest {

    private val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)
    private val ayse = PersonaEntity(id = "p2", name = "Ayşe", handle = "ayse", createdAt = 2)

    @Test
    fun `active mention query is read after at sign before cursor`() {
        assertEquals("", MentionSuggestions.activeMentionQuery("hello @", 7))
        assertEquals("ömer", MentionSuggestions.activeMentionQuery("hello @ömer", 11))
        assertEquals("al", MentionSuggestions.activeMentionQuery("hello @ali", 9))
        assertNull(MentionSuggestions.activeMentionQuery("hello world", 11))
        assertNull(MentionSuggestions.activeMentionQuery("mail@example.com", 6))
    }

    @Test
    fun `suggestions match handle or name and put handle matches first`() {
        val personas = listOf(ali, ayse)
        assertEquals(listOf(ali, ayse), MentionSuggestions.suggest(personas, "a"))
        assertEquals(listOf(ayse), MentionSuggestions.suggest(personas, "ayş"))
        assertEquals(listOf(ali), MentionSuggestions.suggest(personas, "AL"))
        assertEquals(listOf(ali, ayse), MentionSuggestions.suggest(personas, ""))
    }

    @Test
    fun `insert mention replaces active query and moves cursor after inserted handle`() {
        val edit = MentionSuggestions.insertMention("hello @al", 9, "ali")
        assertEquals("hello @ali ", edit.text)
        assertEquals(11, edit.cursor)
    }
}
