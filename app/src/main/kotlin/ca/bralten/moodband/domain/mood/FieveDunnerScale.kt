package ca.bralten.moodband.domain.mood

data class FieveDunnerAnchor(
  val score: Int,
  val title: String,
  val calibrationHint: String,
)

object FieveDunnerScale {
  const val MIN_SCORE = 0
  const val MAX_SCORE = 100
  const val NORMAL_RANGE_MIN = 45
  const val NORMAL_RANGE_MAX = 55

  val anchors: List<FieveDunnerAnchor> = listOf(
    FieveDunnerAnchor(
      score = 100,
      title = "Medical emergency (Mania)",
      calibrationHint = "Severe manic crisis requiring immediate medical attention; extreme agitation, psychosis, or unsafe behavior.",
    ),
    FieveDunnerAnchor(
      score = 90,
      title = "Extreme elation",
      calibrationHint = "Markedly impaired judgment, racing thoughts, minimal sleep need, pressured speech, or grandiosity.",
    ),
    FieveDunnerAnchor(
      score = 80,
      title = "Severe elation",
      calibrationHint = "High energy, distractibility, impulsive decisions, and noticeable interference with work or relationships.",
    ),
    FieveDunnerAnchor(
      score = 70,
      title = "Moderate elation",
      calibrationHint = "Clear hypomanic elevation: unusually driven, talkative, confident, or restless with reduced sleep.",
    ),
    FieveDunnerAnchor(
      score = 60,
      title = "Mildly elevated mood",
      calibrationHint = "Subtle upswing: noticeably energetic, optimistic, or productive above your usual baseline.",
    ),
    FieveDunnerAnchor(
      score = 50,
      title = "Mood is within normal range (45–55)",
      calibrationHint = "Euthymic baseline: emotionally balanced, steady energy, and typical daily functioning.",
    ),
    FieveDunnerAnchor(
      score = 40,
      title = "Mildly depressed mood",
      calibrationHint = "Subtle downswing: lower motivation, mild fatigue, or dampened mood while still managing routines.",
    ),
    FieveDunnerAnchor(
      score = 30,
      title = "Moderate depression",
      calibrationHint = "Persistent sadness or flatness, reduced pleasure, slowed pace, and effortful daily tasks.",
    ),
    FieveDunnerAnchor(
      score = 20,
      title = "Severe depression",
      calibrationHint = "Heavy hopelessness or numbness, major sleep/appetite disruption, and difficulty completing basic tasks.",
    ),
    FieveDunnerAnchor(
      score = 10,
      title = "Extreme depression",
      calibrationHint = "Incapacitating distress, profound withdrawal, or inability to sustain daily self-care.",
    ),
    FieveDunnerAnchor(
      score = 0,
      title = "Medical emergency (Depression)",
      calibrationHint = "Acute depressive crisis or thoughts of self-harm requiring immediate clinical or emergency support.",
    ),
  )

  fun anchorForScore(anchorScore: Int): FieveDunnerAnchor? =
    anchors.firstOrNull { it.score == anchorScore }

  fun allowedOffsetsForAnchor(anchor: Int): IntRange {
    return when (anchor) {
      MAX_SCORE -> -5..0
      MIN_SCORE -> 0..5
      else -> -5..5
    }
  }

  fun computeScore(anchor: Int, offset: Int): Int {
    val allowed = allowedOffsetsForAnchor(anchor)
    val clampedOffset = offset.coerceIn(allowed.first, allowed.last)
    return (anchor + clampedOffset).coerceIn(MIN_SCORE, MAX_SCORE)
  }

  fun nearestAnchorAndOffset(score: Int): Pair<Int, Int> {
    val clamped = score.coerceIn(MIN_SCORE, MAX_SCORE)
    val anchor = ((clamped + 5) / 10) * 10
    val offset = (clamped - anchor).coerceIn(
      allowedOffsetsForAnchor(anchor).first,
      allowedOffsetsForAnchor(anchor).last,
    )
    return anchor to offset
  }

  fun isValidTransientHigh(baseline: Int, candidate: Int): Boolean {
    return candidate in (baseline + 1)..MAX_SCORE
  }

  fun isValidTransientLow(baseline: Int, candidate: Int): Boolean {
    return candidate in MIN_SCORE until baseline
  }

  fun reconcileTransients(
    baseline: Int?,
    transientHigh: Int?,
    transientLow: Int?,
  ): Pair<Int?, Int?> {
    if (baseline == null) return null to null
    val validHigh = transientHigh?.takeIf { isValidTransientHigh(baseline, it) }
    val validLow = transientLow?.takeIf { isValidTransientLow(baseline, it) }
    return validHigh to validLow
  }

  fun describeScore(score: Int): String {
    val (anchor, _) = nearestAnchorAndOffset(score)
    return anchorForScore(anchor)?.title ?: "Mood $score"
  }
}
