package off.kys.backtalk.presentation.screen.threads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import off.kys.backtalk.R
import off.kys.backtalk.common.ThreadSort
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.personas.PersonaProfileScreen
import off.kys.backtalk.presentation.screen.personas.PersonasScreen
import off.kys.backtalk.presentation.screen.personas.components.PersonaAvatar
import off.kys.backtalk.presentation.screen.threads.components.CreatePostSheet
import off.kys.backtalk.presentation.screen.threads.components.ThreadItem
import off.kys.backtalk.presentation.state.threads.ThreadPersonaFilter
import off.kys.backtalk.presentation.viewmodel.ThreadsViewModel
import off.kys.backtalk.util.copyToClipboard
import off.kys.backtalk.util.shareText
import org.koin.compose.viewmodel.koinViewModel

/**
 * The single-user social feed: posts authored by personas, with threaded replies.
 */
class ThreadsScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val viewModel = koinViewModel<ThreadsViewModel>()
        val state by viewModel.uiState
        val highlightQuery = state.query.trim().takeIf { it.isNotEmpty() }

        var showCreatePost by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.threads_feed_title)) },
                    navigationIcon = {
                        HintTooltip(stringResource(R.string.common_back)) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_arrow_back_24),
                                    contentDescription = stringResource(R.string.common_back)
                                )
                            }
                        }
                    },
                    actions = {
                        HintTooltip(stringResource(R.string.personas_title)) {
                            IconButton(onClick = { navigator.push(PersonasScreen()) }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_person_24),
                                    contentDescription = stringResource(R.string.personas_title)
                                )
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showCreatePost = true },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.round_add_24),
                            contentDescription = null
                        )
                    },
                    text = { Text(stringResource(R.string.threads_new_post)) }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.threads_search_hint)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.round_search_24),
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_close_24),
                                    contentDescription = stringResource(R.string.threads_search_clear)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp)
                )

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "sort_newest") {
                        FilterChip(
                            selected = state.sort == ThreadSort.NEWEST,
                            onClick = { viewModel.setSort(ThreadSort.NEWEST) },
                            label = { Text(stringResource(R.string.threads_sort_newest)) }
                        )
                    }
                    item(key = "sort_popular") {
                        FilterChip(
                            selected = state.sort == ThreadSort.POPULAR,
                            onClick = { viewModel.setSort(ThreadSort.POPULAR) },
                            label = { Text(stringResource(R.string.threads_sort_popular)) }
                        )
                    }
                    item(key = "filter_all") {
                        FilterChip(
                            selected = state.personaFilter == ThreadPersonaFilter.All,
                            onClick = { viewModel.setPersonaFilter(ThreadPersonaFilter.All) },
                            label = { Text(stringResource(R.string.threads_filter_all)) }
                        )
                    }
                    item(key = "filter_self") {
                        FilterChip(
                            selected = state.personaFilter == ThreadPersonaFilter.Self,
                            onClick = { viewModel.setPersonaFilter(ThreadPersonaFilter.Self) },
                            label = { Text(stringResource(R.string.threads_you)) },
                            leadingIcon = { PersonaAvatar(persona = null, size = 20.dp) }
                        )
                    }
                    items(state.personas, key = { it.id }) { persona ->
                        FilterChip(
                            selected = state.personaFilter == ThreadPersonaFilter.Persona(persona.id),
                            onClick = {
                                viewModel.setPersonaFilter(ThreadPersonaFilter.Persona(persona.id))
                            },
                            label = {
                                Text(
                                    text = persona.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { PersonaAvatar(persona = persona, size = 20.dp) }
                        )
                    }
                }

                if (state.hashtags.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.hashtags, key = { "tag:$it" }) { tag ->
                            FilterChip(
                                selected = state.query.trim().equals("#$tag", ignoreCase = true),
                                onClick = { viewModel.selectHashtag(tag) },
                                label = { Text("#$tag", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (state.threads.isEmpty()) {
                    val isFiltering = state.query.isNotBlank() ||
                        state.personaFilter != ThreadPersonaFilter.All
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(
                                if (isFiltering) R.string.threads_no_results else R.string.threads_empty
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        items(state.threads, key = { it.root.id() }) { thread ->
                            ThreadItem(
                                thread = thread,
                                highlightQuery = highlightQuery,
                                persona = state.personas.firstOrNull {
                                    it.id == thread.root.personaId
                                },
                                quotedPersona = state.personas.firstOrNull {
                                    it.id == thread.repliedTo?.personaId
                                },
                                onClick = {
                                    navigator.push(ThreadDetailScreen(thread, highlightQuery))
                                },
                                onThreadCopy = { text ->
                                    context.copyToClipboard(text)
                                },
                                onThreadShare = { text ->
                                    context.shareText(text)
                                },
                                onQuoteClick = { message ->
                                    val subThread = viewModel.getSubThread(message)
                                    navigator.push(ThreadDetailScreen(subThread, highlightQuery))
                                },
                                getReplyCount = { message ->
                                    viewModel.getSubThread(message).size - 1
                                },
                                onPersonaClick = {
                                    navigator.push(PersonaProfileScreen(thread.root.personaId))
                                },
                                onMentionClick = { handle ->
                                    val target = state.personas.firstOrNull {
                                        it.handle.equals(handle, ignoreCase = true)
                                    }
                                    when {
                                        target != null -> navigator.push(
                                            PersonaProfileScreen(target.id)
                                        )
                                        handle.equals("you", ignoreCase = true) ->
                                            navigator.push(PersonaProfileScreen(null))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showCreatePost) {
            CreatePostSheet(
                personas = state.personas,
                selectedPersonaId = state.activePersonaId,
                onPersonaSelected = viewModel::selectPersona,
                onDismiss = { showCreatePost = false },
                onPost = { text, personaId ->
                    viewModel.createPost(text, personaId)
                    showCreatePost = false
                }
            )
        }
    }
}
