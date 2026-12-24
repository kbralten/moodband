# Moodband

Moodband is a private, offline-first Android app for tracking daily mood using the **Fieve-Dunner mood scale (0–100)**, intraday mood swings, medications, sleep, and optional symptom indicators. Everything stays on your phone, and you can export clean, clinician-ready PDF reports whenever you want to share your history.

---

## Features

### Fieve-Dunner Mood Check-Ins
- **Two-step 0–100 scoring:** Pick a Fieve-Dunner anchor (from `0` Medical emergency – Depression through `50` Normal range `45–55` up to `100` Medical emergency – Mania) with built-in calibration hints, then fine-tune with a ±5 offset.
- **Intraday transients ("But Sometimes"):** Optionally log a temporary **High** (above baseline) and/or **Low** (below baseline) for days with notable swings.
- **Daily context note:** Record triggers, stressors, energy, or other notes alongside your score.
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

### History Calendar
- Browse month by month to see your logged days at a glance.
- Tap any date on the calendar to review, edit, or backfill an entry.

### Insights & Mood Band Charts
- View your data over **7D**, **30D**, **90D**, **1Y**, or **All Time**.
- Explore the interactive **Mood Band & Correlations** timeline chart—tap any point to inspect that day.
- Review summary statistics including **Mean Baseline**, **Range (Low–High)**, **Transient swings**, **Medication Adherence**, **Average Sleep Duration** (with Health Connect stage counts), and **Orthogonal Indicator** frequencies.

### Clinician PDF Reports
- Generate formatted PDF reports for **Monthly**, **Yearly**, or **All-Time** ranges.
- Each report includes summary statistics, Mood Band & Trend charts, active orthogonal indicators, and a chronological table of scores, transients, snapshotted medications, sleep, and notes.
- Share directly via Android's share sheet.

### Reminders & Personalization
- Optional **Daily Mood Check-in** and **Morning Sleep Check-in** notifications (automatically rescheduled after device restarts or time zone changes).
- Optional **Material You** dynamic color theming that adapts to your wallpaper.
- Unsaved-changes prompts help prevent losing edits when switching dates or leaving a screen.

---

## Using Moodband

1. **Configure your basics (Settings):** Choose your **Overnight Cutoff**, pick a **Sleep Tracking Mode** (Disabled, Manual Entry, or Health Connect), and optionally turn on check-in reminders.
2. **Add your medications (Settings → Medications Master List):** Add any scheduled or PRN medications so they appear automatically on future check-ins.
3. **Choose optional indicators (Settings → Orthogonal Indicators):** Enable any upward activation or downward distress indicators you want to track alongside your mood score.
4. **Log daily (Log tab):** Select your baseline mood, add optional intraday highs/lows, mark medications, enter or sync sleep, tap any active indicators (`1–3`), and add a daily note. Tap **Save Entry**.
5. **Review & backfill (History tab):** Use the calendar to view past entries or fill in missed days.
6. **Spot trends & share (Insights tab):** Filter by time range, inspect the timeline chart and stats, and tap **Export Clinician PDF Report** when you are ready for an appointment.

---

## Privacy & Data

- **100% on-device storage:** All logs, medications, and notes are stored locally in a SQLite database on your phone.
- **No accounts or cloud tracking:** Moodband has no cloud accounts, analytics trackers, or external uploads.
- **On-device Health Connect access:** When enabled, sleep data is read strictly on-device to display alongside your mood ratings.
- **Android Auto Backup:** Configured to work with Android Auto Backup and device-to-device transfer so your history moves with you when changing phones.

---

## Requirements & Building

- **Platform:** Android 8.0 (API 26) or higher (targets API 36).
- **Optional:** [Health Connect](https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata) if you use Health Connect sleep syncing.
- **Build from source:** Requires JDK 17 and the Android SDK. Run `./gradlew assembleDebug` (`gradlew.bat assembleDebug` on Windows) from the repository root.
