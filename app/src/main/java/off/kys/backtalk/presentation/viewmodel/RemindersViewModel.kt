package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.domain.repository.PersonaRepository
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.presentation.state.reminders.RemindersUiState

/**
 * ViewModel for the reminders management screen.
 */
class RemindersViewModel(
    private val useCases: MessagesUseCases,
    private val personaRepository: PersonaRepository,
    private val preferences: BacktalkPreferences
) : ViewModel() {

    private val _state = MutableStateFlow(RemindersUiState())
    val state = _state.asStateFlow()

    init {
        loadReminders()
        loadPersonas()
    }

    private fun loadReminders() {
        _state.update { it.copy(isLoading = true) }
        useCases.getAllScheduledMessages()
            .onEach { reminders ->
                _state.update { it.copy(
                        reminders = reminders.sortedBy { r -> r.scheduledTimestamp }.toPersistentList(),
                        isLoading = false
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    private fun loadPersonas() {
        viewModelScope.launch {
            personaRepository.getAllPersonas().collect { personas ->
                val activeId = preferences.activePersonaId
                    ?.takeIf { id -> personas.any { it.id == id } }
                _state.update {
                    it.copy(
                        personas = personas.toPersistentList(),
                        activePersonaId = activeId
                    )
                }
            }
        }
    }

    /**
     * Sets the persona used for new reminders.
     */
    fun selectPersona(id: String?) {
        preferences.activePersonaId = id
        _state.update { it.copy(activePersonaId = id) }
    }

    /**
     * Schedules a new reminder that will be delivered at [scheduledTime] as [personaId].
     */
    fun addReminder(
        text: String,
        scheduledTime: Long,
        personaId: String?,
        repeatFrequency: ReminderRepeat? = null
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            useCases.scheduleMessage(
                text = trimmed,
                scheduledTime = scheduledTime,
                personaId = personaId,
                repeatFrequency = repeatFrequency
            )
        }
    }

    /**
     * Cancels a scheduled reminder.
     */
    fun cancelReminder(id: MessageId) {
        viewModelScope.launch {
            useCases.cancelScheduledMessage(id)
        }
    }
}
