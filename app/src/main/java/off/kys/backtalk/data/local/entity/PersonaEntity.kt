package off.kys.backtalk.data.local.entity

import androidx.annotation.Keep
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Represents an identity that can author posts and replies.
 *
 * A persona is a local-only "account" the user can switch between, which is what
 * makes the single-user feed feel like a small social network.
 *
 * @property id The unique identifier of the persona.
 * @property name The display name of the persona.
 * @property handle The unique handle of the persona, without the leading `@`.
 * @property bio A short description of the persona.
 * @property createdAt The time the persona was created, in milliseconds.
 * @property updatedAt The time the persona was last changed, in milliseconds. Used to resolve sync conflicts.
 */
@Keep
@Serializable
@Entity(tableName = "personas")
data class PersonaEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val handle: String,
    val bio: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
) : java.io.Serializable
