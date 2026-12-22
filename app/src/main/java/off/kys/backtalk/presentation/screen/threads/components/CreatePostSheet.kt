package off.kys.backtalk.presentation.screen.threads.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.presentation.screen.personas.components.PersonaSelectorRow
import off.kys.backtalk.util.MentionSuggestions

/**
 * Bottom sheet used to publish a new post as the selected persona.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostSheet(
    personas: List<PersonaEntity>,
    selectedPersonaId: String?,
    onPersonaSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
    onPost: (text: String, personaId: String?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf(TextFieldValue("")) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.threads_new_post),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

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
                            selection = androidx.compose.ui.text.TextRange(edit.cursor)
                        )
                    }
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.threads_post_hint)) },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(16.dp)
            )

            Button(
                onClick = {
                    onPost(text.text, selectedPersonaId)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = text.text.isNotBlank()
            ) {
                Text(stringResource(R.string.threads_post_action))
            }
        }
    }
}
