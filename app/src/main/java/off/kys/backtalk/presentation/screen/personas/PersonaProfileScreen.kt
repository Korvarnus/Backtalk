package off.kys.backtalk.presentation.screen.personas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import off.kys.backtalk.R
import off.kys.backtalk.common.lock.LocalDateFormatter
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.presentation.components.HintTooltip
import off.kys.backtalk.presentation.screen.messages.components.SmartText
import off.kys.backtalk.presentation.screen.personas.components.PersonaAvatar
import off.kys.backtalk.presentation.screen.personas.components.personaDisplayHandle
import off.kys.backtalk.presentation.screen.personas.components.personaDisplayName
import off.kys.backtalk.presentation.screen.statistics.components.StatCard
import off.kys.backtalk.presentation.screen.threads.ThreadDetailScreen
import off.kys.backtalk.presentation.screen.threads.components.QuotedMessage
import off.kys.backtalk.presentation.screen.threads.components.ThreadItem
import off.kys.backtalk.presentation.viewmodel.ThreadsViewModel
import off.kys.backtalk.util.copyToClipboard
import off.kys.backtalk.util.shareText
import androidx.compose.ui.platform.LocalContext
import org.koin.compose.viewmodel.koinViewModel

/**
 * Profile page for one persona: bio, summary stats, posts, and replies.
 *
 * A null [personaId] represents the default "You" identity.
 */
class PersonaProfileScreen(private val personaId: String?) : Screen {

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val viewModel = koinViewModel<ThreadsViewModel>()
        val state by viewModel.uiState

        val persona = state.personas.firstOrNull { it.id == personaId }
        val threadsByRootId = remember(state.allThreads) {
            state.allThreads.associateBy { it.root.id }
        }
        val allMessages = remember(state.allThreads) {
            state.allThreads.flatMap { listOf(it.root) + it.replies }
        }
        val authored = remember(allMessages, personaId) {
            allMessages
                .filter { it.personaId == personaId }
                .sortedByDescending { it.timestamp }
        }
        val posts = remember(authored) { authored.filter { it.repliedToId == null } }
        val replies = remember(authored) { authored.filter { it.repliedToId != null } }

        fun openMessage(message: MessageEntity) {
            navigator.push(ThreadDetailScreen(viewModel.getSubThread(message)))
        }

        fun openMention(handle: String) {
            val target = state.personas.firstOrNull {
                it.handle.equals(handle, ignoreCase = true)
            }
            when {
                target != null -> navigator.push(PersonaProfileScreen(target.id))
                handle.equals("you", ignoreCase = true) ->
                    navigator.push(PersonaProfileScreen(null))
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = personaDisplayName(persona),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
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
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                item {
                    ProfileHeader(
                        persona = persona,
                        postsCount = posts.size,
                        repliesCount = replies.size
                    )
                }

                if (authored.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.persona_profile_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 32.dp)
                        )
                    }
                }

                if (posts.isNotEmpty()) {
                    item {
                        SectionHeader(stringResource(R.string.persona_profile_posts_section))
                    }
                    items(posts, key = { "post-${it.id()}" }) { post ->
                        val thread = threadsByRootId[post.id] ?: Thread(root = post, replies = emptyList())
                        ThreadItem(
                            thread = thread,
                            persona = persona,
                            onClick = { openMessage(post) },
                            onThreadCopy = { context.copyToClipboard(it) },
                            onThreadShare = { context.shareText(it) },
                            onQuoteClick = { message -> openMessage(message) },
                            getReplyCount = { message -> viewModel.getSubThread(message).size - 1 },
                            onMentionClick = ::openMention
                        )
                    }
                }

                if (replies.isNotEmpty()) {
                    item {
                        SectionHeader(stringResource(R.string.persona_profile_replies_section))
                    }
                    items(replies, key = { "reply-${it.id()}" }) { reply ->
                        val parent = reply.repliedToId?.let { id ->
                            allMessages.firstOrNull { it.id == id }
                        }
                        ReplyCard(
                            message = reply,
                            persona = persona,
                            parent = parent,
                            parentPersona = parent?.let { parentMessage ->
                                state.personas.firstOrNull { it.id == parentMessage.personaId }
                            },
                            replyCount = viewModel.getSubThread(reply).size - 1,
                            onClick = { openMessage(reply) },
                            onParentClick = parent?.let { { openMessage(it) } },
                            onMentionClick = ::openMention
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(
    persona: PersonaEntity?,
    postsCount: Int,
    repliesCount: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonaAvatar(persona = persona, size = 64.dp)
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = personaDisplayName(persona),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = personaDisplayHandle(persona),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                if (!persona?.bio.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = persona?.bio.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                label = stringResource(R.string.persona_profile_posts_section),
                value = postsCount.toString(),
                icon = painterResource(R.drawable.round_chat_bubble_outline_24),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = stringResource(R.string.persona_profile_replies_section),
                value = repliesCount.toString(),
                icon = painterResource(R.drawable.round_reply_24),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = stringResource(R.string.persona_profile_total),
                value = (postsCount + repliesCount).toString(),
                icon = painterResource(R.drawable.round_insert_chart_outlined_24),
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun ReplyCard(
    message: MessageEntity,
    persona: PersonaEntity?,
    parent: MessageEntity?,
    parentPersona: PersonaEntity?,
    replyCount: Int,
    onClick: () -> Unit,
    onParentClick: (() -> Unit)?,
    onMentionClick: (String) -> Unit = {}
) {
    val dateFormatter = LocalDateFormatter.current
    val text = message.editedText ?: message.text

    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.4f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = CardDefaults.outlinedCardBorder(enabled = true).copy(width = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonaAvatar(persona = persona, size = 28.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = personaDisplayName(persona),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = dateFormatter.formatDate(message.timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            SmartText(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                onMentionClicked = onMentionClick
            )

            if (parent != null) {
                QuotedMessage(
                    message = parent,
                    persona = parentPersona,
                    modifier = Modifier.padding(top = 8.dp),
                    replyCount = replyCount,
                    onClick = onParentClick,
                    onMentionClick = onMentionClick
                )
            }
        }
    }
}
