# Moodband

Moodband is a private, offline-first Android app for tracking daily mood using the **Fieve-Dunner mood scale (0–100)**, intraday mood swings, medications, sleep, optional symptom indicators, and **external observer perspectives**. Everything stays on your phone—with zero cloud accounts or servers—and you can export clean, clinician-ready PDF reports or CSV data whenever you want to share your history.

---

## Features

### Fieve-Dunner Mood Check-Ins
- **Two-step 0–100 scoring:** Pick a Fieve-Dunner anchor (from `0` Medical emergency – Depression through `50` Normal range `45–55` up to `100` Medical emergency – Mania) with built-in calibration hints, then fine-tune with a ±5 offset.
- **Two mutually exclusive logging modes per day:**
  - **Full Day + Transients (default):** Record a single baseline mood score with optional intraday **High** (above baseline) and/or **Low** (below baseline) *"But Sometimes"* swings.
  - **3-Period (Morning / Afternoon / Evening):** Split the day into three independent, equal-weighted `AM`, `PM`, and `EVE` mood scores—ideal for diurnal shifts (no transients inside individual periods). Scheduled medications are deferred until Evening check-in so partial AM/PM saves don't count as missed doses.
- **Per-day switching & defaults:** Set your default mode for new days in **Settings**, and switch any individual day between **Full Day** and **3-Period** directly from the check-in screen. Switching **3-Period → Full Day** pre-fills the rounded arithmetic mean (with a confirmation dialog if 2+ periods are logged); switching **Full Day → 3-Period** clears into empty slots (confirming if transients are set).
- **Daily context note:** Record triggers, stressors, energy, or other notes alongside your score (sleep, medications, indicators, and notes remain once per day).
- **Overnight cutoff:** Check-ins started before your configured cutoff time (default **6:00 AM**) automatically attribute to *Yesterday* so late-night logging matches the right day.

### Medication Tracking
- **Master medication list:** Set up **Scheduled (maintenance)** medications, **PRN (as-needed)** medications, or medications that can be used both ways.
- **Flexible daily logging:** Adjust daily doses, add PRN booster doses with timing/reason notes, re-log previously used medications, or add a one-off entry.
- **Historical snapshots:** Editing default dosages or archiving a medication only affects future check-ins. Past daily logs and PDF reports preserve the exact dose snapshots logged on those days.

### Sleep Tracking (Your Choice of Mode)
Switch between three modes in **Settings**:
- **Disabled:** Hides all sleep inputs, notes, charts, and sleep reminders.
- **Manual Entry:** Log prior-night duration (hours/minutes) and optional sleep notes, either alongside your mood check-in or with a dedicated morning reminder.
- **Health Connect:** Automatically import prior-night sleep sessions from Health Connect, including total duration and **Deep, REM, and Light** sleep stages, with a one-tap **Override** option when needed.

### Opt-In Orthogonal Indicators
Track nuanced patterns that a single mood score can miss using an optional library of **22 state and symptom indicators** rated on a `0–3` scale:
- **Upward / Activation (11):** Cognitive acceleration & focus (e.g., hyperfocus, racing thoughts), expressive & social activation, behavioral impulse & reward drive, and physiological & self-perception shifts.
- **Downward / Distress (11):** Acute distress, entrapment & safety, high-arousal & cognitive friction (e.g., spiraling, agitation, anxiety, irritability), and cognitive & somatic baseline (overwhelm, brain fog, physical fatigue).
- **Three rating lenses:** *Presence / Intensity*, *Subjective Distress / Urgency*, and *Functional Impact*, each with clear 0–3 descriptions.
- **Zero friction on baseline days:** Enable only the indicators relevant to you; they default to `0 (None)` on daily check-ins so a calm day requires no extra taps.

### Observer & Companion Mode (Serverless)
Compare **self-ratings** with an external perspective from a trusted partner, spouse, or family member—with zero servers or cloud syncing. Both perspectives live in the same app, and disagreements are preserved as meaningful data rather than averaged away:
- **Two app modalities (single APK):** On first launch (and switchable in **Settings** without losing local data), choose between **Primary Mode** (full self-tracking app) and **Standalone Observer Mode** (stripped-down companion app with only **Log**, **History**, **Sync**, and **Settings** plus an independent daily reminder). Existing installs silently stay in Primary Mode.
- **Pass-the-Phone check-in:** Hand the phone over during or after your daily check-in for a blind Observer rating (hides your scores, sleep, meds, and notes while preserving any unsaved draft). Supports both **Full Day + Transients** and **3-Period (`AM` / `PM` / `EVE`)** modes (with an independent default mode in **Settings**). In 3-Period mode, unobserved slots default to **Not Observed** and are excluded from daily averages. Includes configurable observable indicators, an optional note, and a simple **Done** confirmation to return to side-by-side comparison.
- **One-time Seed Config pairing (`moodband://config`):** Share a Setup QR code or link from Primary **Settings** to pair a Standalone Observer device and seed recommended starting indicators (the Observer can customize them freely afterward).
- **`.moodband` batch sync (primary sync method):** Export gzipped, versioned JSON `.moodband` files (*Since Last Export*, *Last 30 Days*, or *All Data*). Updated apps emit `v2` (supporting both Full Day and 3-Period entries) and remain backward compatible with older `v1` files (automatically mapped to `FULL_DAY`). Opening a `.moodband` file (or picking it in Primary **Settings**) shows an interactive **Import Preview** (New / Updated / Unchanged counts, `subjectId` mismatch confirmation, and unknown indicator notice) and merges idempotently by date, tracker ID, and observer ID without overwriting newer entries.
- **Single-day QR / link quick override (`moodband://obs`):** Share any single day from Standalone Observer's **Log**, **History**, or **Sync** tab as a compact `v2` QR code or link (backward compatible with `v1` links) for immediate in-person scanning or link import on Primary.
- **Companion Sync Reminder (`moodband://sync`):** Optionally remind the Primary user when any companion observer has no synced data in the last *N* days (default **21 days**, configurable `1–90` to stay inside the 30-day export window), with a shareable `moodband://sync` link that opens the companion app straight to its **Export & Sync** tab.
- **Version-safe indicators:** If an imported entry contains an indicator from a newer version of Moodband, it is stored safely and surfaced with an in-app update notice—automatically resolving once updated.

### History Calendar
- Browse month by month to see your logged days at a glance, including **Observer-only days** (shown with outlined Observer badges).
- **3-Period days** display their rounded daily mean with a 3-dot `AM / PM / EVE` micro-indicator on the calendar cell and explicit slot readouts (`AM: 40 | PM: — | EVE: 55`) in the entry list.
- Tap any date on the calendar to review, edit, or backfill an entry.

### Insights & Mood Band Charts
- View your data over **7D**, **30D**, **90D**, **1Y**, or **All Time**.
- Explore the interactive **Mood Band & Correlations** timeline chart—tap any point to inspect that day.
  - On **7D** and **30D** views, **3-Period** days expand into horizontally spaced `AM`, `PM`, and `EVE` points connected by an intra-day segment (with matching hollow rings for Observer).
  - On **90D**, **1Y**, and **All Time** views, all days collapse to a unified daily `(mean, min, max)` dot and range bar.
- When Observer data is present, toggle **Show Observer** to overlay hollow Observer markers, offset dashed transient whiskers, faint dashed trend lines, divergence gap connectors (`≥ 10 pts`, comparing matched `AM / PM / EVE` periods when both sides use 3-Period mode), split-cell indicator heatmaps (highlighted when severity differs by `≥ 2`), and dedicated `(Obs)` indicator rows, alongside a **Self vs. Observer Comparison** summary card.
- Review summary statistics including **Mean Daily Mood**, **Range (Low–High)**, **Intraday Swings** (unified across Full Day transients and 3-Period spreads), **Medication Adherence**, **Average Sleep Duration** (with Health Connect stage counts), and **Orthogonal Indicator** frequencies.

### Clinician PDF & CSV Exports
- Generate formatted **PDF** reports or **CSV** data exports for **Monthly**, **Yearly**, or **All-Time** ranges.
- PDFs include summary statistics, Mood Band & Trend charts (expanded `AM / PM / EVE` points on Monthly reports; collapsed daily bands on Yearly/All-Time reports), active orthogonal indicators, and a chronological table of scores/periods (`AM: 40 | PM: — | EVE: 55`), transients, snapshotted medications, sleep, and notes.
- CSV exports include `mood_mode`, `mood_daily_mean`, `mood_morning`, `mood_afternoon`, and `mood_evening` columns (plus `observer_*` equivalents when enabled), leaving `baseline_mood` / `transient_*` blank on 3-Period rows.
- When Observer data exists in the selected range, an **Include Observer Data** toggle (on by default) includes Observer-only days, chart overlays, summary metrics, `observer_*` CSV columns, and Observer notes printed directly beneath the Primary Daily Note on each chronological PDF row (unrecognized future indicators are omitted from clinician PDFs).
- Share directly via Android's share sheet.

### Reminders & Personalization
- Optional **Daily Mood Check-in**, **Morning Sleep Check-in**, **Standalone Observer**, and **Companion Sync** reminder notifications (automatically rescheduled after device restarts or time zone changes).
- **Smart incomplete detection:** Both Primary and Standalone Observer reminders check whether the active day (respecting the Overnight Cutoff) is already complete before firing and **silently suppress** the notification if done. For **3-Period** days, choose between **Require Evening slot only** (default) or **Require all 3 slots**. Companion Sync reminders only fire when a companion is overdue (with a 72-hour notification cooldown and 7-day in-app snooze).
- Optional **Material You** dynamic color theming that adapts to your wallpaper.
- Unsaved-changes prompts help prevent losing edits when switching dates or leaving a screen.

---

## Using Moodband

1. **Configure your basics (Settings):** Choose your **Overnight Cutoff**, **Default Mood Logging Mode** (Full Day + Transients or 3-Period), **Sleep Tracking Mode** (Disabled, Manual Entry, or Health Connect), and optional check-in reminders (with 3-Period completeness rule).
2. **Add your medications (Settings → Medications Master List):** Add any scheduled or PRN medications so they appear automatically on future check-ins.
3. **Choose optional indicators (Settings → Orthogonal Indicators):** Enable any upward activation or downward distress indicators you want to track alongside your mood score.
4. **Log daily (Log tab):** Score your day using either **Full Day** (+ optional intraday highs/lows) or **3-Period (`AM` / `PM` / `EVE`)**—switching anytime—then mark medications, enter or sync sleep, tap any active indicators (`1–3`), and add a daily note. Tap **Save Entry**.
5. **Review & backfill (History tab):** Use the calendar to view past entries or fill in missed days.
6. **Spot trends & share (Insights tab):** Filter by time range, inspect the timeline chart and stats, and tap **Export Report (PDF / CSV)** when you are ready for an appointment.
7. **Add an observer (optional — Settings → Observer & Companion Mode):**
   - *Single device:* Enable **Include Observer Check-in**, optionally set a display label and observable indicators, then tap **Hand Off to Observer** on any daily check-in.
   - *Two devices:* Tap **Share Observer Setup (QR / Link)** on Primary and scan/paste it in **Standalone Observer Mode** on the observer's phone. Sync batches anytime with `.moodband` files or share a single day via QR/link. Optionally turn on **Companion Sync Reminder** (default 21 days) to send a `moodband://sync` link when it's time to request an updated export.

---

## Privacy & Data

- **100% on-device storage:** All logs, medications, and notes are stored locally in a SQLite database on your phone.
- **No accounts or cloud tracking:** Moodband has no cloud accounts, analytics trackers, or external uploads.
- **Serverless observer sharing:** Observer setup codes (`moodband://config`), single-day overrides (`moodband://obs`), sync requests (`moodband://sync`), and `.moodband` batch files are exchanged directly between devices via QR code or Android's share sheet—never through a Moodband server.
- **On-device Health Connect access:** When enabled, sleep data is read strictly on-device to display alongside your mood ratings.
- **Android Auto Backup:** Configured to work with Android Auto Backup and device-to-device transfer so your history moves with you when changing phones.

---

## Requirements & Building

- **Platform:** Android 8.0 (API 26) or higher (targets API 36).
- **Optional:** [Health Connect](https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata) if you use Health Connect sleep syncing.
- **Build from source:** Requires JDK 17 and the Android SDK. Run `./gradlew assembleDebug` (`gradlew.bat assembleDebug` on Windows) from the repository root.
