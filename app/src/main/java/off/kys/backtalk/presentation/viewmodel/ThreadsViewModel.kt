package off.kys.backtalk.presentation.viewmodel

import android.net.Uri
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.pow
import off.kys.backtalk.common.ThreadSort
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.JournalExportOptions
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.domain.model.buildThread
import off.kys.backtalk.domain.repository.PersonaRepository
import off.kys.backtalk.domain.use_case.ExportJournalMarkdown
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.presentation.state.threads.ThreadPersonaFilter
import off.kys.backtalk.presentation.state.threads.ThreadsUiState
import off.kys.backtalk.util.ComposeTextParser

/**
 * ViewModel for the single-user social feed: posts, personas and replies.
 */
class ThreadsViewModel(
    private val useCases: MessagesUseCases,
    private val personaRepository: PersonaRepository,
    private val preferences: BacktalkPreferences,
    private val exportJournal: ExportJournalMarkdown,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _uiState = mutableStateOf(ThreadsUiState())
    val uiState: State<ThreadsUiState> = _uiState

    private var allMessages: List<MessageEntity> = emptyList()

    init {
        restoreFilters()
        loadMessages()
        loadPersonas()
    }

    private fun restoreFilters() {
        _uiState.value = _uiState.value.copy(
            sort = preferences.threadsSort,
            personaFilter = decodePersonaFilter(preferences.threadsPersonaFilter),
            query = preferences.threadsQuery.orEmpty()
        )
    }

    private fun loadMessages() {
        viewModelScope.launch {
            useCases.getAllMessages().collectLatest { messages ->
                allMessages = messages
                val grouped = withContext(computeDispatcher) {
                    groupMessages(messages)
                }
                updateFeed { it.copy(allThreads = grouped.toPersistentList()) }
            }
        }
    }

    private fun loadPersonas() {
        viewModelScope.launch {
            personaRepository.getAllPersonas().collect { personas ->
                val activeId = preferences.activePersonaId
                    ?.takeIf { id -> personas.any { it.id == id } }
                val currentFilter = _uiState.value.personaFilter
                val validFilter = if (currentFilter is ThreadPersonaFilter.Persona &&
                    personas.none { it.id == currentFilter.id }
                ) ThreadPersonaFilter.All else currentFilter
                if (validFilter != currentFilter) {
                    preferences.threadsPersonaFilter = encodePersonaFilter(validFilter)
                }
                updateFeed {
                    it.copy(
                        personas = personas.toPersistentList(),
                        activePersonaId = activeId,
                        personaFilter = validFilter
                    )
                }
            }
        }
    }

    /**
     * Changes the ordering of the feed and remembers it.
     */
    fun setSort(sort: ThreadSort) {
        preferences.threadsSort = sort
        updateFeed { it.copy(sort = sort) }
    }

    /**
     * Changes the author filter of the feed and remembers it.
     */
    fun setPersonaFilter(filter: ThreadPersonaFilter) {
        preferences.threadsPersonaFilter = encodePersonaFilter(filter)
        updateFeed { it.copy(personaFilter = filter) }
    }

    /**
     * Changes the text or #tag search query of the feed and remembers it.
     */
    fun setQuery(query: String) {
        preferences.threadsQuery = query
        updateFeed { it.copy(query = query) }
    }

    /**
     * Filters the feed by [tag]. Tapping the active tag again clears the query.
     */
    fun selectHashtag(tag: String) {
        val tagQuery = "#$tag"
        val next = if (_uiState.value.query.trim().equals(tagQuery, ignoreCase = true)) "" else tagQuery
        setQuery(next)
    }

    private fun updateFeed(transform: (ThreadsUiState) -> ThreadsUiState) {
        _uiState.value = transform(_uiState.value)
        applyFilters()
    }

    private fun applyFilters() {
        val state = _uiState.value
        val query = state.query.trim()
        val filtered = state.allThreads.filter { thread ->
            matchesPersona(thread, state.personaFilter) &&
                matchesQuery(thread, query)
        }
        val now = System.currentTimeMillis()
        val sorted = when (state.sort) {
            ThreadSort.NEWEST -> filtered.sortedByDescending { it.root.timestamp }
            ThreadSort.POPULAR -> filtered.sortedWith(
                compareByDescending<Thread> { popularityScore(it, now) }
                    .thenByDescending { it.replies.size }
                    .thenByDescending { it.root.timestamp }
            )
        }
        val hashtags = state.allThreads
            .asSequence()
            .flatMap { sequenceOf(it.root) + it.replies.asSequence() }
            .flatMap { message ->
                ComposeTextParser.HASHTAG_REGEX
                    .findAll(message.editedText ?: message.text)
                    .map { match -> match.groupValues[1] }
            }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
            .toList()
        _uiState.value = state.copy(
            threads = sorted.toPersistentList(),
            hashtags = hashtags.toPersistentList()
        )
    }

    /**
     * Popularity score: reply count with exponential decay from the thread's last activity.
     * A reply doubles the score; each half-life (3 days) halves it again.
     */
    private fun popularityScore(thread: Thread, now: Long): Double {
        val lastActivity = maxOf(
            thread.root.timestamp,
            thread.replies.maxOfOrNull { it.timestamp } ?: thread.root.timestamp
        )
        val ageHours = (now - lastActivity).coerceAtLeast(0L) / HOUR_MILLIS
        val decay = 0.5.pow(ageHours / POPULAR_HALF_LIFE_HOURS)
        return (1 + thread.replies.size) * decay
    }

    private fun matchesPersona(thread: Thread, filter: ThreadPersonaFilter): Boolean =
        when (filter) {
            ThreadPersonaFilter.All -> true
            ThreadPersonaFilter.Self -> thread.root.personaId == null
            is ThreadPersonaFilter.Persona -> thread.root.personaId == filter.id
        }

    private fun matchesQuery(thread: Thread, query: String): Boolean {
        if (query.isEmpty()) return true
        fun MessageEntity.matches(): Boolean =
            (editedText ?: text).contains(query, ignoreCase = true)
        return thread.root.matches() || thread.replies.any { it.matches() }
    }

    private fun encodePersonaFilter(filter: ThreadPersonaFilter): String = when (filter) {
        ThreadPersonaFilter.All -> FILTER_ALL
        ThreadPersonaFilter.Self -> FILTER_SELF
        is ThreadPersonaFilter.Persona -> FILTER_PERSONA_PREFIX + filter.id
    }

    private fun decodePersonaFilter(value: String?): ThreadPersonaFilter {
        if (value == null || value == FILTER_ALL) return ThreadPersonaFilter.All
        if (value == FILTER_SELF) return ThreadPersonaFilter.Self
        if (value.startsWith(FILTER_PERSONA_PREFIX)) {
            val id = value.removePrefix(FILTER_PERSONA_PREFIX)
            if (id.isNotEmpty()) return ThreadPersonaFilter.Persona(id)
        }
        return ThreadPersonaFilter.All
    }

    /**
     * Sets the persona used as the default author for new posts and replies.
     */
    fun selectPersona(id: String?) {
        preferences.activePersonaId = id
        _uiState.value = _uiState.value.copy(activePersonaId = id)
    }

    /**
     * Publishes a new post to the feed.
     */
    fun createPost(text: String, personaId: String?) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            useCases.insertMessage(
                MessageEntity(
                    id = MessageId.generate(),
                    text = trimmed,
                    timestamp = System.currentTimeMillis(),
                    repliedToId = null,
                    personaId = personaId
                )
            )
        }
    }

    /**
     * Publishes a reply under [parentMessageId].
     */
    fun replyToThread(parentMessageId: MessageId, text: String, personaId: String?) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            useCases.insertMessage(
                MessageEntity(
                    id = MessageId.generate(),
                    text = trimmed,
                    timestamp = System.currentTimeMillis(),
                    repliedToId = parentMessageId,
                    personaId = personaId
                )
            )
        }
    }

    /**
     * Exports [thread] as Markdown to [uri], optionally including local media links.
     */
    suspend fun exportThread(
        uri: Uri,
        thread: Thread,
        includeMediaLinks: Boolean = false
    ): Result<Unit> = exportJournal(
        uri,
        JournalExportOptions(
            threadRootId = thread.root.id,
            includeMediaLinks = includeMediaLinks
        )
    )

    /**
     * Creates a focused thread starting from the given message, including all its descendants.
     */
    fun getSubThread(rootMessage: MessageEntity): Thread {
        val messageSource = allMessages.ifEmpty {
            uiState.value.allThreads.flatMap { listOf(it.root) + it.replies }
        }
        return buildThread(rootMessage, messageSource)
    }

    private fun groupMessages(messages: List<MessageEntity>): List<Thread> {
        if (messages.isEmpty()) return emptyList()

        val sorted = messages.sortedBy { it.timestamp }
        val messageMap = sorted.associateBy { it.id }
        val roots = sorted.filter { message ->
            message.repliedToId == null || messageMap[message.repliedToId] == null
        }

        return roots.map { root ->
            val replies = collectDescendants(root, sorted)
            Thread(
                root = root,
                replies = replies,
                repliedTo = root.repliedToId?.let { messageMap[it] }
            )
        }.reversed()
    }

    private fun collectDescendants(
        root: MessageEntity,
        messages: List<MessageEntity>
    ): List<MessageEntity> {
        val descendants = mutableListOf<MessageEntity>()
        val queue = mutableListOf(root.id)
        val visited = mutableSetOf(root.id)

        while (queue.isNotEmpty()) {
            val parentId = queue.removeAt(0)
            messages.filter { it.repliedToId == parentId }.forEach { child ->
                if (visited.add(child.id)) {
                    descendants.add(child)
                    queue.add(child.id)
                }
            }
        }

        return descendants.sortedBy { it.timestamp }
    }

    private companion object {
        const val HOUR_MILLIS = 3_600_000.0
        const val POPULAR_HALF_LIFE_HOURS = 72.0
        const val FILTER_ALL = "all"
        const val FILTER_SELF = "self"
        const val FILTER_PERSONA_PREFIX = "persona:"
    }
}
