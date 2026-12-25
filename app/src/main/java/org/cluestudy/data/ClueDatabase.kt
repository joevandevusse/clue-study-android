package org.cluestudy.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The bundled clue pack, opened from assets/clues.db.
 *
 * `version` must equal PACK_FORMAT in export_clue_pack.py: the script writes it
 * to SQLite's user_version, which Room reads as the database version.
 */
@Database(entities = [ClueEntity::class, MetaEntity::class], version = 1, exportSchema = false)
abstract class ClueDatabase : RoomDatabase() {

    abstract fun clues(): ClueDao

    companion object {
        private const val ASSET = "clues.db"
        private const val PREFIX = "clues-"

        /**
         * Room copies the asset only when the database file doesn't exist yet,
         * so the on-device copy is named after the pack's hash. A build with a
         * new pack opens a new file, and copies of older packs are deleted.
         * Results will live in a separate database, so this never touches them.
         */
        fun open(context: Context, packId: String): ClueDatabase {
            val name = "$PREFIX$packId.db"
            context.databaseList()
                .filter { it.startsWith(PREFIX) && it.endsWith(".db") && it != name }
                .forEach { context.deleteDatabase(it) }
            return Room.databaseBuilder(context, ClueDatabase::class.java, name)
                .createFromAsset(ASSET)
                .build()
        }
    }
}
