package off.kys.backtalk.presentation.screen.personas.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.PersonaEntity

/**
 * Circular avatar for a persona. A null persona represents the default self.
 */
@Composable
fun PersonaAvatar(
    persona: PersonaEntity?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val scheme = MaterialTheme.colorScheme
    val palette = listOf(
        scheme.primaryContainer to scheme.onPrimaryContainer,
        scheme.secondaryContainer to scheme.onSecondaryContainer,
        scheme.tertiaryContainer to scheme.onTertiaryContainer,
        scheme.errorContainer to scheme.onErrorContainer
    )
    val index = remember(persona?.id) {
        if (persona == null) 0 else (persona.id.hashCode() and 0x7fffffff) % palette.size
    }
    val (containerColor, contentColor) = palette[index]

    Surface(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (persona == null) {
                Icon(
                    painter = painterResource(R.drawable.round_person_24),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.22f),
                    tint = contentColor
                )
            } else {
                Text(
                    text = persona.name.firstOrNull()?.uppercase() ?: "?",
                    color = contentColor,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Returns the display name for a persona, falling back to the default "You" identity.
 */
@Composable
fun personaDisplayName(persona: PersonaEntity?): String =
    persona?.name ?: stringResource(R.string.threads_you)

/**
 * Returns the handle for a persona, falling back to the default "@you" identity.
 */
@Composable
fun personaDisplayHandle(persona: PersonaEntity?): String =
    persona?.let { "@${it.handle}" } ?: stringResource(R.string.threads_at_you)

/**
 * Horizontal persona switcher used by composers and the personas screen.
 */
@Composable
fun PersonaSelectorRow(
    personas: List<PersonaEntity>,
    selectedPersonaId: String?,
    onPersonaSelected: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "default") {
            FilterChip(
                selected = selectedPersonaId == null,
                onClick = { onPersonaSelected(null) },
                label = { Text(stringResource(R.string.threads_you)) },
                leadingIcon = {
                    PersonaAvatar(persona = null, size = 20.dp)
                }
            )
        }
        items(personas, key = { it.id }) { persona ->
            FilterChip(
                selected = selectedPersonaId == persona.id,
                onClick = { onPersonaSelected(persona.id) },
                label = {
                    Text(
                        text = persona.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    PersonaAvatar(persona = persona, size = 20.dp)
                }
            )
        }
    }
}

/**
 * Row displaying one persona with selection, edit and delete actions.
 */
@Composable
fun PersonaListItem(
    persona: PersonaEntity,
    isActive: Boolean,
    postCount: Int,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PersonaAvatar(persona = persona, size = 44.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = persona.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (isActive) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        painter = painterResource(R.drawable.round_check_24),
                        contentDescription = stringResource(R.string.personas_active),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = "@${persona.handle}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            if (persona.bio.isNotBlank()) {
                Text(
                    text = persona.bio,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.personas_posts_count, postCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                painter = painterResource(R.drawable.round_edit_24),
                contentDescription = stringResource(R.string.personas_edit)
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                painter = painterResource(R.drawable.round_delete_24),
                contentDescription = stringResource(R.string.common_delete),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

/**
 * Dialog used to create or edit a persona.
 */
@Composable
fun PersonaEditorDialog(
    persona: PersonaEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, handle: String, bio: String) -> Unit
) {
    var name by remember(persona?.id) { mutableStateOf(persona?.name.orEmpty()) }
    var handle by remember(persona?.id) { mutableStateOf(persona?.handle.orEmpty()) }
    var bio by remember(persona?.id) { mutableStateOf(persona?.bio.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (persona == null) R.string.personas_add else R.string.personas_edit
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.personas_name)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text(stringResource(R.string.personas_handle)) },
                    singleLine = true,
                    prefix = { Text("@") }
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text(stringResource(R.string.personas_bio)) },
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, handle, bio) },
                enabled = name.isNotBlank()
            ) {
                Text(stringResource(R.string.personas_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}

/**
 * Confirmation dialog shown before deleting a persona.
 */
@Composable
fun DeletePersonaDialog(
    persona: PersonaEntity,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.personas_delete_title)) },
        text = {
            Text(stringResource(R.string.personas_delete_message, persona.name))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.common_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
