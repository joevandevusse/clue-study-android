package org.cluestudy

import android.app.Application
import org.cluestudy.data.ClueDatabase

/** Holds the app's single instances; dependencies are wired by hand for now. */
class ClueStudyApp : Application() {
    val clueDb: ClueDatabase by lazy { ClueDatabase.open(this, BuildConfig.CLUE_PACK_ID) }
}
