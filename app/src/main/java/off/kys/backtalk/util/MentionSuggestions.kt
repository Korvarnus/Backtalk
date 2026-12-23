package off.kys.backtalk.util

import off.kys.backtalk.data.local.entity.PersonaEntity

/**
 * Pure helpers for suggesting and inserting @mentions while the user types.
 */
object MentionSuggestions {

    /** Maximum number of suggestions shown at once. */
    const val MAX_SUGGESTIONS = 8

    /** Result of inserting a mention: the new text and the cursor position after it. */
    data class TextEdit(val text: String, val cursor: Int)

    /**
     * Returns the text typed after the active `@` before [cursor], or null when no mention is active.
     * An `@` directly after a word character (for example an email address) is not a mention.
     */
    fun activeMentionQuery(text: String, cursor: Int): String? {
        val end = cursor.coerceIn(0, text.length)
        var start = end
        while (start > 0 && isWordChar(text[start - 1])) start--
        if (start == 0 || text[start - 1] != '@') return null
        if (start >= 2 && isWordChar(text[start - 2])) return null
        return text.substring(start, end)
    }

    /**
     * Returns personas whose handle or name matches [query], with handle matches first.
     */
    fun suggest(personas: List<PersonaEntity>, query: String): List<PersonaEntity> =
        personas
            .filter { persona ->
                query.isEmpty() ||
                    persona.handle.startsWith(query, ignoreCase = true) ||
                    persona.name.startsWith(query, ignoreCase = true)
            }
            .sortedWith(
                compareBy<PersonaEntity>(
                    { !it.handle.startsWith(query, ignoreCase = true) },
                    { it.handle.lowercase() }
                )
            )
            .distinctBy { it.handle.lowercase() }
            .take(MAX_SUGGESTIONS)

    /**
     * Replaces the active `@query` at [cursor] with `@handle ` and returns the new text and cursor.
     * An existing space right after the cursor is reused so the result has no double space.
     */
    fun insertMention(text: String, cursor: Int, handle: String): TextEdit {
        val end = cursor.coerceIn(0, text.length)
        val query = activeMentionQuery(text, end)
        val start = if (query != null) end - query.length - 1 else end
        val replaceEnd = if (end < text.length && text[end] == ' ') end + 1 else end
        val inserted = "@${handle.removePrefix("@")} "
        return TextEdit(
            text = text.substring(0, start) + inserted + text.substring(replaceEnd),
            cursor = start + inserted.length
        )
    }

    private fun isWordChar(char: Char): Boolean {
        val type = Character.getType(char)
        return Character.isLetterOrDigit(char) ||
            char == '_' ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }
}
