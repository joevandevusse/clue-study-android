package org.cluestudy

import android.app.Application
import org.cluestudy.data.ClueDatabase
import org.cluestudy.data.ResultRecorder
import org.cluestudy.data.ResultsDatabase
import org.cluestudy.data.RoomResultRecorder
import org.cluestudy.sync.HttpSyncApi
import org.cluestudy.sync.PrefsSyncSettings
import org.cluestudy.sync.SyncSettings
import org.cluestudy.sync.SyncWorker
import org.cluestudy.sync.Syncer

/** Holds the app's single instances; dependencies are wired by hand for now. */
class ClueStudyApp : Application() {
    val clueDb: ClueDatabase by lazy { ClueDatabase.open(this, BuildConfig.CLUE_PACK_ID) }
    val resultsDb: ResultsDatabase by lazy { ResultsDatabase.open(this) }
    val recorder: ResultRecorder by lazy { RoomResultRecorder(resultsDb.results()) }
    val syncSettings: SyncSettings by lazy { PrefsSyncSettings(this) }
    val syncer: Syncer by lazy { Syncer(resultsDb.results(), HttpSyncApi(), syncSettings) }

    override fun onCreate() {
        super.onCreate()
        SyncWorker.schedule(this)
    }
}
