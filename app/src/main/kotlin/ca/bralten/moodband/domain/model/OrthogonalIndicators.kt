package ca.bralten.moodband.domain.model

enum class IndicatorLens(
    val title: String,
    val shortLabel: String,
    val question: String,
    val genericAnchors: List<String>,
) {
    FUNCTIONAL_IMPACT(
        title = "Functional Impact",
        shortLabel = "Functional",
        question = "How much did this interfere with my day?",
        genericAnchors = listOf(
            "Not present",
            "Present, minimal interference",
            "Noticeably slowed or disrupted my day",
            "Prevented normal functioning",
        ),
    ),
    SUBJECTIVE_DISTRESS(
        title = "Subjective Distress / Urgency",
        shortLabel = "Urgency / Distress",
        question = "How intense or intolerable was the internal pressure?",
        genericAnchors = listOf(
            "Not present",
            "Background noise / manageable",
            "Heavy internal pressure / hard to ignore",
            "Overwhelming / acute crisis-level discomfort",
        ),
    ),
}

enum class IndicatorCategory(
    val title: String,
    val subtitle: String,
) {
    ACUTE_DISTRESS_SAFETY(
        title = "Acute Distress, Entrapment & Safety",
        subtitle = "Urgency Lens — Captures high-distress internal states that Fieve-Dunner's functional anchors miss.",
    ),
    HIGH_AROUSAL_COGNITIVE_FRICTION(
        title = "High-Arousal & Cognitive Friction",
        subtitle = "Mixed Lens — Captures nervous system activation and mental stickiness.",
    ),
    COGNITIVE_SOMATIC_BASELINE(
        title = "Cognitive & Somatic Baseline",
        subtitle = "Functional Impact Lens — Separates physical and executive bottlenecks from mood.",
    ),
}

enum class OrthogonalIndicator(
    val displayName: String,
    val shortLabel: String,
    val category: IndicatorCategory,
    val lens: IndicatorLens,
    val definition: String,
    val scaleAnchors: List<String>,
) {
    TRAPPED_PANICKED(
        displayName = "Trapped / Panicked / Urge to Act",
        shortLabel = "Trapped/Urge",
        category = IndicatorCategory.ACUTE_DISTRESS_SAFETY,
        lens = IndicatorLens.SUBJECTIVE_DISTRESS,
        definition = "A claustrophobic sense of being cornered, panicked, or driven by an urgent compulsion to do something to escape the current mental or situational state (distinct from productive manic energy or generalized worry).",
        scaleAnchors = listOf(
            "None",
            "Mild restlessness/unease",
            "Strong feeling of being trapped or needing to act",
            "Acute panic / overwhelming urge to escape or act",
        ),
    ),
    SELF_HARM_THOUGHTS(
        displayName = "Thoughts of Self-Harm",
        shortLabel = "Self-Harm",
        category = IndicatorCategory.ACUTE_DISTRESS_SAFETY,
        lens = IndicatorLens.SUBJECTIVE_DISTRESS,
        definition = "Presence and intensity of passive or active thoughts of self-injury or not wanting to be here.",
        scaleAnchors = listOf(
            "None",
            "Fleeting/passive thoughts",
            "Persistent thoughts requiring active coping",
            "Intense/overwhelming urges",
        ),
    ),
    NEGATIVE_SELF_THOUGHTS(
        displayName = "Negative Self-Thoughts",
        shortLabel = "Neg. Self-Talk",
        category = IndicatorCategory.ACUTE_DISTRESS_SAFETY,
        lens = IndicatorLens.SUBJECTIVE_DISTRESS,
        definition = "Harsh internal monologue, feelings of worthlessness, guilt, self-blame, or inadequacy—tracked independently of physical energy or functional depression.",
        scaleAnchors = listOf(
            "None",
            "Occasional self-doubt",
            "Persistent harsh self-talk",
            "Relentless shame/worthlessness",
        ),
    ),
    DISTRESS(
        displayName = "Distress (Overall Emotional Pain)",
        shortLabel = "Distress",
        category = IndicatorCategory.ACUTE_DISTRESS_SAFETY,
        lens = IndicatorLens.SUBJECTIVE_DISTRESS,
        definition = "General emotional suffering, grief, or psychological pain that isn't cleanly captured by depression or anxiety alone.",
        scaleAnchors = listOf(
            "None",
            "Mild",
            "Moderate",
            "Severe",
        ),
    ),
    SPIRALING_RUMINATION(
        displayName = "Spiraling / Rumination",
        shortLabel = "Spiraling",
        category = IndicatorCategory.HIGH_AROUSAL_COGNITIVE_FRICTION,
        lens = IndicatorLens.SUBJECTIVE_DISTRESS,
        definition = "Getting locked into repetitive, accelerating thought loops or catastrophic thinking.",
        scaleAnchors = listOf(
            "None",
            "Repetitive thoughts, able to redirect",
            "Hard to break out of loops",
            "Full cognitive spiral",
        ),
    ),
    AGITATION_RESTLESSNESS(
        displayName = "Agitation / Inner Restlessness",
        shortLabel = "Agitation",
        category = IndicatorCategory.HIGH_AROUSAL_COGNITIVE_FRICTION,
        lens = IndicatorLens.SUBJECTIVE_DISTRESS,
        definition = "Uncomfortable mental or physical tension (\"crawling out of your skin,\" pacing, inability to settle) without positive elation.",
        scaleAnchors = listOf(
            "None",
            "Mild tension",
            "Marked restlessness",
            "Severe agitation",
        ),
    ),
    ANXIETY(
        displayName = "Anxiety",
        shortLabel = "Anxiety",
        category = IndicatorCategory.HIGH_AROUSAL_COGNITIVE_FRICTION,
        lens = IndicatorLens.FUNCTIONAL_IMPACT,
        definition = "Apprehension, dread, physical nervousness, or anticipatory worry.",
        scaleAnchors = listOf(
            "None",
            "Mild worry",
            "Interfering anxiety",
            "Debilitating anxiety",
        ),
    ),
    IRRITABILITY(
        displayName = "Irritability",
        shortLabel = "Irritability",
        category = IndicatorCategory.HIGH_AROUSAL_COGNITIVE_FRICTION,
        lens = IndicatorLens.FUNCTIONAL_IMPACT,
        definition = "Low frustration tolerance, short temper, or heightened reactivity to minor friction.",
        scaleAnchors = listOf(
            "None",
            "Internally annoyed",
            "Snappy / strained interactions",
            "Explosive / severe anger",
        ),
    ),
    OVERWHELM_COGNITIVE_LOAD(
        displayName = "Overwhelm / Cognitive Load",
        shortLabel = "Overwhelm",
        category = IndicatorCategory.COGNITIVE_SOMATIC_BASELINE,
        lens = IndicatorLens.FUNCTIONAL_IMPACT,
        definition = "Feeling maxed out by sensory input, decisions, or daily demands.",
        scaleAnchors = listOf(
            "None",
            "Near capacity",
            "Dropping balls / shutting down",
            "Completely overloaded",
        ),
    ),
    BRAIN_FOG_CONCENTRATION(
        displayName = "Brain Fog / Concentration",
        shortLabel = "Brain Fog",
        category = IndicatorCategory.COGNITIVE_SOMATIC_BASELINE,
        lens = IndicatorLens.FUNCTIONAL_IMPACT,
        definition = "Difficulty focusing, processing information, or initiating tasks even when mood is neutral.",
        scaleAnchors = listOf(
            "None",
            "Mild distraction",
            "Hard to complete mental tasks",
            "Unable to focus",
        ),
    ),
    PHYSICAL_FATIGUE(
        displayName = "Physical Fatigue",
        shortLabel = "Fatigue",
        category = IndicatorCategory.COGNITIVE_SOMATIC_BASELINE,
        lens = IndicatorLens.FUNCTIONAL_IMPACT,
        definition = "Bodily exhaustion or low physical stamina separate from emotional outlook.",
        scaleAnchors = listOf(
            "None",
            "Slightly tired",
            "Heavy fatigue",
            "Exhausted",
        ),
    ),
    ;

    fun anchorFor(severity: Int): String =
        scaleAnchors[severity.coerceIn(MIN_SEVERITY, MAX_SEVERITY)]

    companion object {
        const val MIN_SEVERITY = 0
        const val MAX_SEVERITY = 3

        fun fromKey(key: String): OrthogonalIndicator? =
            entries.firstOrNull { it.name == key }

        fun byCategory(category: IndicatorCategory): List<OrthogonalIndicator> =
            entries.filter { it.category == category }

        fun ordered(indicators: Collection<OrthogonalIndicator>): List<OrthogonalIndicator> {
            val set = indicators.toSet()
            return entries.filter { it in set }
        }

        fun formatDaySummary(scores: Map<OrthogonalIndicator, Int>): String {
            return entries
                .mapNotNull { indicator ->
                    val severity = scores[indicator] ?: 0
                    if (severity >= 1) "${indicator.shortLabel}: ${severity.coerceIn(1, MAX_SEVERITY)}" else null
                }
                .joinToString(", ")
        }
    }
}
