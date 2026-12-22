package off.kys.backtalk.presentation.viewmodel

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.data.local.entity.MessageEntity
import off.kys.backtalk.domain.model.MessageId
import off.kys.backtalk.domain.model.Thread
import off.kys.backtalk.domain.model.buildThread
import off.kys.backtalk.domain.repository.PersonaRepository
import off.kys.backtalk.domain.use_case_bundle.MessagesUseCases
import off.kys.backtalk.presentation.state.threads.ThreadPersonaFilter
import off.kys.backtalk.presentation.state.threads.ThreadSort
import off.kys.backtalk.presentation.state.threads.ThreadsUiState

/**
 * ViewModel for the single-user social feed: posts, personas and replies.
 */
class ThreadsViewModel(
    private val useCases: MessagesUseCases,
    private val personaRepository: PersonaRepository,
    private val preferences: BacktalkPreferences
) : ViewModel() {

    private val _uiState = mutableStateOf(ThreadsUiState())
    val uiState: State<ThreadsUiState> = _uiState

    private var allMessages: List<MessageEntity> = emptyList()
    private var allThreads: List<Thread> = emptyList()

    init {
        loadMessages()
        loadPersonas()
    }

    private fun loadMessages() {
        viewModelScope.launch {
            useCases.getAllMessages().collectLatest { messages ->
                allMessages = messages
                allThreads = withContext(Dispatchers.Default) {
                    groupMessages(messages)
                }
                applyFilters()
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
                _uiState.value = _uiState.value.copy(
                    personas = personas.toPersistentList(),
                    activePersonaId = activeId,
                    personaFilter = validFilter
                )
                applyFilters()
            }
        }
    }

    /**
     * Changes the ordering of the feed.
     */
    fun setSort(sort: ThreadSort) {
        _uiState.value = _uiState.value.copy(sort = sort)
        applyFilters()
    }

    /**
     * Changes the author filter of the feed.
     */
    fun setPersonaFilter(filter: ThreadPersonaFilter) {
        _uiState.value = _uiState.value.copy(personaFilter = filter)
        applyFilters()
    }

    /**
     * Changes the text or #tag search query of the feed.
     */
    fun setQuery(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
        applyFilters()
    }

    private fun applyFilters() {
        val state = _uiState.value
        val query = state.query.trim()
        val filtered = allThreads.filter { thread ->
            matchesPersona(thread, state.personaFilter) &&
                matchesQuery(thread, query)
        }
        val sorted = when (state.sort) {
            ThreadSort.NEWEST -> filtered.sortedByDescending { it.root.timestamp }
            ThreadSort.POPULAR -> filtered.sortedWith(
                compareByDescending<Thread> { it.replies.size }
                    .thenByDescending { it.root.timestamp }
            )
        }
        _uiState.value = state.copy(threads = sorted.toPersistentList())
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
     * Creates a focused thread starting from the given message, including all its descendants.
     */
    fun getSubThread(rootMessage: MessageEntity): Thread {
        val messageSource = allMessages.ifEmpty {
            uiState.value.threads.flatMap { listOf(it.root) + it.replies }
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
}
