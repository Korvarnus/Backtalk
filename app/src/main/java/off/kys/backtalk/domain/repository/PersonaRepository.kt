package off.kys.backtalk.domain.repository

import kotlinx.coroutines.flow.Flow
import off.kys.backtalk.data.local.entity.PersonaEntity

/**
 * Repository for managing local [PersonaEntity] identities.
 */
interface PersonaRepository {

    /**
     * Returns a [Flow] of all personas ordered by creation time.
     */
    fun getAllPersonas(): Flow<List<PersonaEntity>>

    /**
     * Inserts or updates a persona.
     */
    suspend fun upsertPersona(persona: PersonaEntity)

    /**
     * Deletes the persona with the given [id].
     */
    suspend fun deletePersonaById(id: String)

    /**
     * Counts messages authored by the given persona.
     */
    suspend fun countMessagesForPersona(id: String): Int
}
