package off.kys.backtalk.presentation.screen.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import kotlinx.coroutines.launch
import off.kys.backtalk.R
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.calendar.components.JournalCalendarContent
import off.kys.backtalk.presentation.screen.threads.ThreadDetailScreen
import off.kys.backtalk.presentation.viewmodel.JournalCalendarViewModel
import off.kys.backtalk.util.DateFormatter
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

class JournalCalendarScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val viewModel = koinViewModel<JournalCalendarViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val dateFormatter = koinInject<DateFormatter>()
        val openThread: (MessageId) -> Unit = { messageId ->
            scope.launch {
                viewModel.getThreadForMessage(messageId)?.let { thread ->
                    navigator.push(ThreadDetailScreen(thread))
                }
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.journal_calendar_title)) },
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
                        HintTooltip(stringResource(R.string.journal_calendar_today)) {
                            IconButton(onClick = viewModel::goToToday) {
                                Icon(
                                    painter = painterResource(R.drawable.round_calendar_today_24),
                                    contentDescription = stringResource(R.string.journal_calendar_today)
                                )
                            }
                        }
                    }
                )
            }
        ) { padding ->
            if (state.isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                }
            } else {
                JournalCalendarContent(
                    state = state,
                    formatTime = dateFormatter::formatMessageTime,
                    onPreviousMonth = viewModel::showPreviousMonth,
                    onNextMonth = viewModel::showNextMonth,
                    onDateClick = viewModel::selectDate,
                    onEntryClick = { entry -> openThread(entry.messageId) },
                    onOnThisDayClick = openThread,
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}
