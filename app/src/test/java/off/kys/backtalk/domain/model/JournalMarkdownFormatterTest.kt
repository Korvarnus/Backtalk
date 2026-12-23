package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class JournalMarkdownFormatterTest {

    private val zone = ZoneOffset.UTC
    private val ali = PersonaEntity(id = "p1", name = "Ali", handle = "ali", createdAt = 1)

    private fun message(
        id: Long,
        hour: Int,
        day: Int,
        text: String,
        personaId: String? = null,
        editedText: String? = null,
        replyTo: Long? = null,
        mediaPath: String? = null,
        mediaPaths: List<String>? = null,
        voicePath: String? = null
    ) = MessageEntity(
        id = MessageId(id),
        text = text,
        timestamp = LocalDate.of(2026, 6, day)
            .atTime(hour, 5)
            .toInstant(zone)
            .toEpochMilli(),
        repliedToId = replyTo?.let(::MessageId),
        personaId = personaId,
        editedText = editedText,
        mediaPath = mediaPath,
        mediaPaths = mediaPaths,
        voicePath = voicePath
    )

    private fun format(
        messages: List<MessageEntity>,
        options: JournalExportOptions = JournalExportOptions()
    ) = JournalMarkdownFormatter.format(
        messages = messages,
        personas = listOf(ali),
        title = "Backtalk Günlüğü",
        tagsLabel = "Etiketler",
        selfName = "Sen",
        mediaLabel = "Medya veya sesli mesaj",
        emptyLabel = "Henüz günlük kaydı yok.",
        zone = zone,
        options = options,
        mediaLinksLabel = "Medya"
    )

    @Test
    fun `format groups entries by date with persona and tags`() {
        val markdown = format(
            listOf(
                message(2, 20, 14, "Yazı", personaId = null, editedText = "Düzenlendi #günlük"),
                message(1, 9, 14, "Merhaba #Günlük #yaz", personaId = ali.id)
            )
        )

        assertEquals(
            """
            # Backtalk Günlüğü

            ## 2026-06-14

            ### 09:05 · Ali (@ali)

            Merhaba #Günlük #yaz

            **Etiketler:** #Günlük #yaz

            ### 20:05 · Sen (@you)

            Düzenlendi #günlük

            **Etiketler:** #günlük
            """.trimIndent() + "\n",
            markdown
        )
    }

    @Test
    fun `format separates dates and uses the media fallback for empty text`() {
        val markdown = format(
            listOf(
                message(1, 9, 14, "first"),
                message(2, 8, 15, "   ", personaId = "deleted-persona")
            )
        )

        assertEquals(
            """
            # Backtalk Günlüğü

            ## 2026-06-14

            ### 09:05 · Sen (@you)

            first

            ---

            ## 2026-06-15

            ### 08:05 · deleted-persona

            Medya veya sesli mesaj
            """.trimIndent() + "\n",
            markdown
        )
    }

    @Test
    fun `format returns an empty note when there are no messages`() {
        assertEquals(
            "# Backtalk Günlüğü\n\n_Henüz günlük kaydı yok._\n",
            format(emptyList())
        )
    }

    @Test
    fun `format filters messages by inclusive date range and persona`() {
        val messages = listOf(
            message(1, 9, 14, "self first"),
            message(2, 10, 15, "ali middle", personaId = ali.id),
            message(3, 11, 16, "self late"),
            message(4, 12, 17, "ali late", personaId = ali.id)
        )

        val dateOnly = format(
            messages,
            options = JournalExportOptions(
                fromDate = LocalDate.of(2026, 6, 15),
                toDate = LocalDate.of(2026, 6, 16)
            )
        )
        assertFalse(dateOnly.contains("self first"))
        assertTrue(dateOnly.contains("ali middle"))
        assertTrue(dateOnly.contains("self late"))
        assertFalse(dateOnly.contains("ali late"))

        val selfOnly = format(
            messages,
            options = JournalExportOptions(
                fromDate = LocalDate.of(2026, 6, 14),
                personaFilter = JournalPersonaFilter.Self
            )
        )
        assertTrue(selfOnly.contains("self first"))
        assertTrue(selfOnly.contains("self late"))
        assertFalse(selfOnly.contains("ali middle"))
        assertFalse(selfOnly.contains("ali late"))

        val aliOnly = format(
            messages,
            options = JournalExportOptions(
                toDate = LocalDate.of(2026, 6, 15),
                personaFilter = JournalPersonaFilter.Persona(ali.id)
            )
        )
        assertTrue(aliOnly.contains("ali middle"))
        assertFalse(aliOnly.contains("ali late"))
        assertFalse(aliOnly.contains("self first"))
    }

    @Test
    fun `format exports only the selected thread and its replies`() {
        val markdown = format(
            listOf(
                message(1, 9, 14, "root"),
                message(2, 10, 14, "reply", replyTo = 1),
                message(3, 11, 15, "nested reply", personaId = ali.id, replyTo = 2),
                message(4, 12, 15, "other root")
            ),
            options = JournalExportOptions(threadRootId = MessageId(1))
        )

        assertTrue(markdown.contains("root"))
        assertTrue(markdown.contains("reply"))
        assertTrue(markdown.contains("nested reply"))
        assertFalse(markdown.contains("other root"))
    }

    @Test
    fun `format includes media links only when enabled`() {
        val message = message(
            1,
            9,
            14,
            "with media",
            mediaPath = "/storage/photo.jpg",
            mediaPaths = listOf("/storage/second photo.jpg", "/storage/photo.jpg"),
            voicePath = "/storage/note.m4a"
        )

        val withoutLinks = format(listOf(message))
        assertFalse(withoutLinks.contains("file:"))

        val withLinks = format(
            listOf(message),
            options = JournalExportOptions(includeMediaLinks = true)
        )
        assertTrue(
            withLinks.contains(
                "**Medya:** [note.m4a](<file:/storage/note.m4a>) · " +
                    "[photo.jpg](<file:/storage/photo.jpg>) · " +
                    "[second photo.jpg](<file:/storage/second%20photo.jpg>)"
            )
        )
    }

    @Test
    fun `format returns the empty selection label when filters exclude all messages`() {
        val markdown = JournalMarkdownFormatter.format(
            messages = listOf(message(1, 9, 14, "hello")),
            personas = emptyList(),
            title = "Backtalk Günlüğü",
            tagsLabel = "Etiketler",
            selfName = "Sen",
            mediaLabel = "Medya veya sesli mesaj",
            emptyLabel = "Bu dışa aktarmaya uyan kayıt yok.",
            zone = zone,
            options = JournalExportOptions(
                fromDate = LocalDate.of(2026, 6, 20),
                toDate = LocalDate.of(2026, 6, 21)
            )
        )

        assertEquals(
            "# Backtalk Günlüğü\n\n_Bu dışa aktarmaya uyan kayıt yok._\n",
            markdown
        )
    }
}
