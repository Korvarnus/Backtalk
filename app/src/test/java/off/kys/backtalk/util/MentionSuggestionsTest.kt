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
        assertEquals("al", MentionSuggestions.activeMentionQuery("hello @al world", 9))
        assertNull(MentionSuggestions.activeMentionQuery("a_b@example", 5))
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
    fun `suggestions are limited and deduplicated by handle`() {
        val personas = (1..10).map { index ->
            PersonaEntity(id = "p$index", name = "User $index", handle = "user$index", createdAt = index.toLong())
        } + PersonaEntity(id = "dupe", name = "Dupe", handle = "USER1", createdAt = 99)

        val result = MentionSuggestions.suggest(personas, "u")

        assertEquals(MentionSuggestions.MAX_SUGGESTIONS, result.size)
        assertEquals(result.size, result.map { it.handle.lowercase() }.distinct().size)
        assertEquals("user1", result.first().handle)
    }

    @Test
    fun `insert mention replaces active query and moves cursor after inserted handle`() {
        val edit = MentionSuggestions.insertMention("hello @al", 9, "ali")
        assertEquals("hello @ali ", edit.text)
        assertEquals(11, edit.cursor)
    }

    @Test
    fun `insert mention before an existing space does not add a second space`() {
        val edit = MentionSuggestions.insertMention("hello @al world", 9, "ali")
        assertEquals("hello @ali world", edit.text)
        assertEquals(11, edit.cursor)
    }

    @Test
    fun `insert mention works for an empty at query and without an active mention`() {
        val afterAt = MentionSuggestions.insertMention("@", 1, "@ali")
        assertEquals("@ali ", afterAt.text)
        assertEquals(5, afterAt.cursor)

        val plain = MentionSuggestions.insertMention("hi ", 3, "ali")
        assertEquals("hi @ali ", plain.text)
        assertEquals(8, plain.cursor)
    }
}
