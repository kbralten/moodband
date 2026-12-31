package ca.bralten.moodband.ui.exchange

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.CompanionSyncReminderState
import ca.bralten.moodband.data.exchange.StaleCompanionInfo
import ca.bralten.moodband.data.exchange.SyncRequestCodec
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RequestCompanionSyncDialog(
    subjectId: String,
    staleCompanions: List<StaleCompanionInfo>,
    thresholdDays: Int,
    onDismiss: () -> Unit,
    onSnooze: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()) }
    val syncLink = remember(subjectId, thresholdDays) {
        if (subjectId.isBlank()) {
            ""
        } else {
            SyncRequestCodec.encode(
                subjectId = subjectId,
                requestedWindowDays = thresholdDays,
            )
        }
    }
    val shareMessage = remember(subjectId, thresholdDays) {
        if (subjectId.isBlank()) {
            ""
        } else {
            SyncRequestCodec.buildShareMessage(
                subjectId = subjectId,
                windowDays = thresholdDays,
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sync_request_dialog_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.sync_request_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (staleCompanions.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            for (info in staleCompanions) {
                                val detail = when {
                                    info.observerId == null ->
                                        stringResource(R.string.sync_request_none_yet_line, thresholdDays)
                                    info.latestLogDate == null ->
                                        stringResource(R.string.sync_request_companion_never, info.label)
                                    else ->
                                        stringResource(
                                            R.string.sync_request_companion_last,
                                            info.label,
                                            info.latestLogDate.format(dateFormatter),
                                            info.daysSinceLastData ?: 0L,
                                        )
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.sync_request_all_up_to_date, thresholdDays),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        enabled = syncLink.isNotBlank(),
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Moodband Sync Request", syncLink))
                            Toast.makeText(
                                context,
                                context.getString(R.string.sync_request_copied),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_copy))
                    }
                    Button(
                        enabled = shareMessage.isNotBlank(),
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Moodband Sync Request")
                                putExtra(Intent.EXTRA_TEXT, shareMessage)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Request Companion Sync"))
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_share))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
        dismissButton = if (onSnooze != null) {
            {
                TextButton(onClick = {
                    onSnooze()
                    onDismiss()
                }) {
                    Text(stringResource(R.string.sync_request_snooze_7d))
                }
            }
        } else {
            null
        },
    )
}

@Composable
fun CompanionSyncReminderCard(
    reminderState: CompanionSyncReminderState,
    onRequestSync: () -> Unit,
    onSnooze: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodyText = if (reminderState.staleCompanions.size == 1) {
        val only = reminderState.staleCompanions[0]
        if (only.observerId == null) {
            stringResource(R.string.sync_banner_body_none_yet, reminderState.thresholdDays)
        } else {
            stringResource(R.string.sync_banner_body_single, only.label, reminderState.thresholdDays)
        }
    } else {
        stringResource(
            R.string.sync_banner_body_multi,
            reminderState.staleCompanions.size,
            reminderState.thresholdDays,
        )
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = stringResource(R.string.sync_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                text = bodyText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onRequestSync) {
                    Text(stringResource(R.string.sync_banner_request_btn))
                }
                TextButton(onClick = onSnooze) {
                    Text(stringResource(R.string.sync_request_snooze_7d))
                }
            }
        }
    }
}
