package org.cluestudy.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One graded clue, recorded only in Tracking mode. The shape matches what
 * sync sends to ClueApi (POST /api/stats/batch).
 */
@Entity(tableName = "results", indices = [Index("synced")])
data class ResultEntity(
    /** Random UUID; lets the server ignore a result it has already received. */
    @PrimaryKey @ColumnInfo(name = "client_uuid") val clientUuid: String,
    @ColumnInfo(name = "clue_id") val clueId: String,
    @ColumnInfo(name = "canonical_topic") val canonicalTopic: String,
    @ColumnInfo(name = "jeopardy_category") val jeopardyCategory: String,
    val passed: Boolean,
    /** Time from the clue appearing to reveal or timeout, not counting pauses. */
    @ColumnInfo(name = "response_ms") val responseMs: Int,
    /** Wall-clock time, epoch milliseconds. */
    @ColumnInfo(name = "recorded_at") val recordedAt: Long,
    val synced: Boolean = false,
)

@Dao
interface ResultDao {
    @Insert
    suspend fun insert(result: ResultEntity)

    @Query("SELECT COUNT(*) FROM results WHERE synced = 0")
    suspend fun unsyncedCount(): Int

    @Query("SELECT COUNT(*) FROM results WHERE synced = 0")
    fun unsyncedCountFlow(): Flow<Int>

    /** Oldest first. */
    @Query("SELECT * FROM results WHERE synced = 0 ORDER BY recorded_at LIMIT :limit")
    suspend fun unsynced(limit: Int): List<ResultEntity>

    @Query("UPDATE results SET synced = 1 WHERE client_uuid IN (:clientUuids)")
    suspend fun markSynced(clientUuids: List<String>)
}

/**
 * Kept in its own file, apart from the clue pack, so replacing the pack can
 * never touch results. Uninstalling the app does delete it, so sync first.
 */
@Database(entities = [ResultEntity::class], version = 1, exportSchema = true)
abstract class ResultsDatabase : RoomDatabase() {
    abstract fun results(): ResultDao

    companion object {
        fun open(context: Context): ResultsDatabase =
            Room.databaseBuilder(context, ResultsDatabase::class.java, "results.db").build()
    }
}

/** Where the study screen sends results; a fake replaces it in tests. */
fun interface ResultRecorder {
    suspend fun record(result: ResultEntity)
}

class RoomResultRecorder(private val dao: ResultDao) : ResultRecorder {
    override suspend fun record(result: ResultEntity) = dao.insert(result)
}
