package org.cluestudy.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * These match the tables written by ClueStorer/pipeline/export_clue_pack.py
 * exactly. Room checks the bundled file against them when it first opens it,
 * so a column name, type, NOT NULL or index that differs makes the app fail to
 * open the pack. Change both sides together.
 */

@Entity(
    tableName = "clues",
    indices = [Index(name = "idx_clues_topic_date", value = ["canonical_topic", "game_date"])],
)
data class ClueEntity(
    @PrimaryKey val id: String,
    /** The response, hidden until the reveal ("the Caspian Sea"). */
    val question: String,
    /** The clue that's read out, shown first. */
    val answer: String,
    val category: String,
    @ColumnInfo(name = "canonical_topic") val canonicalTopic: String,
    @ColumnInfo(name = "clue_value") val clueValue: String?,
    /** "J", "DJ" or "FJ", as stored in clues_java. */
    val round: String?,
    /** Air date, YYYY-MM-DD. */
    @ColumnInfo(name = "game_date") val gameDate: String?,
)

@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
