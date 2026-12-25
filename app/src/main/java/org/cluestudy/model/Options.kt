package org.cluestudy.model

import org.cluestudy.data.MetaEntity

/** Earliest air date to include; null means every season. Same choices as the web app. */
data class SeasonOption(val label: String, val fromDate: String?)

val SEASON_OPTIONS = listOf(
    SeasonOption("All seasons", null),
    SeasonOption("Season 30+ (2013)", "2013-09-09"),
    SeasonOption("Season 35+ (2018)", "2018-09-24"),
    SeasonOption("Season 38+ (2021)", "2021-09-13"),
    SeasonOption("Season 40+ (2023)", "2023-09-11"),
)

val DEFAULT_SEASON = SEASON_OPTIONS[1]

/** A topic to study; `topic == null` means every topic. */
data class TopicOption(val label: String, val topic: String?)

val ALL_TOPICS = TopicOption("All Topics", null)

/** The topic a temporary pack gives every clue (see export_clue_pack.py --no-topics). */
const val PLACEHOLDER_TOPIC = "All topics"

/** All Topics first, then the pack's topics A to Z, leaving out the placeholder. */
fun topicOptions(packTopics: List<String>): List<TopicOption> =
    listOf(ALL_TOPICS) + packTopics
        .filter { it != PLACEHOLDER_TOPIC }
        .distinct()
        .sorted()
        .map { TopicOption(it, it) }

/** What the pack's meta table says about it. */
data class PackInfo(
    val temporary: Boolean,
    val rowCount: Int,
    val fromDate: String?,
    val builtAt: String?,
) {
    companion object {
        fun from(meta: List<MetaEntity>): PackInfo {
            val m = meta.associate { it.key to it.value }
            return PackInfo(
                temporary = m["temporary"] == "true",
                rowCount = m["row_count"]?.toIntOrNull() ?: 0,
                fromDate = m["from_date"],
                builtAt = m["built_at"],
            )
        }
    }
}
