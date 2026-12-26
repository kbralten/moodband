package ca.bralten.moodband.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.bralten.moodband.R
import ca.bralten.moodband.data.local.UserPreferencesRepository
import ca.bralten.moodband.domain.model.IndicatorCategory
import ca.bralten.moodband.domain.model.IndicatorLens
import ca.bralten.moodband.domain.model.IndicatorPolarity
import ca.bralten.moodband.domain.model.OrthogonalIndicator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class IndicatorSettingsTarget {
    PRIMARY,
    PASS_THE_PHONE_OBSERVER,
    STANDALONE_OBSERVER,
}

class OrthogonalIndicatorsSettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val target: IndicatorSettingsTarget = IndicatorSettingsTarget.PRIMARY,
) : ViewModel() {

    val enabledIndicators: StateFlow<Set<OrthogonalIndicator>> =
        preferencesRepository.preferences
            .map { prefs ->
                when (target) {
                    IndicatorSettingsTarget.PRIMARY -> prefs.enabledIndicators
                    IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER -> prefs.passThePhoneIndicators
                    IndicatorSettingsTarget.STANDALONE_OBSERVER -> prefs.standaloneIndicators
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val primaryEnabledIndicators: StateFlow<Set<OrthogonalIndicator>> =
        preferencesRepository.preferences
            .map { it.enabledIndicators }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setIndicatorEnabled(indicator: OrthogonalIndicator, enabled: Boolean) {
        viewModelScope.launch {
            when (target) {
                IndicatorSettingsTarget.PRIMARY -> preferencesRepository.setIndicatorEnabled(indicator, enabled)
                IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER ->
                    preferencesRepository.setPassThePhoneIndicatorEnabled(indicator, enabled)
                IndicatorSettingsTarget.STANDALONE_OBSERVER ->
                    preferencesRepository.setStandaloneIndicatorEnabled(indicator, enabled)
            }
        }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val target: IndicatorSettingsTarget = IndicatorSettingsTarget.PRIMARY,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OrthogonalIndicatorsSettingsViewModel(preferencesRepository, target) as T
        }
    }
}

private enum class PolarityFilter { ALL, UPWARD, DOWNWARD }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OrthogonalIndicatorsSettingsScreen(
    viewModel: OrthogonalIndicatorsSettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    target: IndicatorSettingsTarget = IndicatorSettingsTarget.PRIMARY,
) {
    val enabledIndicators by viewModel.enabledIndicators.collectAsStateWithLifecycle()
    val primaryEnabledIndicators by viewModel.primaryEnabledIndicators.collectAsStateWithLifecycle()
    var polarityFilterName by rememberSaveable { mutableStateOf(PolarityFilter.ALL.name) }
    val polarityFilter = runCatching { PolarityFilter.valueOf(polarityFilterName) }.getOrDefault(PolarityFilter.ALL)

    val displayedPolarities = when (polarityFilter) {
        PolarityFilter.ALL -> IndicatorPolarity.entries
        PolarityFilter.UPWARD -> listOf(IndicatorPolarity.UPWARD)
        PolarityFilter.DOWNWARD -> listOf(IndicatorPolarity.DOWNWARD)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when (target) {
                                IndicatorSettingsTarget.PRIMARY -> R.string.indicators_settings_title
                                IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER,
                                IndicatorSettingsTarget.STANDALONE_OBSERVER -> R.string.observer_indicators_settings_title
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "intro") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.indicators_intro_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = stringResource(
                                when (target) {
                                    IndicatorSettingsTarget.PRIMARY -> R.string.indicators_intro_body
                                    IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER -> R.string.observer_indicators_intro_body
                                    IndicatorSettingsTarget.STANDALONE_OBSERVER -> R.string.standalone_observer_indicators_intro_body
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.indicators_intro_lenses),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "polarity_filter") {
                val upwardTotal = OrthogonalIndicator.byPolarity(IndicatorPolarity.UPWARD).size
                val downwardTotal = OrthogonalIndicator.byPolarity(IndicatorPolarity.DOWNWARD).size
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilterChip(
                        selected = polarityFilter == PolarityFilter.ALL,
                        onClick = { polarityFilterName = PolarityFilter.ALL.name },
                        label = {
                            Text(
                                stringResource(
                                    R.string.indicators_filter_all,
                                    OrthogonalIndicator.entries.size,
                                ),
                            )
                        },
                    )
                    FilterChip(
                        selected = polarityFilter == PolarityFilter.UPWARD,
                        onClick = { polarityFilterName = PolarityFilter.UPWARD.name },
                        label = { Text(stringResource(R.string.indicators_filter_upward, upwardTotal)) },
                    )
                    FilterChip(
                        selected = polarityFilter == PolarityFilter.DOWNWARD,
                        onClick = { polarityFilterName = PolarityFilter.DOWNWARD.name },
                        label = { Text(stringResource(R.string.indicators_filter_downward, downwardTotal)) },
                    )
                }
            }

            for (polarity in displayedPolarities) {
                item(key = "polarity_${polarity.name}") {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            text = polarity.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (polarity == IndicatorPolarity.UPWARD) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = polarity.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider()
                    }
                }

                for (category in IndicatorCategory.byPolarity(polarity)) {
                    item(key = "header_${category.name}") {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = category.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    val categoryIndicators = OrthogonalIndicator.byCategory(category)
                    items(categoryIndicators, key = { it.name }) { indicator ->
                        IndicatorCatalogItemCard(
                            indicator = indicator,
                            enabled = indicator in enabledIndicators,
                            isTrackedByPrimary = target == IndicatorSettingsTarget.PASS_THE_PHONE_OBSERVER &&
                                indicator in primaryEnabledIndicators,
                            onToggle = { enabled ->
                                viewModel.setIndicatorEnabled(indicator, enabled)
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IndicatorCatalogItemCard(
    indicator: OrthogonalIndicator,
    enabled: Boolean,
    isTrackedByPrimary: Boolean = false,
    onToggle: (Boolean) -> Unit,
) {
    var anchorsExpanded by rememberSaveable(indicator.name) { mutableStateOf(false) }

    Card(
        border = if (isTrackedByPrimary) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                ) {
                    Text(
                        text = indicator.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val (badgeBg, badgeFg) = when (indicator.lens) {
                        IndicatorLens.PRESENCE_INTENSITY ->
                            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        IndicatorLens.SUBJECTIVE_DISTRESS ->
                            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        IndicatorLens.FUNCTIONAL_IMPACT ->
                            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeBg,
                        ) {
                            Text(
                                text = indicator.lens.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (isTrackedByPrimary) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                Text(
                                    text = stringResource(R.string.observer_indicator_primary_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("indicator_toggle_${indicator.name}"),
                )
            }

            Text(
                text = indicator.definition,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { anchorsExpanded = !anchorsExpanded }
                    .padding(vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.indicators_scale_anchors_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (anchorsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(visible = anchorsExpanded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(10.dp),
                    ) {
                        Text(
                            text = "${indicator.lens.title}: \"${indicator.lens.question}\"",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        indicator.scaleAnchors.forEachIndexed { level, anchor ->
                            Text(
                                text = "$level — $anchor",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
