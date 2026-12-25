package org.cluestudy

import android.app.Application
import org.cluestudy.data.ClueDatabase
import org.cluestudy.data.ResultRecorder
import org.cluestudy.data.ResultsDatabase
import org.cluestudy.data.RoomResultRecorder

/** Holds the app's single instances; dependencies are wired by hand for now. */
class ClueStudyApp : Application() {
    val clueDb: ClueDatabase by lazy { ClueDatabase.open(this, BuildConfig.CLUE_PACK_ID) }
    val resultsDb: ResultsDatabase by lazy { ResultsDatabase.open(this) }
    val recorder: ResultRecorder by lazy { RoomResultRecorder(resultsDb.results()) }
}
