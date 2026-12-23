package off.kys.backtalk.presentation.screen.preferences.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.data.local.entity.PersonaEntity
import off.kys.backtalk.domain.model.JournalExportOptions
import off.kys.backtalk.domain.model.JournalPersonaFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val PERSONA_ALL = "all"
private const val PERSONA_SELF = "self"
private const val PERSONA_PREFIX = "persona:"
private const val NO_DATE = -1L

private enum class ExportDateField { From, To }

/**
 * Dialog that configures date, persona and media options before exporting a Markdown journal.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalExportDialog(
    personas: List<PersonaEntity>,
    onDismiss: () -> Unit,
    onConfirm: (JournalExportOptions) -> Unit
) {
    var fromEpochDay by rememberSaveable { mutableLongStateOf(NO_DATE) }
    var toEpochDay by rememberSaveable { mutableLongStateOf(NO_DATE) }
    var personaKey by rememberSaveable { mutableStateOf(PERSONA_ALL) }
    var includeMediaLinks by rememberSaveable { mutableStateOf(false) }
    var activeDatePicker by remember { mutableStateOf<ExportDateField?>(null) }

    val fromDate = fromEpochDay.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
    val toDate = toEpochDay.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
    val dateRangeInvalid = fromDate != null && toDate != null && fromDate > toDate
    val dateFormatter = remember {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    }
    val personaFilter = when {
        personaKey == PERSONA_SELF -> JournalPersonaFilter.Self
        personaKey.startsWith(PERSONA_PREFIX) ->
            JournalPersonaFilter.Persona(personaKey.removePrefix(PERSONA_PREFIX))
        else -> JournalPersonaFilter.All
    }

    activeDatePicker?.let { field ->
        val initialDate = if (field == ExportDateField.From) fromDate else toDate
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { activeDatePicker = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val selected = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                            if (field == ExportDateField.From) fromEpochDay = selected
                            else toEpochDay = selected
                        }
                        activeDatePicker = null
                    },
                    enabled = pickerState.selectedDateMillis != null
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                Row {
                    if (initialDate != null) {
                        TextButton(
                            onClick = {
                                if (field == ExportDateField.From) fromEpochDay = NO_DATE
                                else toEpochDay = NO_DATE
                                activeDatePicker = null
                            }
                        ) {
                            Text(stringResource(R.string.journal_export_clear_date))
                        }
                    }
                    TextButton(onClick = { activeDatePicker = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.journal_export_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.journal_export_date_range),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.journal_export_from_date),
                            style = MaterialTheme.typography.labelSmall
                        )
                        OutlinedButton(
                            onClick = { activeDatePicker = ExportDateField.From },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = fromDate?.format(dateFormatter)
                                    ?: stringResource(R.string.journal_export_any_date),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.journal_export_to_date),
                            style = MaterialTheme.typography.labelSmall
                        )
                        OutlinedButton(
                            onClick = { activeDatePicker = ExportDateField.To },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = toDate?.format(dateFormatter)
                                    ?: stringResource(R.string.journal_export_any_date),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (dateRangeInvalid) {
                    Text(
                        text = stringResource(R.string.journal_export_date_range_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text(
                    text = stringResource(R.string.journal_export_persona),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = personaKey == PERSONA_ALL,
                        onClick = { personaKey = PERSONA_ALL },
                        label = { Text(stringResource(R.string.journal_export_persona_all)) }
                    )
                    FilterChip(
                        selected = personaKey == PERSONA_SELF,
                        onClick = { personaKey = PERSONA_SELF },
                        label = { Text(stringResource(R.string.journal_export_persona_self)) }
                    )
                    personas.forEach { persona ->
                        val key = PERSONA_PREFIX + persona.id
                        FilterChip(
                            selected = personaKey == key,
                            onClick = { personaKey = key },
                            label = { Text(persona.name) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.journal_export_media_links),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.journal_export_media_links_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeMediaLinks,
                        onCheckedChange = { includeMediaLinks = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        JournalExportOptions(
                            fromDate = fromDate,
                            toDate = toDate,
                            personaFilter = personaFilter,
                            includeMediaLinks = includeMediaLinks
                        )
                    )
                },
                enabled = !dateRangeInvalid
            ) {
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
