package off.kys.backtalk.presentation.state.reminders

import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity

/**
 * UI state for the reminders management screen.
 *
 * @property reminders Scheduled reminders ordered by delivery time.
 * @property isLoading Whether the reminders are still loading.
 * @property personas All local personas available for authoring.
 * @property activePersonaId The persona used for new reminders, or null for the default self.
 */
data class RemindersUiState(
    val reminders: PersistentList<ScheduledMessageEntity> = persistentListOf(),
    val isLoading: Boolean = false,
    val personas: PersistentList<PersonaEntity> = persistentListOf(),
    val activePersonaId: String? = null
)
