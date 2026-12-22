package off.kys.backtalk.presentation.screen.threads.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.presentation.screen.personas.components.PersonaSelectorRow
import off.kys.backtalk.presentation.screen.personas.components.personaDisplayName
import off.kys.backtalk.util.MentionSuggestions

/**
 * Bottom composer used to write a reply inside a thread.
 */
@Composable
fun ThreadReplyComposer(
    personas: List<PersonaEntity>,
    selectedPersonaId: String?,
    onPersonaSelected: (String?) -> Unit,
    onSend: (text: String, personaId: String?) -> Unit,
    modifier: Modifier = Modifier,
    replyTarget: MessageEntity? = null,
    replyTargetPersona: PersonaEntity? = null,
    onCancelReply: () -> Unit = {}
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            replyTarget?.let { target ->
                val targetText = target.editedText ?: target.text
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.threads_replying_to,
                            personaDisplayName(replyTargetPersona)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (targetText.isNotBlank()) {
                        Text(
                            text = targetText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    IconButton(onClick = onCancelReply) {
                        Icon(
                            painter = painterResource(R.drawable.round_close_24),
                            contentDescription = stringResource(R.string.threads_cancel_reply),
                            modifier = Modifier.width(18.dp)
                        )
                    }
                }
            }

            PersonaSelectorRow(
                personas = personas,
                selectedPersonaId = selectedPersonaId,
                onPersonaSelected = onPersonaSelected
            )

            val mentionQuery = MentionSuggestions.activeMentionQuery(text.text, text.selection.start)
            if (mentionQuery != null) {
                MentionSuggestionRow(
                    personas = personas,
                    query = mentionQuery,
                    onSelect = { persona ->
                        val edit = MentionSuggestions.insertMention(
                            text.text,
                            text.selection.start,
                            persona.handle
                        )
                        text = TextFieldValue(
                            text = edit.text,
                            selection = TextRange(edit.cursor)
                        )
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.threads_reply_hint)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        onSend(text.text, selectedPersonaId)
                        text = TextFieldValue("")
                    },
                    enabled = text.text.isNotBlank()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_send_24),
                        contentDescription = stringResource(R.string.threads_reply_action),
                        tint = if (text.text.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}
