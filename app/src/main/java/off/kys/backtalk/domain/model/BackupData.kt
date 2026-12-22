package off.kys.backtalk.domain.model

import kotlinx.serialization.Serializable
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity

/**
 * Represents the structured data for a backup, containing messages, personas and preferences.
 *
 * @property version The version of the backup format.
 * @property messages List of all messages to be backed up.
 * @property preferences Map of key-value pairs representing user settings.
 * @property personas List of all local personas to be backed up.
 */
@Serializable
data class BackupData(
    val version: Int = 4,
    val messages: List<MessageEntity>,
    val preferences: Map<String, String>,
    val personas: List<PersonaEntity> = emptyList()
)
