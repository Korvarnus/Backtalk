package off.kys.backtalk.domain.use_case

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import off.kys.backtalk.R
import off.kys.backtalk.domain.model.JournalExportOptions
import off.kys.backtalk.domain.model.JournalMarkdownFormatter
import off.kys.backtalk.domain.model.JournalPersonaFilter
import off.kys.backtalk.domain.repository.BackupRepository
import off.kys.backtalk.domain.repository.MessagesRepository
import off.kys.backtalk.domain.repository.PersonaRepository

/**
 * Use case to export all or a filtered set of messages as a readable Markdown journal file.
 */
class ExportJournalMarkdown(
    private val messagesRepository: MessagesRepository,
    private val personaRepository: PersonaRepository,
    private val backupRepository: BackupRepository,
    private val context: Context
) {
    /**
     * Writes the Markdown journal to [uri] using the given [options].
     */
    suspend operator fun invoke(
        uri: Uri,
        options: JournalExportOptions = JournalExportOptions()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val messages = messagesRepository.getAllMessages().first()
            val personas = personaRepository.getAllPersonas().first()
            val isThread = options.threadRootId != null
            val hasFilters = isThread ||
                options.fromDate != null ||
                options.toDate != null ||
                options.personaFilter != JournalPersonaFilter.All
            val content = JournalMarkdownFormatter.format(
                messages = messages,
                personas = personas,
                title = context.getString(
                    if (isThread) R.string.journal_export_thread_title
                    else R.string.journal_export_title
                ),
                tagsLabel = context.getString(R.string.journal_export_tags_label),
                selfName = context.getString(R.string.threads_you),
                mediaLabel = context.getString(R.string.journal_export_media),
                emptyLabel = context.getString(
                    if (hasFilters) R.string.journal_export_empty_selection
                    else R.string.journal_export_empty
                ),
                options = options,
                mediaLinksLabel = context.getString(R.string.journal_export_media_links_label)
            )
            backupRepository.writeBackup(uri, content).getOrThrow()
        }
    }
}
