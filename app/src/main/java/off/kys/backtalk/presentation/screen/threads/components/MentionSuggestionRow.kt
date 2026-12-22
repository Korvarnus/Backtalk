package off.kys.backtalk.presentation.screen.threads.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.presentation.screen.personas.components.PersonaAvatar
import off.kys.backtalk.util.MentionSuggestions

/**
 * Row of persona suggestions shown above a composer while an `@mention` is being typed.
 */
@Composable
fun MentionSuggestionRow(
    personas: List<PersonaEntity>,
    query: String,
    onSelect: (PersonaEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = remember(personas, query) {
        MentionSuggestions.suggest(personas, query)
    }
    if (suggestions.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(suggestions, key = { it.id }) { persona ->
            AssistChip(
                onClick = { onSelect(persona) },
                label = { Text("@${persona.handle}") },
                leadingIcon = { PersonaAvatar(persona = persona, size = 20.dp) }
            )
        }
    }
}
