package off.kys.backtalk.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import off.kys.backtalk.data.local.entity.PersonaEntity

/**
 * Data Access Object for the personas table.
 */
@Dao
interface PersonasDao {

    /**
     * Returns all personas ordered by creation time.
     */
    @Query("SELECT * FROM personas ORDER BY createdAt ASC")
    fun getAllPersonas(): Flow<List<PersonaEntity>>

    /**
     * Inserts or replaces a persona.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPersona(persona: PersonaEntity)

    /**
     * Deletes a persona by its unique identifier.
     */
    @Query("DELETE FROM personas WHERE id = :id")
    suspend fun deletePersonaById(id: String)

    /**
     * Clears the author of all messages written by the given persona.
     */
    @Query("UPDATE messages SET personaId = NULL WHERE personaId = :personaId")
    suspend fun clearPersonaFromMessages(personaId: String)

    /**
     * Counts how many messages are authored by the given persona.
     */
    @Query("SELECT COUNT(*) FROM messages WHERE personaId = :personaId")
    suspend fun countMessagesForPersona(personaId: String): Int
}
