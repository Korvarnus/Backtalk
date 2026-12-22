package off.kys.backtalk.presentation.screen.threads.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.presentation.screen.messages.components.SmartText
import off.kys.backtalk.presentation.screen.personas.components.PersonaAvatar
import off.kys.backtalk.presentation.screen.personas.components.personaDisplayHandle
import off.kys.backtalk.presentation.screen.personas.components.personaDisplayName
import off.kys.backtalk.util.emptyString

@Composable
fun ThreadDetailContent(
    modifier: Modifier,
    thread: Thread,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    },
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onReplyClick: (MessageEntity) -> Unit,
    onReplyTo: (MessageEntity) -> Unit = {},
    getReplyCount: (MessageEntity) -> Int,
    getPersona: (MessageEntity) -> PersonaEntity? = { null },
    highlightQuery: String? = null,
    onMentionClick: (String) -> Unit = {}
) {
    val allMessages = remember(thread) { listOf(thread.root) + thread.replies }
    val messageMap = remember(allMessages) { allMessages.associateBy { it.id } }

    LazyColumn(
        modifier = modifier,
        state = listState
    ) {
        itemsIndexed(
            items = allMessages,
            key = { _, message -> message.id() }
        ) { index, message ->
            val persona = getPersona(message)
            if (index == 0) {
                MainThreadItem(
                    message = message,
                    persona = persona,
                    repliesCount = allMessages.size - 1,
                    onCopy = onCopy,
                    onShare = onShare,
                    repliedTo = thread.repliedTo,
                    onQuoteClick = onReplyClick,
                    onReplyTo = { onReplyTo(message) },
                    getReplyCount = getReplyCount,
                    getPersona = getPersona,
                    highlightQuery = highlightQuery,
                    onMentionClick = onMentionClick
                )
            } else {
                val parent = message.repliedToId
                    ?.takeIf { it != thread.root.id }
                    ?.let { messageMap[it] }
                ThreadMessageItem(
                    message = message,
                    persona = persona,
                    parentMessage = parent,
                    parentPersona = parent?.let { getPersona(it) },
                    parentReplyCount = parent?.let { getReplyCount(it) } ?: 0,
                    showConnectionLine = index < allMessages.lastIndex,
                    onCopy = onCopy,
                    onShare = onShare,
                    replyCount = getReplyCount(message),
                    onQuoteClick = onReplyClick,
                    onReplyTo = { onReplyTo(message) },
                    highlightQuery = highlightQuery,
                    onMentionClick = onMentionClick
                )
            }
        }
    }
}

@Composable
private fun MainThreadItem(
    message: MessageEntity,
    persona: PersonaEntity?,
    repliesCount: Int,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onQuoteClick: (MessageEntity) -> Unit,
    onReplyTo: () -> Unit,
    getReplyCount: (MessageEntity) -> Int,
    repliedTo: MessageEntity? = null,
    getPersona: (MessageEntity) -> PersonaEntity? = { null },
    highlightQuery: String? = null,
    onMentionClick: (String) -> Unit = {}
) {
    val dateFormatter = LocalDateFormatter.current
    val textToCopyOrShare = message.editedText ?: message.text
    val shouldShowText = shouldShowThreadText(message, textToCopyOrShare)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonaAvatar(persona = persona, size = 48.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = personaDisplayName(persona),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = personaDisplayHandle(persona),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (shouldShowText) {
            SmartText(
                text = textToCopyOrShare,
                style = MaterialTheme.typography.headlineSmall,
                lineHeight = MaterialTheme.typography.headlineSmall.lineHeight,
                highlightQuery = highlightQuery,
                onMentionClicked = onMentionClick
            )
        }

        ThreadMediaContent(message = message)

        repliedTo?.let {
            QuotedMessage(
                message = it,
                persona = getPersona(it),
                modifier = Modifier.padding(top = 16.dp),
                replyCount = getReplyCount(it),
                highlightQuery = highlightQuery,
                onClick = { onQuoteClick(it) },
                onMentionClick = onMentionClick
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = dateFormatter.formatDateTime(message.timestamp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            ActionIcon(
                R.drawable.round_chat_bubble_outline_24,
                stringResource(R.string.threads_replies_count, repliesCount),
                onClick = onReplyTo
            )
            ActionIcon(
                iconRes = R.drawable.round_content_copy_24,
                count = stringResource(R.string.common_copy)
            ) {
                onCopy(textToCopyOrShare)
            }
            ActionIcon(
                iconRes = R.drawable.round_share_24,
                count = stringResource(R.string.common_share)
            ) {
                onShare(textToCopyOrShare)
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(top = 16.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun ThreadMessageItem(
    message: MessageEntity,
    persona: PersonaEntity?,
    parentMessage: MessageEntity?,
    parentPersona: PersonaEntity?,
    parentReplyCount: Int,
    showConnectionLine: Boolean,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    replyCount: Int,
    onQuoteClick: (MessageEntity) -> Unit,
    onReplyTo: () -> Unit,
    highlightQuery: String? = null,
    onMentionClick: (String) -> Unit = {}
) {
    val dateFormatter = LocalDateFormatter.current
    val textToCopyOrShare = message.editedText ?: message.text
    val shouldShowText = shouldShowThreadText(message, textToCopyOrShare)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(IntrinsicSize.Min)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxHeight()
        ) {
            PersonaAvatar(persona = persona, size = 36.dp)
            if (showConnectionLine) {
                VerticalDivider(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(2.dp)
                        .padding(vertical = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = personaDisplayName(persona),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        R.string.threads_handle_timestamp,
                        personaDisplayHandle(persona),
                        dateFormatter.formatMessageTime(message.timestamp)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            if (shouldShowText) {
                SmartText(
                    text = textToCopyOrShare,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    highlightQuery = highlightQuery,
                    onMentionClicked = onMentionClick
                )
            }

            ThreadMediaContent(message = message)

            parentMessage?.let {
                QuotedMessage(
                    message = it,
                    persona = parentPersona,
                    modifier = Modifier.padding(top = 8.dp),
                    replyCount = parentReplyCount,
                    highlightQuery = highlightQuery,
                    onClick = { onQuoteClick(it) },
                    onMentionClick = onMentionClick
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ActionIcon(
                    iconRes = R.drawable.round_chat_bubble_outline_24,
                    count = stringResource(R.string.threads_replies_count, replyCount),
                    onClick = onReplyTo
                )
                ActionIcon(
                    iconRes = R.drawable.round_content_copy_24,
                    count = emptyString()
                ) {
                    onCopy(textToCopyOrShare)
                }
                ActionIcon(
                    iconRes = R.drawable.round_share_24,
                    count = emptyString()
                ) {
                    onShare(textToCopyOrShare)
                }
            }
        }
    }
}
