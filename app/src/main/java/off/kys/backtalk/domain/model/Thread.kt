package off.kys.backtalk.domain.model

import off.kys.backtalk.data.local.entity.MessageEntity

/**
 * Represents a thread of messages.
 *
 * @property root The starting message of the thread.
 * @property replies The subsequent messages in the thread.
 */
data class Thread(
    val root: MessageEntity,
    val replies: List<MessageEntity>,
    val repliedTo: MessageEntity? = null
) : java.io.Serializable {
    /**
     * The total number of messages in the thread.
     */
    val size: Int get() = 1 + replies.size

}

/**
 * Builds the thread that starts at [root], including all of its reply descendants.
 *
 * @param root The first message of the thread.
 * @param allMessages Candidate messages, including [root].
 */
fun buildThread(root: MessageEntity, allMessages: List<MessageEntity>): Thread {
    val childrenByParent = allMessages.groupBy { it.repliedToId }
    val replies = mutableListOf<MessageEntity>()
    val queue = ArrayDeque<MessageId>()
    val visited = mutableSetOf(root.id)
    queue.add(root.id)

    while (queue.isNotEmpty()) {
        val parentId = queue.removeFirst()
        for (child in childrenByParent[parentId].orEmpty()) {
            if (visited.add(child.id)) {
                replies.add(child)
                queue.add(child.id)
            }
        }
    }

    return Thread(
        root = root,
        replies = replies.sortedBy { it.timestamp },
        repliedTo = root.repliedToId?.let { parentId -> allMessages.firstOrNull { it.id == parentId } }
    )
}
