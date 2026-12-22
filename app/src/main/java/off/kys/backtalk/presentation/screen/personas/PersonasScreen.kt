package off.kys.backtalk.presentation.screen.personas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.personas.components.DeletePersonaDialog
import off.kys.backtalk.presentation.screen.personas.components.PersonaEditorDialog
import off.kys.backtalk.presentation.screen.personas.components.PersonaListItem
import off.kys.backtalk.presentation.viewmodel.PersonasViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Manages the local personas that can author posts and replies.
 */
class PersonasScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val viewModel = koinViewModel<PersonasViewModel>()
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        var editorPersona by remember { mutableStateOf<PersonaEntity?>(null) }
        var showEditor by remember { mutableStateOf(false) }
        var personaToDelete by remember { mutableStateOf<PersonaEntity?>(null) }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.personas_title)) },
                    navigationIcon = {
                        HintTooltip(stringResource(R.string.common_back)) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_arrow_back_24),
                                    contentDescription = stringResource(R.string.common_back)
                                )
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        editorPersona = null
                        showEditor = true
                    },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.round_add_24),
                            contentDescription = null
                        )
                    },
                    text = { Text(stringResource(R.string.personas_add)) }
                )
            }
        ) { padding ->
            if (state.personas.isEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.personas_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(state.personas, key = { it.id }) { persona ->
                        PersonaListItem(
                            persona = persona,
                            isActive = persona.id == state.activePersonaId,
                            postCount = state.postCounts[persona.id] ?: 0,
                            onSelect = { viewModel.selectPersona(persona.id) },
                            onEdit = {
                                editorPersona = persona
                                showEditor = true
                            },
                            onDelete = { personaToDelete = persona }
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }

        if (showEditor) {
            PersonaEditorDialog(
                persona = editorPersona,
                onDismiss = { showEditor = false },
                onSave = { name, handle, bio ->
                    viewModel.savePersona(editorPersona?.id, name, handle, bio)
                    showEditor = false
                }
            )
        }

        personaToDelete?.let { persona ->
            DeletePersonaDialog(
                persona = persona,
                onDismiss = { personaToDelete = null },
                onConfirm = {
                    viewModel.deletePersona(persona.id)
                    personaToDelete = null
                }
            )
        }
    }
}
