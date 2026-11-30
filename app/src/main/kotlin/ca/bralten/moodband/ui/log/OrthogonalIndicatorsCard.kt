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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.ui.theme.LocalChartPalette

@Composable
fun OrthogonalIndicatorsCard(
    indicators: List<OrthogonalIndicator>,
    enabledIndicators: Set<OrthogonalIndicator>,
    scores: Map<OrthogonalIndicator, Int>,
    onScoreChange: (OrthogonalIndicator, Int) -> Unit,
    onManageIndicators: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("orthogonal_indicators_card"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.log_indicators_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onManageIndicators) {
                    Text(stringResource(R.string.action_manage))
                }
            }

            Text(
                text = stringResource(R.string.log_indicators_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            indicators.forEachIndexed { index, indicator ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
                IndicatorScoreRow(
                    indicator = indicator,
                    isActiveInSettings = indicator in enabledIndicators,
                    severity = (scores[indicator] ?: 0).coerceIn(
                        OrthogonalIndicator.MIN_SEVERITY,
                        OrthogonalIndicator.MAX_SEVERITY,
                    ),
                    onSelectSeverity = { level -> onScoreChange(indicator, level) },
                )
            }
        }
    }
}

@Composable
private fun IndicatorScoreRow(
    indicator: OrthogonalIndicator,
    isActiveInSettings: Boolean,
    severity: Int,
    onSelectSeverity: (Int) -> Unit,
) {
    val palette = LocalChartPalette.current
    var showInfo by rememberSaveable(indicator.name) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = indicator.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!isActiveInSettings) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = stringResource(R.string.log_indicators_inactive_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { showInfo = !showInfo },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.cd_indicator_info, indicator.displayName),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (severity >= 1) {
                    Text(
                        text = "$severity: ${indicator.anchorFor(severity)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(modifier = Modifier.selectableGroup()) {
                    for (level in OrthogonalIndicator.MIN_SEVERITY..OrthogonalIndicator.MAX_SEVERITY) {
                        val isSelected = severity == level
                        val bgColor = if (isSelected) {
                            palette.heatmapColor(level)
                        } else {
                            Color.Transparent
                        }
                        val textColor = when {
                            isSelected && level >= 2 -> Color.White
                            isSelected && level == 1 -> Color(0xFF201A00)
                            isSelected -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val a11yLabel = "${indicator.displayName} $level (${indicator.anchorFor(level)})"
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bgColor)
                                .selectable(
                                    selected = isSelected,
                                    onClick = { onSelectSeverity(level) },
                                    role = Role.RadioButton,
                                )
                                .semantics { contentDescription = a11yLabel }
                                .testTag("indicator_${indicator.name}_$level"),
                        ) {
                            Text(
                                text = level.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = textColor,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = showInfo) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(10.dp),
                ) {
                    Text(
                        text = "${indicator.lens.title}: \"${indicator.lens.question}\"",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = indicator.definition,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    for (level in OrthogonalIndicator.MIN_SEVERITY..OrthogonalIndicator.MAX_SEVERITY) {
                        Text(
                            text = "$level = ${indicator.anchorFor(level)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
