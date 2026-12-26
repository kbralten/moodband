package ca.bralten.moodband.ui.exchange

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.data.exchange.ObserverSyncManager
import ca.bralten.moodband.data.exchange.SeedConfigCodec
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.domain.model.UserPreferences

@Composable
fun SeedConfigShareDialog(
    prefs: UserPreferences,
    onDismiss: () -> Unit,
    onCustomizeIndicators: () -> Unit,
) {
    val context = LocalContext.current
    val recommendedIndicators = remember(prefs.passThePhoneIndicators, prefs.hasInitializedPassThePhoneIndicators) {
        if (prefs.hasInitializedPassThePhoneIndicators) {
            prefs.passThePhoneIndicators
        } else {
            prefs.passThePhoneIndicators.ifEmpty { OrthogonalIndicator.defaultObserverPreset }
        }
    }
    val appVersionCode = remember(context) { ObserverSyncManager.readAppVersionCode(context) }
    val setupUri = remember(prefs.localSubjectId, recommendedIndicators, prefs.overnightCutoffMinutes, appVersionCode) {
        if (prefs.localSubjectId.isBlank()) {
            ""
        } else {
            SeedConfigCodec.encode(
                subjectId = prefs.localSubjectId,
                indicators = recommendedIndicators,
                overnightCutoffMinutes = prefs.overnightCutoffMinutes,
                appVersionCode = appVersionCode,
            )
        }
    }
    val qrBitmap = remember(setupUri) {
        if (setupUri.isNotBlank()) {
            runCatching { QrCodeHelper.generateQrBitmap(setupUri, sizePx = 640) }.getOrNull()
        } else {
            null
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.seed_config_dialog_title)) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.seed_config_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.seed_config_qr_cd),
                            modifier = Modifier.size(190.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.seed_config_indicator_count, recommendedIndicators.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(onClick = {
                    onDismiss()
                    onCustomizeIndicators()
                }) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.seed_config_customize_indicators))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        enabled = setupUri.isNotBlank(),
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Moodband Observer Setup Link", setupUri))
                            Toast.makeText(
                                context,
                                context.getString(R.string.seed_config_copied),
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
                        enabled = setupUri.isNotBlank(),
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Moodband Observer Setup")
                                putExtra(Intent.EXTRA_TEXT, setupUri)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Moodband Setup Link"))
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
                Text(stringResource(R.string.action_done))
            }
        },
    )
}
