package off.kys.backtalk.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.repository.PersonaRepository
import off.kys.backtalk.presentation.state.personas.PersonasUiState
import java.util.UUID

/**
 * ViewModel for creating, editing, selecting and deleting personas.
 */
class PersonasViewModel(
    private val personaRepository: PersonaRepository,
    private val preferences: BacktalkPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(PersonasUiState())
    val uiState = _uiState.asStateFlow()

    init {
        observePersonas()
    }

    private fun observePersonas() {
        viewModelScope.launch {
            personaRepository.getAllPersonas().collect { personas ->
                val activeId = preferences.activePersonaId
                    ?.takeIf { id -> personas.any { it.id == id } }

                val counts = withContext(Dispatchers.IO) {
                    personas.associate { persona ->
                        persona.id to personaRepository.countMessagesForPersona(persona.id)
                    }
                }

                _uiState.update {
                    it.copy(
                        personas = personas.toPersistentList(),
                        activePersonaId = activeId,
                        postCounts = counts.toPersistentMap()
                    )
                }
            }
        }
    }

    /**
     * Sets the persona used as the default author for new posts and replies.
     */
    fun selectPersona(id: String?) {
        preferences.activePersonaId = id
        _uiState.update { it.copy(activePersonaId = id) }
    }

    /**
     * Creates a persona when [id] is null, otherwise updates the existing one.
     */
    fun savePersona(id: String?, name: String, handle: String, bio: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return

        val cleanHandle = handle.trim()
            .removePrefix("@")
            .ifBlank { cleanName.toHandle() }

        val now = System.currentTimeMillis()
        val persona = PersonaEntity(
            id = id ?: UUID.randomUUID().toString(),
            name = cleanName,
            handle = cleanHandle,
            bio = bio.trim(),
            createdAt = _uiState.value.personas
                .firstOrNull { it.id == id }
                ?.createdAt
                ?: now,
            updatedAt = now
        )

        val newActiveId = persona.id.takeIf {
            _uiState.value.personas.isEmpty() && preferences.activePersonaId == null
        }
        newActiveId?.let { preferences.activePersonaId = it }

        viewModelScope.launch {
            personaRepository.upsertPersona(persona)
            if (newActiveId != null) {
                _uiState.update { it.copy(activePersonaId = newActiveId) }
            }
        }
    }

    /**
     * Deletes a persona. Messages authored by it are kept and fall back to the default self.
     */
    fun deletePersona(id: String) {
        viewModelScope.launch {
            personaRepository.deletePersonaById(id)
            if (preferences.activePersonaId == id) {
                preferences.activePersonaId = null
            }
        }
    }
}

private fun String.toHandle(): String =
    lowercase()
        .replace(Regex("[^a-z0-9_]"), "_")
        .trim('_')
        .ifBlank { "persona" }
