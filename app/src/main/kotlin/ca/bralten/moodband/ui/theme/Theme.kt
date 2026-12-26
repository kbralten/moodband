package ca.bralten.moodband.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import ca.bralten.moodband.domain.model.IndicatorPolarity

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
)

@Immutable
data class ChartPalette(
    val background: Color,
    val gridLine: Color,
    val axisText: Color,
    val normalBandFill: Color,
    val normalBandLabel: Color,
    val baselineLine: Color,
    val baselineDot: Color,
    val whiskerHigh: Color,
    val whiskerLow: Color,
    val sleepBar: Color,
    val sleepDeep: Color,
    val sleepRem: Color,
    val sleepLight: Color,
    val sleepGuideLine: Color,
    val medFull: Color,
    val medPartial: Color,
    val medMissed: Color,
    val medPrnMarker: Color,
    val selectionHighlight: Color,
    val heatmapLevel0: Color,
    val heatmapLevel1: Color,
    val heatmapLevel2: Color,
    val heatmapLevel3: Color,
    val upwardHeatmapLevel1: Color,
    val upwardHeatmapLevel2: Color,
    val upwardHeatmapLevel3: Color,
    val observerAccent: Color,
    val observerLine: Color,
    val observerGapConnector: Color,
    val observerDivergenceStroke: Color,
) {
    fun heatmapColor(
        severity: Int,
        polarity: IndicatorPolarity = IndicatorPolarity.DOWNWARD,
    ): Color = when {
        severity <= 0 -> heatmapLevel0
        polarity == IndicatorPolarity.UPWARD -> when (severity) {
            1 -> upwardHeatmapLevel1
            2 -> upwardHeatmapLevel2
            else -> upwardHeatmapLevel3
        }
        else -> when (severity) {
            1 -> heatmapLevel1
            2 -> heatmapLevel2
            else -> heatmapLevel3
        }
    }

    companion object {
        fun light(): ChartPalette = ChartPalette(
            background = Color.Transparent,
            gridLine = Color(0xFFD6DFE2),
            axisText = Color(0xFF4A5559),
            normalBandFill = MoodbandSemanticColors.NormalBandFillLight,
            normalBandLabel = MoodbandSemanticColors.NormalSage,
            baselineLine = PrimaryLight,
            baselineDot = PrimaryLight,
            whiskerHigh = MoodbandSemanticColors.ManiaHigh,
            whiskerLow = MoodbandSemanticColors.DepressionModerate,
            sleepBar = MoodbandSemanticColors.SleepAccentLight,
            sleepDeep = MoodbandSemanticColors.SleepDeepLight,
            sleepRem = MoodbandSemanticColors.SleepRemLight,
            sleepLight = MoodbandSemanticColors.SleepLightStageLight,
            sleepGuideLine = Color(0xFF94A3B8),
            medFull = MoodbandSemanticColors.MedScheduledLight,
            medPartial = MoodbandSemanticColors.ManiaMild,
            medMissed = Color(0xFFC62828),
            medPrnMarker = MoodbandSemanticColors.MedPrnLight,
            selectionHighlight = PrimaryLight.copy(alpha = 0.14f),
            heatmapLevel0 = Color(0xFFE6ECEE),
            heatmapLevel1 = Color(0xFFE9B949),
            heatmapLevel2 = Color(0xFFD96B27),
            heatmapLevel3 = Color(0xFFB3261E),
            upwardHeatmapLevel1 = Color(0xFF7FD1C8),
            upwardHeatmapLevel2 = Color(0xFF269B94),
            upwardHeatmapLevel3 = Color(0xFF006B66),
            observerAccent = Color(0xFF6D3B8E),
            observerLine = Color(0xFF6D3B8E).copy(alpha = 0.55f),
            observerGapConnector = Color(0x88B3261E),
            observerDivergenceStroke = Color(0xFFB3261E),
        )

        fun dark(): ChartPalette = ChartPalette(
            background = Color.Transparent,
            gridLine = Color(0xFF2D3538),
            axisText = Color(0xFFB4BFC3),
            normalBandFill = MoodbandSemanticColors.NormalBandFillDark,
            normalBandLabel = Color(0xFF7FD1B2),
            baselineLine = PrimaryDark,
            baselineDot = PrimaryDark,
            whiskerHigh = Color(0xFFF49C62),
            whiskerLow = Color(0xFF8CA6EC),
            sleepBar = MoodbandSemanticColors.SleepAccentDark,
            sleepDeep = MoodbandSemanticColors.SleepDeepDark,
            sleepRem = MoodbandSemanticColors.SleepRemDark,
            sleepLight = MoodbandSemanticColors.SleepLightStageDark,
            sleepGuideLine = Color(0xFF64748B),
            medFull = MoodbandSemanticColors.MedScheduledDark,
            medPartial = Color(0xFFF3C06B),
            medMissed = Color(0xFFFF7A70),
            medPrnMarker = MoodbandSemanticColors.MedPrnDark,
            selectionHighlight = PrimaryDark.copy(alpha = 0.20f),
            heatmapLevel0 = Color(0xFF232B2E),
            heatmapLevel1 = Color(0xFFD4A742),
            heatmapLevel2 = Color(0xFFE8864A),
            heatmapLevel3 = Color(0xFFE5534B),
            upwardHeatmapLevel1 = Color(0xFF2E6E6B),
            upwardHeatmapLevel2 = Color(0xFF2FA8A1),
            upwardHeatmapLevel3 = Color(0xFF5CE1D8),
            observerAccent = Color(0xFFC89BE8),
            observerLine = Color(0xFFC89BE8).copy(alpha = 0.55f),
            observerGapConnector = Color(0x99FF8A80),
            observerDivergenceStroke = Color(0xFFFF8A80),
        )

        fun print(): ChartPalette = ChartPalette(
            background = Color.White,
            gridLine = Color(0xFFE0E5E8),
            axisText = Color(0xFF333D42),
            normalBandFill = Color(0x223D7A63),
            normalBandLabel = Color(0xFF2B604C),
            baselineLine = Color(0xFF184E59),
            baselineDot = Color(0xFF184E59),
            whiskerHigh = Color(0xFFC85A17),
            whiskerLow = Color(0xFF3A4E80),
            sleepBar = Color(0xFF475B94),
            sleepDeep = Color(0xFF24367E),
            sleepRem = Color(0xFF1B8296),
            sleepLight = Color(0xFF9BB0DC),
            sleepGuideLine = Color(0xFF8A96A3),
            medFull = Color(0xFF266D5D),
            medPartial = Color(0xFFC98A22),
            medMissed = Color(0xFFB3261E),
            medPrnMarker = Color(0xFFBF5A24),
            selectionHighlight = Color.Transparent,
            heatmapLevel0 = Color(0xFFEEF2F4),
            heatmapLevel1 = Color(0xFFE6B54C),
            heatmapLevel2 = Color(0xFFD46324),
            heatmapLevel3 = Color(0xFFAE2019),
            upwardHeatmapLevel1 = Color(0xFF8CD4CC),
            upwardHeatmapLevel2 = Color(0xFF28968F),
            upwardHeatmapLevel3 = Color(0xFF0A6661),
            observerAccent = Color(0xFF5B2C82),
            observerLine = Color(0xFF5B2C82).copy(alpha = 0.55f),
            observerGapConnector = Color(0x88AE2019),
            observerDivergenceStroke = Color(0xFFAE2019),
        )
    }
}

val LocalChartPalette = staticCompositionLocalOf { ChartPalette.light() }

fun moodScoreColor(score: Int): Color = when {
    score >= 95 -> MoodbandSemanticColors.ManiaEmergency
    score >= 75 -> MoodbandSemanticColors.ManiaHigh
    score >= 58 -> MoodbandSemanticColors.ManiaMild
    score in 45..55 -> MoodbandSemanticColors.NormalSage
    score >= 30 -> MoodbandSemanticColors.DepressionMild
    score >= 15 -> MoodbandSemanticColors.DepressionModerate
    score >= 6 -> MoodbandSemanticColors.DepressionSevere
    else -> MoodbandSemanticColors.DepressionEmergency
}

@Composable
fun MoodbandTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val chartPalette = if (darkTheme) ChartPalette.dark() else ChartPalette.light()

    CompositionLocalProvider(LocalChartPalette provides chartPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
