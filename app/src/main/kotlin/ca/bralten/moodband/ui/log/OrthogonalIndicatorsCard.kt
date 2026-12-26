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
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.bralten.moodband.R
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import ca.bralten.moodband.ui.theme.LocalChartPalette

@Composable
fun OrthogonalIndicatorsCard(
    indicators: List<OrthogonalIndicator>,
    enabledIndicators: Set<OrthogonalIndicator>,
    scores: Map<OrthogonalIndicator, Int>,
    onScoreChange: (OrthogonalIndicator, Int) -> Unit,
    onManageIndicators: () -> Unit = {},
    modifier: Modifier = Modifier,
    showManageAction: Boolean = true,
) {
    val upwardIndicators = indicators.filter { it.polarity == IndicatorPolarity.UPWARD }
    val downwardIndicators = indicators.filter { it.polarity == IndicatorPolarity.DOWNWARD }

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
                if (showManageAction) {
                    TextButton(onClick = onManageIndicators) {
                        Text(stringResource(R.string.action_manage))
                    }
                }
            }

            Text(
                text = stringResource(R.string.log_indicators_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (upwardIndicators.isNotEmpty()) {
                PolarityIndicatorSection(
                    polarity = IndicatorPolarity.UPWARD,
                    indicators = upwardIndicators,
                    enabledIndicators = enabledIndicators,
                    scores = scores,
                    onScoreChange = onScoreChange,
                )
            }

            if (downwardIndicators.isNotEmpty()) {
                PolarityIndicatorSection(
                    polarity = IndicatorPolarity.DOWNWARD,
                    indicators = downwardIndicators,
                    enabledIndicators = enabledIndicators,
                    scores = scores,
                    onScoreChange = onScoreChange,
                )
            }
        }
    }
}

@Composable
private fun PolarityIndicatorSection(
    polarity: IndicatorPolarity,
    indicators: List<OrthogonalIndicator>,
    enabledIndicators: Set<OrthogonalIndicator>,
    scores: Map<OrthogonalIndicator, Int>,
    onScoreChange: (OrthogonalIndicator, Int) -> Unit,
) {
    val palette = LocalChartPalette.current
    var expanded by rememberSaveable(polarity.name) { mutableStateOf(true) }
    val activeCount = indicators.count { (scores[it] ?: 0) >= 1 }
    val accentColor = if (polarity == IndicatorPolarity.UPWARD) {
        palette.upwardHeatmapLevel2
    } else {
        palette.heatmapLevel2
    }
    val icon = if (polarity == IndicatorPolarity.UPWARD) {
        Icons.AutoMirrored.Outlined.TrendingUp
    } else {
        Icons.AutoMirrored.Outlined.TrendingDown
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("indicators_section_${polarity.name}"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = polarity.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (activeCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = stringResource(R.string.log_indicators_active_badge, activeCount),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    indicators.forEachIndexed { index, indicator ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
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
                    val anchorColor = if (indicator.polarity == IndicatorPolarity.UPWARD) {
                        palette.upwardHeatmapLevel2
                    } else {
                        if (severity >= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    }
                    Text(
                        text = "$severity: ${indicator.anchorFor(severity)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = anchorColor,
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
                            palette.heatmapColor(level, indicator.polarity)
                        } else {
                            Color.Transparent
                        }
                        val textColor = when {
                            isSelected && level >= 1 ->
                                if (bgColor.luminance() > 0.45f) Color(0xFF101818) else Color.White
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
