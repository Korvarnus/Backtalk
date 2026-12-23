package off.kys.backtalk.domain.model

import java.time.LocalDate

/**
 * Selects which authors are included in a Markdown journal export.
 */
sealed interface JournalPersonaFilter {
    data object All : JournalPersonaFilter
    data object Self : JournalPersonaFilter
    data class Persona(val id: String) : JournalPersonaFilter
}

/**
 * Options for filtering a Markdown journal export.
 */
data class JournalExportOptions(
    val fromDate: LocalDate? = null,
    val toDate: LocalDate? = null,
    val personaFilter: JournalPersonaFilter = JournalPersonaFilter.All,
    val includeMediaLinks: Boolean = false,
    val threadRootId: MessageId? = null
)
