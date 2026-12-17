# Moodband: Orthogonal State & Symptom Indicators

## 1. Purpose & Conceptual Model

The 100-point Fieve-Dunner scale measures **functional mood elevation and depression** along a single vertical axis—how fast or slow a person's baseline engine is running and how well they are functioning in daily life. However, acute internal distress and upward/high-activation shifts often occur **orthogonally** to functional mood: a person can remain near a functional `45–65` baseline while experiencing severe entrapment or prodromal hypomanic acceleration, or experience both simultaneously in a mixed state.

To capture these states without cluttering the primary Fieve-Dunner scale or causing logging fatigue, Moodband provides an **opt-in library of 22 Orthogonal Indicators** (11 **Upward / Activation** and 11 **Downward / Distress**) defined in [OrthogonalIndicators.kt](app/src/main/kotlin/ca/bralten/moodband/domain/model/OrthogonalIndicators.kt).

### Polarities & Measurement Lenses
Every indicator belongs to an `IndicatorPolarity` (`UPWARD` or `DOWNWARD`) and uses a unified **0–3 Severity Scale** (`0 = None`, `1 = Mild`, `2 = Moderate`, `3 = Severe / Pronounced`) paired with one of three rating lenses (`IndicatorLens`):

1. **Presence / Intensity (`PRESENCE_INTENSITY` — "How noticeably did this show up today?")** *(Upward / Activation indicators)*
   * Captures additive, expansive, and high-activation behaviors or cognitive acceleration.
   * *Generic Scale Anchors:* `0 = Baseline / Not present`, `1 = Subtle / Mild (noticeable to self, easy to steer or pause)`, `2 = Moderate (clear pattern, affecting choices or interactions)`, `3 = Pronounced / Intense (hard to brake or override)`.
2. **Subjective Distress / Urgency (`SUBJECTIVE_DISTRESS` — "How intense or intolerable was the internal pressure?")** *(Acute Downward / Distress indicators)*
   * Captures acute internal discomfort, cognitive entrapment, or compulsion—even when the user outwardly appears functional or masks well.
   * *Generic Scale Anchors:* `0 = Not present`, `1 = Background noise / manageable`, `2 = Heavy internal pressure / hard to ignore`, `3 = Overwhelming / acute crisis-level discomfort`.
3. **Functional Impact (`FUNCTIONAL_IMPACT` — "How much did this interfere with my day?")** *(Cognitive/Somatic & Arousal Downward indicators)*
   * Measures disruption to tasks, focus, relationships, or routines.
   * *Generic Scale Anchors:* `0 = Not present`, `1 = Present, minimal interference`, `2 = Noticeably slowed or disrupted my day`, `3 = Prevented normal functioning`.

---

## 2. Indicator Catalog

Users toggle only the indicators relevant to their personal patterns in **Settings → Orthogonal Indicators** (`OrthogonalIndicatorsSettingsScreen`), with filter chips for **All (22)**, **Upward (11)**, and **Distress (11)**. Each entry in `OrthogonalIndicator` includes a definition, lens badge, short chart/export label, and indicator-specific `0–3` scale anchors.

### Upward / Activation (`IndicatorPolarity.UPWARD`)

#### Cognitive Acceleration & Focus (`COGNITIVE_ACCELERATION_FOCUS`)
1. **Hyperfocus / Tunnel Vision** (`HYPERFOCUS_TUNNEL_VISION`, short label: `Hyperfocus`)
   * **Definition:** Deep, absorbing fixation on a single project, hobby, rabbit hole, or problem—often at the expense of time awareness, meals, breaks, or sleep.
   * **Anchors:** `0 = Normal focus`, `1 = Absorbed, easily redirected`, `2 = Lost track of time / skipped breaks`, `3 = Locked in / couldn't pull away`.
2. **Racing / Crowded Thoughts** (`RACING_CROWDED_THOUGHTS`, short label: `Racing Thoughts`)
   * **Definition:** Rapidly jumping between ideas, connections, or plans faster than you can capture or finish them (distinct from anxious *Spiraling / Rumination*).
   * **Anchors:** `0 = Normal pace`, `1 = Brisk ideas`, `2 = Jumping between topics rapidly`, `3 = Flooded / thoughts colliding`.
3. **Expansive Ideation / Ambition** (`EXPANSIVE_IDEATION`, short label: `Expansive`)
   * **Definition:** A surge of big plans, new projects, creative breakthroughs, or sudden certainty that everything will click into place.
   * **Anchors:** `0 = Baseline`, `1 = Extra creative spark`, `2 = Starting multiple ambitious plans`, `3 = Grandiose / unrealistic scope`.

#### Expressive & Social Activation (`EXPRESSIVE_SOCIAL_ACTIVATION`)
4. **Talking Fast / Pressured Speech** (`PRESSURED_SPEECH`, short label: `Fast Speech`)
   * **Definition:** Speaking noticeably faster, louder, or longer than usual; feeling an internal push to keep talking or interrupting others.
   * **Anchors:** `0 = Normal cadence`, `1 = Chatty / slightly fast`, `2 = Hard to pause / rambling`, `3 = Pressured / unstoppable`.
5. **Playfulness / Silliness / Disinhibition** (`PLAYFULNESS_DISINHIBITION`, short label: `Playfulness`)
   * **Definition:** Heightened wit, joking, teasing, punning, or uncharacteristic social boldness and irreverence.
   * **Anchors:** `0 = Normal humor`, `1 = Lighthearted / extra playful`, `2 = Unusually silly / unfiltered jokes`, `3 = Over-the-top / socially jarring`.
6. **Social Drive / Outgoingness** (`SOCIAL_DRIVE`, short label: `Social Drive`)
   * **Definition:** Strong pull to reach out, host, debate, text people constantly, or seek stimulation from others (the inverse of social withdrawal).
   * **Anchors:** `0 = Baseline`, `1 = More talkative/engaged`, `2 = Seeking constant contact`, `3 = Intrusive / ignoring social cues`.

#### Behavioral Impulse & Reward Drive (`BEHAVIORAL_IMPULSE_REWARD`)
7. **Impulsivity / Lowered Brakes** (`IMPULSIVITY`, short label: `Impulsivity`)
   * **Definition:** Acting on urges before weighing consequences—sudden decisions, blunt remarks, taking shortcuts, or saying "yes" too fast.
   * **Anchors:** `0 = Normal restraint`, `1 = Slightly hasty`, `2 = Noticeable impulse choices`, `3 = Reckless / acting without thinking`.
8. **Spending / Acquisition Urges** (`SPENDING_ACQUISITION_URGES`, short label: `Spending`)
   * **Definition:** Strong pull to buy things, browse carts, start subscriptions, gamble, or make financial commitments driven by excitement or urgency.
   * **Anchors:** `0 = None`, `1 = Browsing / mild temptation`, `2 = Unplanned discretionary spending`, `3 = Significant or risky spending`.
9. **Heightened Libido / Sensory Appetite** (`HEIGHTENED_LIBIDO_SENSORY`, short label: `Libido/Sensory`)
   * **Definition:** Noticeably increased sexual drive, flirtatiousness, or craving for intense music, food, novelty, or physical stimulation.
   * **Anchors:** `0 = Baseline`, `1 = Mild increase`, `2 = Distracting / persistent urge`, `3 = Intense / driving behavior`.

#### Physiological & Self-Perception Shifts (`PHYSIOLOGICAL_SELF_PERCEPTION`)
10. **Decreased Need for Sleep (Feeling Wired)** (`DECREASED_NEED_FOR_SLEEP`, short label: `Low Sleep Need`)
    * **Definition:** Waking up feeling unusually alert, rested, or ready to go on noticeably less sleep than usual—distinct from feeling exhausted after insomnia.
    * **Anchors:** `0 = Normal`, `1 = Alert on slightly less sleep`, `2 = Wired / wide awake on short sleep`, `3 = Zero perceived need for sleep`.
11. **Elevated Confidence / Reduced Doubt** (`ELEVATED_CONFIDENCE`, short label: `Confidence`)
    * **Definition:** Feeling unusually sharp, invincible, charming, or unbothered by risks and criticism (the inverse of *Negative Self-Thoughts*).
    * **Anchors:** `0 = Normal self-view`, `1 = Extra self-assured`, `2 = Overconfident / dismissing caution`, `3 = Inflated / grandiose certainty`.

---

### Downward / Distress (`IndicatorPolarity.DOWNWARD`)

#### Acute Distress, Entrapment & Safety (`ACUTE_DISTRESS_SAFETY`)
12. **Trapped / Panicked / Urge to Act** (`TRAPPED_PANICKED`, short label: `Trapped/Urge`) — *Urgency Lens*
    * **Definition:** A claustrophobic sense of being cornered, panicked, or driven by an urgent compulsion to do something to escape the current mental or situational state (distinct from productive manic energy or generalized worry).
    * **Anchors:** `0 = None`, `1 = Mild restlessness/unease`, `2 = Strong feeling of being trapped or needing to act`, `3 = Acute panic / overwhelming urge to escape or act`.
13. **Thoughts of Self-Harm** (`SELF_HARM_THOUGHTS`, short label: `Self-Harm`) — *Urgency Lens*
    * **Definition:** Presence and intensity of passive or active thoughts of self-injury or not wanting to be here.
    * **Anchors:** `0 = None`, `1 = Fleeting/passive thoughts`, `2 = Persistent thoughts requiring active coping`, `3 = Intense/overwhelming urges`.
14. **Negative Self-Thoughts** (`NEGATIVE_SELF_THOUGHTS`, short label: `Neg. Self-Talk`) — *Urgency Lens*
    * **Definition:** Harsh internal monologue, feelings of worthlessness, guilt, self-blame, or inadequacy—tracked independently of physical energy or functional depression.
    * **Anchors:** `0 = None`, `1 = Occasional self-doubt`, `2 = Persistent harsh self-talk`, `3 = Relentless shame/worthlessness`.
15. **Distress (Overall Emotional Pain)** (`DISTRESS`, short label: `Distress`) — *Urgency Lens*
    * **Definition:** General emotional suffering, grief, or psychological pain that isn't cleanly captured by depression or anxiety alone.
    * **Anchors:** `0 = None`, `1 = Mild`, `2 = Moderate`, `3 = Severe`.

#### High-Arousal & Cognitive Friction (`HIGH_AROUSAL_COGNITIVE_FRICTION`)
16. **Spiraling / Rumination** (`SPIRALING_RUMINATION`, short label: `Spiraling`) — *Urgency Lens*
    * **Definition:** Getting locked into repetitive, accelerating thought loops or catastrophic thinking.
    * **Anchors:** `0 = None`, `1 = Repetitive thoughts, able to redirect`, `2 = Hard to break out of loops`, `3 = Full cognitive spiral`.
17. **Agitation / Inner Restlessness** (`AGITATION_RESTLESSNESS`, short label: `Agitation`) — *Urgency Lens*
    * **Definition:** Uncomfortable mental or physical tension ("crawling out of your skin," pacing, inability to settle) without positive elation.
    * **Anchors:** `0 = None`, `1 = Mild tension`, `2 = Marked restlessness`, `3 = Severe agitation`.
18. **Anxiety** (`ANXIETY`, short label: `Anxiety`) — *Functional Impact Lens*
    * **Definition:** Apprehension, dread, physical nervousness, or anticipatory worry.
    * **Anchors:** `0 = None`, `1 = Mild worry`, `2 = Interfering anxiety`, `3 = Debilitating anxiety`.
19. **Irritability** (`IRRITABILITY`, short label: `Irritability`) — *Functional Impact Lens*
    * **Definition:** Low frustration tolerance, short temper, or heightened reactivity to minor friction.
    * **Anchors:** `0 = None`, `1 = Internally annoyed`, `2 = Snappy / strained interactions`, `3 = Explosive / severe anger`.

#### Cognitive & Somatic Baseline (`COGNITIVE_SOMATIC_BASELINE`)
20. **Overwhelm / Cognitive Load** (`OVERWHELM_COGNITIVE_LOAD`, short label: `Overwhelm`) — *Functional Impact Lens*
    * **Definition:** Feeling maxed out by sensory input, decisions, or daily demands.
    * **Anchors:** `0 = None`, `1 = Near capacity`, `2 = Dropping balls / shutting down`, `3 = Completely overloaded`.
21. **Brain Fog / Concentration** (`BRAIN_FOG_CONCENTRATION`, short label: `Brain Fog`) — *Functional Impact Lens*
    * **Definition:** Difficulty focusing, processing information, or initiating tasks even when mood is neutral.
    * **Anchors:** `0 = None`, `1 = Mild distraction`, `2 = Hard to complete mental tasks`, `3 = Unable to focus`.
22. **Physical Fatigue** (`PHYSICAL_FATIGUE`, short label: `Fatigue`) — *Functional Impact Lens*
    * **Definition:** Bodily exhaustion or low physical stamina separate from emotional outlook.
    * **Anchors:** `0 = None`, `1 = Slightly tired`, `2 = Heavy fatigue`, `3 = Exhausted`.

---

## 3. Implemented Architecture & User Flows

### 3.1. Settings & Opt-In Configuration
* **Preferences Storage:** Enabled indicator keys are stored in DataStore (`UserPreferencesRepository` under `"enabled_indicators"`) and exposed as `UserPreferences.enabledIndicators` (defaulting to empty).
* **Settings UI:** `SettingsScreen` provides an **Orthogonal Indicators** row showing how many of the 22 indicators are active. Tapping it (or tapping **Manage** on the daily log card) opens `OrthogonalIndicatorsSettingsScreen`, which provides polarity filter chips (`All`, `Upward`, `Distress`), groups indicators by polarity and category, and displays toggle switches, lens badges, definitions, and expandable `0–3` scale anchors.

### 3.2. Daily Check-In Ergonomics
* **Conditional Visibility & Polarity Grouping:** On `DailyLogScreen`, `OrthogonalIndicatorsCard` appears directly below the Fieve-Dunner Mood card only when at least one indicator is enabled in Settings or already has a saved score (`>= 1`) on that date. Enabled indicators are grouped into collapsible **Upward / Activation** (Teal accent) and **Downward / Distress** (Amber/Coral/Crimson accent) sections, each showing a count badge when active (`>= 1`).
* **Zero-Tap Baseline Default:** Every active indicator defaults to `0 (None)` so a baseline day requires zero extra taps; users tap `1`, `2`, or `3` only for indicators present that day.
* **Row Details & Historical Preservation:** Selecting `1–3` displays the indicator's anchor text for that level beneath its name, and an info button expands the lens question, definition, and all `0–3` anchors inline. If a previously logged indicator is later disabled in Settings, it remains visible on that historical day with an **Inactive** badge so past ratings remain editable.

### 3.3. Local Persistence (Room Database v2)
* **Schema (`MoodbandDatabase` v2, `MIGRATION_1_2`):** `DailyIndicatorLogEntity` (`daily_indicator_logs` table) stores `(entryDate, indicatorId, severity)` with a foreign key (`ON DELETE CASCADE`) to `daily_entries(date)` and an index on `entryDate`. Because rows are keyed by `OrthogonalIndicator.name`, both Upward and Downward indicators share the same table without schema changes.
* **Sparse Storage:** `MoodLogRepository` persists only scores in `1..3`. Setting an indicator back to `0` deletes its row on save, and `DailyEntryWithMedications` joins indicator rows in canonical catalog order into `DailyLog.indicatorScores`.

### 3.4. History, Stacked Dual Heatmap & Mixed-State Detection
* **Mixed-State Detection (`OrthogonalIndicator.isMixedStateDay`):** Flags days where at least one `UPWARD` indicator is `>= 2` and at least one `DOWNWARD` indicator is `>= 2`.
* **History (`HistoryScreen`):** Day cards in the monthly list display compact polarity-prefixed summaries (`↑ ...` for Upward, `↓ ...` for Distress) and highlight `Mixed state` when triggered.
* **Insights Stacked Dual Heatmap (`InsightsScreen`, `MoodBandTimelineChart`, `MoodBandChartRenderer`):**
  * Displays all indicators that are either currently enabled in Settings or recorded (`>= 1`) within the selected analytics window.
  * Renders **Upward / Activation** indicators (teal `1–3` intensity ramp) **above** the Fieve-Dunner Mood Band curve and **Downward / Distress** indicators (amber-to-crimson `1–3` intensity ramp) **below** it, sharing the same X-axis positions and `82f` dp left padding across all stacked subplots.
  * Tapping any day on the chart displays separate `Upward:` and `Distress:` lines in the readout card, along with a mixed-state alert when applicable.
  * `OrthogonalIndicatorsSummaryCard` summarizes total indicator days, mixed-state day counts, and per-indicator day counts grouped by polarity.
* **PDF Export (`PdfReportGenerator`, `PdfExportScreen`):**
  * **Page 1 Summary Box:** Includes separate `Upward (≥1, ...)` and `Distress (≥1, ...)` incidence lines plus a `Mixed-State Days (Upward ≥2 & Distress ≥2)` count when greater than zero.
  * **Page 1 Chart:** Embeds the dual stacked heatmap (`Upward` above Mood Band, `Distress` below) via `renderMoodbandChartsBitmap`.
  * **Page 2+ Chronological Table:** Appends a dedicated spanning sub-row beneath each day row with scores `>= 1`, formatting `[Mixed]` (when applicable), `Upward: ...`, and `Distress: ...` while keeping the day row and its indicator sub-row together across page breaks.
