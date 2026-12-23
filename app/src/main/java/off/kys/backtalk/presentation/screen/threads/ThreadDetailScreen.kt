package off.kys.backtalk.presentation.screen.threads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import kotlinx.coroutines.launch
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.components.status_scaffold.LocalStatusController
import off.kys.backtalk.presentation.components.status_scaffold.StatusMessage
import off.kys.backtalk.presentation.components.status_scaffold.error
import off.kys.backtalk.presentation.components.status_scaffold.info
import off.kys.backtalk.presentation.screen.personas.PersonaProfileScreen
import off.kys.backtalk.presentation.screen.threads.components.ThreadDetailContent
import off.kys.backtalk.presentation.screen.threads.components.ThreadExportDialog
import off.kys.backtalk.presentation.screen.threads.components.ThreadReplyComposer
import off.kys.backtalk.presentation.viewmodel.ThreadsViewModel
import off.kys.backtalk.util.AudioPlayer
import off.kys.backtalk.util.copyToClipboard
import off.kys.backtalk.util.shareText
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

class ThreadDetailScreen(
    val thread: Thread,
    val highlightQuery: String? = null
) : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val viewModel = koinViewModel<ThreadsViewModel>()
        val audioPlayer = koinInject<AudioPlayer>()
        val statusController = LocalStatusController.current
        val scope = rememberCoroutineScope()
        val state by viewModel.uiState
        val listState = rememberLazyListState()
        var scrollToLatestReply by remember { mutableStateOf(false) }
        var replyTarget by remember { mutableStateOf<MessageEntity?>(null) }
        var showExportDialog by rememberSaveable { mutableStateOf(false) }
        var includeMediaLinksInExport by rememberSaveable { mutableStateOf(false) }

        // Rebuild the thread from the latest messages so new replies appear immediately.
        val liveThread = remember(state.allThreads, thread.root.id) {
            val latestRoot = state.allThreads
                .asSequence()
                .flatMap { sequenceOf(it.root) + it.replies.asSequence() }
                .firstOrNull { it.id == thread.root.id }
                ?: thread.root
            viewModel.getSubThread(latestRoot)
        }

        val exportThreadLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/markdown")
        ) { uri ->
            uri?.let { selectedUri ->
                scope.launch {
                    viewModel.exportThread(selectedUri, liveThread, includeMediaLinksInExport)
                        .onSuccess {
                            statusController.info(StatusMessage.Res(R.string.journal_export_thread_success))
                        }
                        .onFailure { error ->
                            statusController.error(
                                error.message?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.journal_export_failed)
                            )
                        }
                }
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                audioPlayer.stop()
            }
        }

        LaunchedEffect(liveThread.size) {
            if (scrollToLatestReply && liveThread.size > 1) {
                listState.animateScrollToItem(liveThread.size - 1)
                scrollToLatestReply = false
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.threads_title)) },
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
                        HintTooltip(stringResource(R.string.journal_export_thread_action)) {
                            IconButton(onClick = { showExportDialog = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_file_download_24),
                                    contentDescription = stringResource(R.string.journal_export_thread_action)
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                ThreadReplyComposer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding(),
                    personas = state.personas,
                    selectedPersonaId = state.activePersonaId,
                    onPersonaSelected = viewModel::selectPersona,
                    replyTarget = replyTarget,
                    replyTargetPersona = replyTarget?.let { target ->
                        state.personas.firstOrNull { it.id == target.personaId }
                    },
                    onCancelReply = { replyTarget = null },
                    onSend = { text, personaId ->
                        viewModel.replyToThread(
                            replyTarget?.id ?: liveThread.root.id,
                            text,
                            personaId
                        )
                        replyTarget = null
                        scrollToLatestReply = true
                    }
                )
            }
        ) { padding ->
            ThreadDetailContent(
                modifier = Modifier.padding(padding).fillMaxSize(),
                thread = liveThread,
                listState = listState,
                onCopy = { text ->
                    context.copyToClipboard(text)
                },
                onShare = { text ->
                    context.shareText(text)
                },
                onReplyClick = { message ->
                    val subThread = viewModel.getSubThread(message)
                    navigator.push(ThreadDetailScreen(subThread, highlightQuery))
                },
                onReplyTo = { message ->
                    replyTarget = message
                },
                getReplyCount = { message ->
                    viewModel.getSubThread(message).size - 1
                },
                getPersona = { message ->
                    state.personas.firstOrNull { it.id == message.personaId }
                },
                highlightQuery = highlightQuery,
                onMentionClick = { handle ->
                    val target = state.personas.firstOrNull {
                        it.handle.equals(handle, ignoreCase = true)
                    }
                    when {
                        target != null -> navigator.push(PersonaProfileScreen(target.id))
                        handle.equals("you", ignoreCase = true) ->
                            navigator.push(PersonaProfileScreen(null))
                    }
                }
            )
        }

        if (showExportDialog) {
            ThreadExportDialog(
                includeMediaLinks = includeMediaLinksInExport,
                onIncludeMediaLinksChange = { includeMediaLinksInExport = it },
                onDismiss = { showExportDialog = false },
                onConfirm = {
                    showExportDialog = false
                    exportThreadLauncher.launch(
                        "backtalk_thread_${liveThread.root.id.value}_${System.currentTimeMillis()}.md"
                    )
                }
            )
        }
    }
}
