package org.cluestudy.data

import androidx.room.Dao
import androidx.room.Query

/** Read-only queries over the bundled clue pack. A null filter means "any". */
@Dao
interface ClueDao {

    @Query("SELECT DISTINCT canonical_topic FROM clues ORDER BY canonical_topic")
    suspend fun topics(): List<String>

    @Query(
        """
        SELECT COUNT(*) FROM clues
        WHERE (:topic IS NULL OR canonical_topic = :topic)
          AND (:fromDate IS NULL OR game_date >= :fromDate)
        """
    )
    suspend fun count(topic: String?, fromDate: String?): Int

    @Query(
        """
        SELECT * FROM clues
        WHERE (:topic IS NULL OR canonical_topic = :topic)
          AND (:fromDate IS NULL OR game_date >= :fromDate)
        ORDER BY RANDOM() LIMIT :limit
        """
    )
    suspend fun random(topic: String?, fromDate: String?, limit: Int): List<ClueEntity>

    @Query("SELECT * FROM meta")
    suspend fun meta(): List<MetaEntity>
}
