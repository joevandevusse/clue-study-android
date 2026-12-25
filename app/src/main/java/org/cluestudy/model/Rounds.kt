package org.cluestudy.model

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** About 10 seconds to read the clue plus 5 to respond. */
const val CLUE_SECONDS = 15

/** About 10 seconds to read the clue plus the show's 30-second think music. */
const val FINAL_JEOPARDY_SECONDS = 40

/** Rounds are stored as J, DJ and FJ; the long form is accepted too, just in case. */
fun isFinalJeopardy(round: String?): Boolean = round == "FJ" || round == "Final Jeopardy!"

fun secondsFor(round: String?): Int = if (isFinalJeopardy(round)) FINAL_JEOPARDY_SECONDS else CLUE_SECONDS

fun roundLabel(round: String?): String = when (round) {
    "J" -> "Jeopardy!"
    "DJ" -> "Double Jeopardy!"
    "FJ" -> "Final Jeopardy!"
    null -> ""
    else -> round
}

/** "$800", or "Final Jeopardy" where the round has no board value. */
fun valueLabel(round: String?, clueValue: String?): String =
    if (isFinalJeopardy(round)) "Final Jeopardy" else clueValue.orEmpty()

private val AIR_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** "Dec 3, 2024" from "2024-12-03"; the raw text if it doesn't parse. */
fun airDateLabel(gameDate: String?): String =
    gameDate?.let { runCatching { LocalDate.parse(it).format(AIR_DATE) }.getOrDefault(it) }.orEmpty()
