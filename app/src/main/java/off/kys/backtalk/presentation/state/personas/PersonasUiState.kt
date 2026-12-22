package off.kys.backtalk.presentation.state.personas

import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import off.kys.backtalk.data.local.entity.PersonaEntity

/**
 * UI state for the persona management screen.
 *
 * @property personas All local personas.
 * @property activePersonaId The persona used for new posts and replies.
 * @property postCounts Number of messages authored by each persona, keyed by persona ID.
 */
data class PersonasUiState(
    val personas: PersistentList<PersonaEntity> = persistentListOf(),
    val activePersonaId: String? = null,
    val postCounts: PersistentMap<String, Int> = persistentMapOf()
)
