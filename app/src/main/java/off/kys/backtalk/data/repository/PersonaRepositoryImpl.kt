package off.kys.backtalk.data.repository

import kotlinx.coroutines.flow.Flow
import off.kys.backtalk.data.local.dao.PersonasDao
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.repository.PersonaRepository

/**
 * Implementation of [PersonaRepository] backed by [PersonasDao].
 */
class PersonaRepositoryImpl(
    private val personasDao: PersonasDao
) : PersonaRepository {

    override fun getAllPersonas(): Flow<List<PersonaEntity>> = personasDao.getAllPersonas()

    override suspend fun upsertPersona(persona: PersonaEntity) =
        personasDao.insertPersona(persona)

    override suspend fun deletePersonaById(id: String) {
        personasDao.clearPersonaFromMessages(id)
        personasDao.deletePersonaById(id)
    }

    override suspend fun countMessagesForPersona(id: String): Int =
        personasDao.countMessagesForPersona(id)
}
