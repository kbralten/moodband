package ca.bralten.moodband.ui.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.domain.model.DayPeriod
import ca.bralten.moodband.domain.mood.FieveDunnerAnchor
import ca.bralten.moodband.domain.mood.FieveDunnerScale
import ca.bralten.moodband.ui.theme.moodScoreColor

sealed interface MoodPickerMode {
    data object Baseline : MoodPickerMode
    data class Period(val period: DayPeriod) : MoodPickerMode
    data class TransientHigh(val baseline: Int) : MoodPickerMode
    data class TransientLow(val baseline: Int) : MoodPickerMode
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodScorePickerSheet(
    mode: MoodPickerMode,
    initialScore: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialPair = initialScore?.let { FieveDunnerScale.nearestAnchorAndOffset(it) }
    var selectedAnchor by rememberSaveable(mode, initialScore) {
        mutableStateOf<Int?>(initialPair?.first)
    }
    var selectedOffset by rememberSaveable(mode, initialScore) {
        mutableIntStateOf(initialPair?.second ?: 0)
    }
    var expandedHintAnchor by rememberSaveable { mutableStateOf<Int?>(null) }

    fun isScoreAllowed(score: Int): Boolean = when (mode) {
        MoodPickerMode.Baseline,
        is MoodPickerMode.Period -> score in FieveDunnerScale.MIN_SCORE..FieveDunnerScale.MAX_SCORE
        is MoodPickerMode.TransientHigh -> FieveDunnerScale.isValidTransientHigh(mode.baseline, score)
        is MoodPickerMode.TransientLow -> FieveDunnerScale.isValidTransientLow(mode.baseline, score)
    }

    fun allowedOffsetsFor(anchor: Int): List<Int> {
        return FieveDunnerScale.allowedOffsetsForAnchor(anchor)
            .filter { offset -> isScoreAllowed(FieveDunnerScale.computeScore(anchor, offset)) }
    }

    val titleText = when (mode) {
        MoodPickerMode.Baseline -> stringResource(R.string.picker_baseline_title)
        is MoodPickerMode.Period -> when (mode.period) {
            DayPeriod.MORNING -> stringResource(R.string.picker_morning_title)
            DayPeriod.AFTERNOON -> stringResource(R.string.picker_afternoon_title)
            DayPeriod.EVENING -> stringResource(R.string.picker_evening_title)
            DayPeriod.FULL_DAY -> stringResource(R.string.picker_baseline_title)
        }
        is MoodPickerMode.TransientHigh -> stringResource(R.string.picker_high_title, mode.baseline)
        is MoodPickerMode.TransientLow -> stringResource(R.string.picker_low_title, mode.baseline)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (selectedAnchor != null) {
                    IconButton(onClick = { selectedAnchor = null }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_to_anchors),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(
                            if (selectedAnchor == null) R.string.picker_step1_subtitle else R.string.picker_step2_subtitle,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val activeAnchor = selectedAnchor
            if (activeAnchor == null) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp),
                ) {
                    items(FieveDunnerScale.anchors, key = { it.score }) { anchor ->
                        val validOffsets = allowedOffsetsFor(anchor.score)
                        val enabled = validOffsets.isNotEmpty()
                        AnchorSelectionRow(
                            anchor = anchor,
                            enabled = enabled,
                            expanded = expandedHintAnchor == anchor.score,
                            onToggleExpand = {
                                expandedHintAnchor =
                                    if (expandedHintAnchor == anchor.score) null else anchor.score
                            },
                            onSelect = {
                                selectedAnchor = anchor.score
                                selectedOffset = if (0 in validOffsets) 0 else validOffsets.first()
                            },
                        )
                    }
                }
            } else {
                val anchorInfo = FieveDunnerScale.anchorForScore(activeAnchor)
                val computedScore = FieveDunnerScale.computeScore(activeAnchor, selectedOffset)
                val scoreColor = moodScoreColor(computedScore)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scoreColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(scoreColor),
                        ) {
                            Text(
                                text = computedScore.toString(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Anchor $activeAnchor (${if (selectedOffset >= 0) "+$selectedOffset" else "$selectedOffset"})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = anchorInfo?.title ?: "",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (anchorInfo != null) {
                                Text(
                                    text = anchorInfo.calibrationHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.picker_adjust_score),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (activeAnchor > FieveDunnerScale.MIN_SCORE) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (offset in -5..-1) {
                                val candidate = FieveDunnerScale.computeScore(activeAnchor, offset)
                                OffsetGridButton(
                                    offsetLabel = offset.toString(),
                                    scoreLabel = candidate.toString(),
                                    selected = selectedOffset == offset,
                                    enabled = isScoreAllowed(candidate),
                                    accentColor = moodScoreColor(candidate),
                                    onClick = { selectedOffset = offset },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("offset_$offset"),
                                )
                            }
                        }
                    }

                    val centerScore = FieveDunnerScale.computeScore(activeAnchor, 0)
                    val centerEnabled = isScoreAllowed(centerScore)
                    val centerSelected = selectedOffset == 0
                    val centerAccent = moodScoreColor(centerScore)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (centerSelected) centerAccent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (centerSelected) 2.dp else 1.dp,
                            color = if (centerSelected) centerAccent else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .alpha(if (centerEnabled) 1f else 0.35f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = centerEnabled) { selectedOffset = 0 }
                            .semantics { contentDescription = "0 ($centerScore)" }
                            .testTag("offset_0"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "0  •  Anchor ($centerScore)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (centerSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (centerSelected) centerAccent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }

                    if (activeAnchor < FieveDunnerScale.MAX_SCORE) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            for (offset in 1..5) {
                                val candidate = FieveDunnerScale.computeScore(activeAnchor, offset)
                                OffsetGridButton(
                                    offsetLabel = "+$offset",
                                    scoreLabel = candidate.toString(),
                                    selected = selectedOffset == offset,
                                    enabled = isScoreAllowed(candidate),
                                    accentColor = moodScoreColor(candidate),
                                    onClick = { selectedOffset = offset },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("offset_$offset"),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { selectedAnchor = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.picker_change_anchor))
                    }
                    Button(
                        onClick = { onConfirm(computedScore) },
                        enabled = isScoreAllowed(computedScore),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.picker_apply_score, computedScore))
                    }
                }
            }
        }
    }
}

@Composable
private fun OffsetGridButton(
    offsetLabel: String,
    scoreLabel: String,
    selected: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "$offsetLabel ($scoreLabel)" },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Text(
                text = offsetLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = scoreLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AnchorSelectionRow(
    anchor: FieveDunnerAnchor,
    enabled: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
) {
    val badgeColor = moodScoreColor(anchor.score)
    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = if (enabled) 2.dp else 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onSelect),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 44.dp, height = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor),
                ) {
                    Text(
                        text = anchor.score.toString(),
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = anchor.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.cd_hide_calibration else R.string.cd_show_calibration,
                        ),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = anchor.calibrationHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, start = 56.dp),
                )
            }
        }
    }
}
