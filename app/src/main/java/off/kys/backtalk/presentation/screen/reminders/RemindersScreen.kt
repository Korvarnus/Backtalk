package off.kys.backtalk.presentation.screen.reminders

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import off.kys.backtalk.R
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.data.local.entity.ScheduledMessageEntity
import off.kys.backtalk.domain.model.ReminderRepeat
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.messages.components.MessageSchedulingDialogs
import off.kys.backtalk.presentation.screen.personas.components.PersonaSelectorRow
import off.kys.backtalk.presentation.status.SchedulingStage
import off.kys.backtalk.presentation.viewmodel.RemindersViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Screen for managing (viewing and canceling) scheduled reminders.
 */
class RemindersScreen : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val viewModel = koinViewModel<RemindersViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val navigator = LocalNavigator.currentOrThrow
        val reminderToCancel = remember { mutableStateOf<ScheduledMessageEntity?>(null) }
        val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
        var showAddDialog by rememberSaveable { mutableStateOf(false) }
        var addText by rememberSaveable { mutableStateOf("") }
        var repeatIndex by rememberSaveable { mutableIntStateOf(-1) }
        val repeatFrequency = ReminderRepeat.entries.getOrNull(repeatIndex)
        var schedulingStage by remember { mutableStateOf(SchedulingStage.Hidden) }
        val datePickerState = rememberDatePickerState()
        val timePickerState = rememberTimePickerState()

        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.reminders_title)) },
                    navigationIcon = {
                        HintTooltip(stringResource(R.string.common_navigate_up)) {
                            IconButton(onClick = { navigator.pop() }) {
                                Icon(
                                    painter = painterResource(R.drawable.round_arrow_back_24),
                                    contentDescription = stringResource(R.string.common_back)
                                )
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.round_add_24),
                            contentDescription = null
                        )
                    },
                    text = { Text(stringResource(R.string.reminders_add)) }
                )
            }
        ) { padding ->
            AnimatedContent(
                targetState = state,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                transitionSpec = {
                    fadeIn(animationSpec = spring(stiffness = 380f)) togetherWith
                            fadeOut(animationSpec = spring(stiffness = 380f))
                },
                label = "reminders_state_transition"
            ) { targetState ->
                if (targetState.isLoading) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(strokeWidth = 3.dp)
                    }
                } else if (targetState.reminders.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_access_alarm_24),
                            contentDescription = null,
                            modifier = Modifier
                                .padding(bottom = 16.dp)
                                .size(48.dp),
                            tint = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = stringResource(R.string.reminders_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 8.dp,
                            bottom = 96.dp,
                            start = 16.dp,
                            end = 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = targetState.reminders,
                            key = { it.id.value }
                        ) { reminder ->
                            ReminderItem(
                                reminder = reminder,
                                onCancelClick = { reminderToCancel.value = reminder },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                title = { Text(stringResource(R.string.reminders_add)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PersonaSelectorRow(
                            personas = state.personas,
                            selectedPersonaId = state.activePersonaId,
                            onPersonaSelected = viewModel::selectPersona
                        )
                        OutlinedTextField(
                            value = addText,
                            onValueChange = { addText = it },
                            placeholder = { Text(stringResource(R.string.reminders_add_hint)) },
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.reminders_repeat_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = repeatFrequency == null,
                                onClick = { repeatIndex = -1 },
                                label = { Text(stringResource(R.string.reminders_repeat_none)) }
                            )
                            ReminderRepeat.entries.forEachIndexed { index, repeat ->
                                FilterChip(
                                    selected = repeatFrequency == repeat,
                                    onClick = { repeatIndex = index },
                                    label = { Text(stringResource(repeat.titleResId)) }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showAddDialog = false
                            schedulingStage = SchedulingStage.SelectingDate
                        },
                        enabled = addText.isNotBlank()
                    ) {
                        Text(stringResource(R.string.reminders_add_time))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDialog = false }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }

        MessageSchedulingDialogs(
            stage = if (showAddDialog) SchedulingStage.Hidden else schedulingStage,
            datePickerState = datePickerState,
            timePickerState = timePickerState,
            onStageChange = { stage ->
                schedulingStage = stage
                if (stage == SchedulingStage.Hidden && addText.isNotBlank()) {
                    showAddDialog = true
                }
            },
            onSchedule = { timestamp ->
                viewModel.addReminder(addText, timestamp, state.activePersonaId, repeatFrequency)
                addText = ""
                repeatIndex = -1
                showAddDialog = false
            }
        )

        reminderToCancel.value?.let { reminder ->
            AlertDialog(
                onDismissRequest = { reminderToCancel.value = null },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.round_warning_24),
                        contentDescription = null
                    )
                },
                title = { Text(stringResource(R.string.reminders_cancel_confirm_title)) },
                text = { Text(stringResource(R.string.reminders_cancel_confirm_msg)) },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.cancelReminder(reminder.id)
                            reminderToCancel.value = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text(text = stringResource(R.string.common_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { reminderToCancel.value = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }
    }

    @Composable
    private fun ReminderItem(
        reminder: ScheduledMessageEntity,
        onCancelClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        val dateFormatter = LocalDateFormatter.current
        val formattedDate = remember(dateFormatter, reminder.scheduledTimestamp) {
            dateFormatter.formatDateTime(reminder.scheduledTimestamp)
        }

        ListItem(
            modifier = modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large),
            colors = ListItemDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            tonalElevation = 1.dp,
            headlineContent = {
                Text(
                    text = reminder.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            supportingContent = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_calendar_today_24),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    reminder.repeatFrequency?.let { repeat ->
                        Text(
                            text = stringResource(
                                R.string.reminders_repeat_summary,
                                stringResource(repeat.titleResId)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            trailingContent = {
                IconButton(
                    onClick = onCancelClick,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.round_delete_24),
                        contentDescription = stringResource(R.string.common_cancel)
                    )
                }
            }
        )
    }
}