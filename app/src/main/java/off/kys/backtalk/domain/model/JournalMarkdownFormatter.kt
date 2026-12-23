package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Formats messages as a readable Markdown journal grouped by date.
 * Each entry shows the time, author persona and its hashtags.
 */
object JournalMarkdownFormatter {

    private val HASHTAG_REGEX = Regex("#([\\p{L}\\p{M}\\p{N}_]+)")
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

    fun format(
        messages: List<MessageEntity>,
        personas: List<PersonaEntity>,
        title: String,
        tagsLabel: String,
        selfName: String,
        mediaLabel: String,
        emptyLabel: String,
        zone: ZoneId = ZoneId.systemDefault(),
        options: JournalExportOptions = JournalExportOptions(),
        mediaLinksLabel: String = "Media"
    ): String {
        val builder = StringBuilder()
        builder.append("# ").append(title.trim()).append("\n\n")
        val selected = selectMessages(messages, options, zone)
        if (selected.isEmpty()) {
            builder.append("_").append(emptyLabel.trim()).append("_\n")
            return builder.toString()
        }

        val personaById = personas.associateBy { it.id }
        val sorted = selected.sortedWith(
            compareBy<MessageEntity> { it.timestamp }.thenBy { it.id.value }
        )
        var currentDate: LocalDate? = null

        sorted.forEach { message ->
            val zoned = Instant.ofEpochMilli(message.timestamp).atZone(zone)
            val date = zoned.toLocalDate()
            if (date != currentDate) {
                if (currentDate != null) {
                    builder.append("---\n\n")
                }
                builder.append("## ").append(date).append("\n\n")
                currentDate = date
            }

            val personaId = message.personaId
            val persona = personaId?.let { personaById[it] }
            val author = when {
                persona != null -> "${persona.name} (@${persona.handle})"
                personaId == null -> "$selfName (@you)"
                else -> personaId
            }
            val text = (message.editedText ?: message.text).trim()

            builder.append("### ")
                .append(TIME_FORMATTER.format(zoned))
                .append(" · ")
                .append(author)
                .append("\n\n")
            builder.append(text.ifEmpty { mediaLabel.trim() }).append("\n\n")

            if (options.includeMediaLinks) {
                val mediaPaths = messageMediaPaths(message)
                if (mediaPaths.isNotEmpty()) {
                    builder.append("**")
                        .append(mediaLinksLabel.trim())
                        .append(":** ")
                        .append(mediaPaths.joinToString(" · ", transform = ::formatMediaLink))
                        .append("\n\n")
                }
            }

            val tags = extractTags(text)
            if (tags.isNotEmpty()) {
                builder.append("**")
                    .append(tagsLabel.trim())
                    .append(":** ")
                    .append(tags.joinToString(" ") { "#$it" })
                    .append("\n\n")
            }
        }

        return builder.toString().trimEnd() + "\n"
    }

    private fun selectMessages(
        messages: List<MessageEntity>,
        options: JournalExportOptions,
        zone: ZoneId
    ): List<MessageEntity> {
        val source = if (options.threadRootId != null) {
            val root = messages.firstOrNull { it.id == options.threadRootId }
            if (root == null) {
                emptyList()
            } else {
                buildThread(root, messages).let { listOf(it.root) + it.replies }
            }
        } else {
            messages
        }

        return source.filter { message ->
            val date = Instant.ofEpochMilli(message.timestamp).atZone(zone).toLocalDate()
            val afterStart = options.fromDate == null || !date.isBefore(options.fromDate)
            val beforeEnd = options.toDate == null || !date.isAfter(options.toDate)
            val matchesPersona = when (val filter = options.personaFilter) {
                JournalPersonaFilter.All -> true
                JournalPersonaFilter.Self -> message.personaId == null
                is JournalPersonaFilter.Persona -> message.personaId == filter.id
            }
            afterStart && beforeEnd && matchesPersona
        }
    }

    private fun messageMediaPaths(message: MessageEntity): List<String> = buildList {
        message.voicePath?.let(::add)
        message.mediaPath?.let(::add)
        message.mediaPaths?.let(::addAll)
    }.distinct()

    private fun formatMediaLink(path: String): String {
        val name = path.substringAfterLast('/').ifBlank { path }
            .replace("[", "\\[")
            .replace("]", "\\]")
        val uri = if (path.contains("://")) path else File(path).toURI().toString()
        return "[$name](<$uri>)"
    }

    private fun extractTags(text: String): List<String> =
        HASHTAG_REGEX.findAll(text)
            .map { match -> match.groupValues[1] }
            .distinctBy { it.lowercase() }
            .toList()
}
