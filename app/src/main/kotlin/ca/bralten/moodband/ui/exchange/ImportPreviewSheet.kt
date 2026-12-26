package ca.bralten.moodband.ui.exchange

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.ObserverImportPreview
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ImportPreviewDialog(
    preview: ObserverImportPreview,
    isCommitting: Boolean,
    onDismiss: () -> Unit,
    onConfirmImport: () -> Unit,
) {
    val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    val observerLabel = preview.envelope.observerLabel.trim().ifBlank { "Observer" }
    val dateRangeText = if (preview.earliestDate != null && preview.latestDate != null) {
        if (preview.earliestDate == preview.latestDate) {
            preview.earliestDate.format(dateFormatter)
        } else {
            "${preview.earliestDate.format(dateFormatter)} – ${preview.latestDate.format(dateFormatter)}"
        }
    } else {
        "—"
    }
    val hasChanges = (preview.newCount + preview.updatedCount) > 0

    AlertDialog(
        onDismissRequest = { if (!isCommitting) onDismiss() },
        title = { Text(stringResource(R.string.import_preview_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.import_preview_source, observerLabel, dateRangeText),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ImportCountBadge(
                        label = stringResource(R.string.import_count_new),
                        count = preview.newCount,
                        modifier = Modifier.weight(1f),
                    )
                    ImportCountBadge(
                        label = stringResource(R.string.import_count_updated),
                        count = preview.updatedCount,
                        modifier = Modifier.weight(1f),
                    )
                    ImportCountBadge(
                        label = stringResource(R.string.import_count_skipped),
                        count = preview.skippedCount,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (preview.isSubjectIdMismatch) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                text = stringResource(R.string.import_subject_mismatch_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                if (preview.unknownIndicatorIds.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(
                                    R.string.import_unknown_indicators_warning,
                                    preview.unknownIndicatorIds.size,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = hasChanges && !isCommitting,
                onClick = onConfirmImport,
            ) {
                Text(
                    when {
                        isCommitting -> stringResource(R.string.import_action_importing)
                        !hasChanges -> stringResource(R.string.import_action_up_to_date)
                        preview.isSubjectIdMismatch -> stringResource(R.string.import_action_remap_import)
                        else -> stringResource(R.string.import_action_import)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !isCommitting, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ImportCountBadge(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        ),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
