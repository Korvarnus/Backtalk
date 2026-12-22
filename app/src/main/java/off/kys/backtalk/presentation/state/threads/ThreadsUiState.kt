package off.kys.backtalk.presentation.state.threads

import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import off.kys.backtalk.common.ThreadSort
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.model.Thread

/**
 * Author filter applied to the thread feed.
 */
sealed interface ThreadPersonaFilter {
    data object All : ThreadPersonaFilter
    data object Self : ThreadPersonaFilter
    data class Persona(val id: String) : ThreadPersonaFilter
}

/**
 * Data class representing the UI state of the threads screen.
 *
 * @property threads The visible feed after filtering and sorting.
 * @property allThreads The complete feed before filtering and sorting.
 * @property personas All local personas available for authoring.
 * @property activePersonaId The persona used as the default author, or null for the default self.
 * @property sort The ordering of the feed.
 * @property personaFilter The author filter of the feed.
 * @property query The text or #tag search query.
 * @property hashtags Distinct hashtags present in the feed, without the leading `#`.
 */
data class ThreadsUiState(
    val threads: PersistentList<Thread> = persistentListOf(),
    val allThreads: PersistentList<Thread> = persistentListOf(),
    val personas: PersistentList<PersonaEntity> = persistentListOf(),
    val activePersonaId: String? = null,
    val sort: ThreadSort = ThreadSort.NEWEST,
    val personaFilter: ThreadPersonaFilter = ThreadPersonaFilter.All,
    val query: String = "",
    val hashtags: PersistentList<String> = persistentListOf()
)
