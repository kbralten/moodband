package ca.bralten.moodband.domain.model

enum class IndicatorPolarity(
    val title: String,
    val shortLabel: String,
    val subtitle: String,
) {
    UPWARD(
        title = "Upward / Activation",
        shortLabel = "Upward",
        subtitle = "Additive, expansive, and high-activation markers to spot hypomanic/manic drift or mixed states.",
    ),
    DOWNWARD(
        title = "Downward / Distress",
        shortLabel = "Distress",
        subtitle = "Acute internal distress, cognitive friction, and inhibitory/somatic load.",
    ),
}

enum class IndicatorLens(
    val title: String,
    val shortLabel: String,
    val question: String,
    val genericAnchors: List<String>,
) {
    PRESENCE_INTENSITY(
        title = "Presence / Intensity",
        shortLabel = "Presence / Intensity",
        question = "How noticeably did this show up today?",
        genericAnchors = listOf(
            "Baseline / Not present",
            "Subtle / Mild (noticeable to self, easy to steer or pause)",
            "Moderate (clear pattern, affecting choices or interactions)",
            "Pronounced / Intense (hard to brake or override)",
        ),
    ),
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
    val polarity: IndicatorPolarity,
) {
    COGNITIVE_ACCELERATION_FOCUS(
        title = "Cognitive Acceleration & Focus",
        subtitle = "Presence / Intensity Lens — Captures how fast and wide the mental engine is running.",
        polarity = IndicatorPolarity.UPWARD,
    ),
    EXPRESSIVE_SOCIAL_ACTIVATION(
        title = "Expressive & Social Activation",
        subtitle = "Presence / Intensity Lens — Captures outward velocity in speech, humor, and social drive.",
        polarity = IndicatorPolarity.UPWARD,
    ),
    BEHAVIORAL_IMPULSE_REWARD(
        title = "Behavioral Impulse & Reward Drive",
        subtitle = "Presence / Intensity Lens — Captures lowered braking and heightened appetite for novelty or reward.",
        polarity = IndicatorPolarity.UPWARD,
    ),
    PHYSIOLOGICAL_SELF_PERCEPTION(
        title = "Physiological & Self-Perception Shifts",
        subtitle = "Presence / Intensity Lens — Captures the feeling of reduced friction or inflated buffer.",
        polarity = IndicatorPolarity.UPWARD,
    ),
    ACUTE_DISTRESS_SAFETY(
        title = "Acute Distress, Entrapment & Safety",
        subtitle = "Urgency Lens — Captures high-distress internal states that Fieve-Dunner's functional anchors miss.",
        polarity = IndicatorPolarity.DOWNWARD,
    ),
    HIGH_AROUSAL_COGNITIVE_FRICTION(
        title = "High-Arousal & Cognitive Friction",
        subtitle = "Mixed Lens — Captures nervous system activation and mental stickiness.",
        polarity = IndicatorPolarity.DOWNWARD,
    ),
    COGNITIVE_SOMATIC_BASELINE(
        title = "Cognitive & Somatic Baseline",
        subtitle = "Functional Impact Lens — Separates physical and executive bottlenecks from mood.",
        polarity = IndicatorPolarity.DOWNWARD,
    ),
    ;

    companion object {
        fun byPolarity(polarity: IndicatorPolarity): List<IndicatorCategory> =
            entries.filter { it.polarity == polarity }
    }
}

enum class OrthogonalIndicator(
    val displayName: String,
    val shortLabel: String,
    val category: IndicatorCategory,
    val lens: IndicatorLens,
    val definition: String,
    val scaleAnchors: List<String>,
) {
    // Upward / Activation Indicators
    HYPERFOCUS_TUNNEL_VISION(
        displayName = "Hyperfocus / Tunnel Vision",
        shortLabel = "Hyperfocus",
        category = IndicatorCategory.COGNITIVE_ACCELERATION_FOCUS,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Deep, absorbing fixation on a single project, hobby, rabbit hole, or problem—often at the expense of time awareness, meals, breaks, or sleep.",
        scaleAnchors = listOf(
            "Normal focus",
            "Absorbed, easily redirected",
            "Lost track of time / skipped breaks",
            "Locked in / couldn't pull away",
        ),
    ),
    RACING_CROWDED_THOUGHTS(
        displayName = "Racing / Crowded Thoughts",
        shortLabel = "Racing Thoughts",
        category = IndicatorCategory.COGNITIVE_ACCELERATION_FOCUS,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Rapidly jumping between ideas, connections, or plans faster than you can capture or finish them (distinct from anxious Spiraling / Rumination).",
        scaleAnchors = listOf(
            "Normal pace",
            "Brisk ideas",
            "Jumping between topics rapidly",
            "Flooded / thoughts colliding",
        ),
    ),
    EXPANSIVE_IDEATION(
        displayName = "Expansive Ideation / Ambition",
        shortLabel = "Expansive",
        category = IndicatorCategory.COGNITIVE_ACCELERATION_FOCUS,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "A surge of big plans, new projects, creative breakthroughs, or sudden certainty that everything will click into place.",
        scaleAnchors = listOf(
            "Baseline",
            "Extra creative spark",
            "Starting multiple ambitious plans",
            "Grandiose / unrealistic scope",
        ),
    ),
    PRESSURED_SPEECH(
        displayName = "Talking Fast / Pressured Speech",
        shortLabel = "Fast Speech",
        category = IndicatorCategory.EXPRESSIVE_SOCIAL_ACTIVATION,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Speaking noticeably faster, louder, or longer than usual; feeling an internal push to keep talking or interrupting others.",
        scaleAnchors = listOf(
            "Normal cadence",
            "Chatty / slightly fast",
            "Hard to pause / rambling",
            "Pressured / unstoppable",
        ),
    ),
    PLAYFULNESS_DISINHIBITION(
        displayName = "Playfulness / Silliness / Disinhibition",
        shortLabel = "Playfulness",
        category = IndicatorCategory.EXPRESSIVE_SOCIAL_ACTIVATION,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Heightened wit, joking, teasing, punning, or uncharacteristic social boldness and irreverence.",
        scaleAnchors = listOf(
            "Normal humor",
            "Lighthearted / extra playful",
            "Unusually silly / unfiltered jokes",
            "Over-the-top / socially jarring",
        ),
    ),
    SOCIAL_DRIVE(
        displayName = "Social Drive / Outgoingness",
        shortLabel = "Social Drive",
        category = IndicatorCategory.EXPRESSIVE_SOCIAL_ACTIVATION,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Strong pull to reach out, host, debate, text people constantly, or seek stimulation from others (the inverse of social withdrawal).",
        scaleAnchors = listOf(
            "Baseline",
            "More talkative/engaged",
            "Seeking constant contact",
            "Intrusive / ignoring social cues",
        ),
    ),
    IMPULSIVITY(
        displayName = "Impulsivity / Lowered Brakes",
        shortLabel = "Impulsivity",
        category = IndicatorCategory.BEHAVIORAL_IMPULSE_REWARD,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Acting on urges before weighing consequences—sudden decisions, blunt remarks, taking shortcuts, or saying \"yes\" too fast.",
        scaleAnchors = listOf(
            "Normal restraint",
            "Slightly hasty",
            "Noticeable impulse choices",
            "Reckless / acting without thinking",
        ),
    ),
    SPENDING_ACQUISITION_URGES(
        displayName = "Spending / Acquisition Urges",
        shortLabel = "Spending",
        category = IndicatorCategory.BEHAVIORAL_IMPULSE_REWARD,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Strong pull to buy things, browse carts, start subscriptions, gamble, or make financial commitments driven by excitement or urgency.",
        scaleAnchors = listOf(
            "None",
            "Browsing / mild temptation",
            "Unplanned discretionary spending",
            "Significant or risky spending",
        ),
    ),
    HEIGHTENED_LIBIDO_SENSORY(
        displayName = "Heightened Libido / Sensory Appetite",
        shortLabel = "Libido/Sensory",
        category = IndicatorCategory.BEHAVIORAL_IMPULSE_REWARD,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Noticeably increased sexual drive, flirtatiousness, or craving for intense music, food, novelty, or physical stimulation.",
        scaleAnchors = listOf(
            "Baseline",
            "Mild increase",
            "Distracting / persistent urge",
            "Intense / driving behavior",
        ),
    ),
    DECREASED_NEED_FOR_SLEEP(
        displayName = "Decreased Need for Sleep (Feeling Wired)",
        shortLabel = "Low Sleep Need",
        category = IndicatorCategory.PHYSIOLOGICAL_SELF_PERCEPTION,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Waking up feeling unusually alert, rested, or ready to go on noticeably less sleep than usual—distinct from feeling exhausted after insomnia.",
        scaleAnchors = listOf(
            "Normal",
            "Alert on slightly less sleep",
            "Wired / wide awake on short sleep",
            "Zero perceived need for sleep",
        ),
    ),
    ELEVATED_CONFIDENCE(
        displayName = "Elevated Confidence / Reduced Doubt",
        shortLabel = "Confidence",
        category = IndicatorCategory.PHYSIOLOGICAL_SELF_PERCEPTION,
        lens = IndicatorLens.PRESENCE_INTENSITY,
        definition = "Feeling unusually sharp, invincible, charming, or unbothered by risks and criticism (the inverse of Negative Self-Thoughts).",
        scaleAnchors = listOf(
            "Normal self-view",
            "Extra self-assured",
            "Overconfident / dismissing caution",
            "Inflated / grandiose certainty",
        ),
    ),

    // Downward / Distress Indicators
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

    val polarity: IndicatorPolarity
        get() = category.polarity

    fun anchorFor(severity: Int): String =
        scaleAnchors[severity.coerceIn(MIN_SEVERITY, MAX_SEVERITY)]

    companion object {
        const val MIN_SEVERITY = 0
        const val MAX_SEVERITY = 3

        val defaultObserverPreset: Set<OrthogonalIndicator> = setOf(
            IRRITABILITY,
            PRESSURED_SPEECH,
            PLAYFULNESS_DISINHIBITION,
            SOCIAL_DRIVE,
            IMPULSIVITY,
            AGITATION_RESTLESSNESS,
        )

        fun fromKey(key: String): OrthogonalIndicator? {
            val normalized = key.trim()
            if (normalized.isEmpty()) return null
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
        }

        fun byCategory(category: IndicatorCategory): List<OrthogonalIndicator> =
            entries.filter { it.category == category }

        fun byPolarity(polarity: IndicatorPolarity): List<OrthogonalIndicator> =
            entries.filter { it.polarity == polarity }

        fun ordered(indicators: Collection<OrthogonalIndicator>): List<OrthogonalIndicator> {
            val set = indicators.toSet()
            return entries.filter { it in set }
        }

        fun formatDaySummary(
            scores: Map<OrthogonalIndicator, Int>,
            polarity: IndicatorPolarity? = null,
        ): String {
            return entries
                .mapNotNull { indicator ->
                    if (polarity != null && indicator.polarity != polarity) return@mapNotNull null
                    val severity = scores[indicator] ?: 0
                    if (severity >= 1) "${indicator.shortLabel}: ${severity.coerceIn(1, MAX_SEVERITY)}" else null
                }
                .joinToString(", ")
        }

        fun isMixedStateDay(
            scores: Map<OrthogonalIndicator, Int>,
            minSeverity: Int = 2,
        ): Boolean {
            val hasUpward = scores.any { (ind, sev) ->
                ind.polarity == IndicatorPolarity.UPWARD && sev >= minSeverity
            }
            val hasDownward = scores.any { (ind, sev) ->
                ind.polarity == IndicatorPolarity.DOWNWARD && sev >= minSeverity
            }
            return hasUpward && hasDownward
        }
    }
}
