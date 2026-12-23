package off.kys.backtalk.presentation.screen.threads.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import off.kys.backtalk.R
import off.kys.backtalk.presentation.components.ExportMediaLinksToggle

/**
 * Dialog shown before a single thread is exported as Markdown.
 */
@Composable
fun ThreadExportDialog(
    includeMediaLinks: Boolean,
    onIncludeMediaLinksChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.journal_export_thread_title)) },
        text = {
            ExportMediaLinksToggle(
                checked = includeMediaLinks,
                onCheckedChange = onIncludeMediaLinksChange
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.journal_export_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
