package org.cluestudy

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.cluestudy.model.PackInfo
import org.cluestudy.sync.SyncWorker
import org.cluestudy.ui.study.StudyScreen
import org.cluestudy.ui.study.StudyViewModel
import org.cluestudy.ui.sync.SettingsScreen
import org.cluestudy.ui.sync.SyncViewModel
import org.cluestudy.ui.theme.ClueStudyTheme
import org.cluestudy.ui.topics.TopicPickerScreen
import org.cluestudy.ui.topics.TopicPickerViewModel

private const val TOPICS = "topics"
private const val SETTINGS = "settings"
private const val STUDY = "study?topic={topic}&from={from}"

/** null topic = All Topics; null from = all seasons. */
private fun studyRoute(topic: String?, fromDate: String?): String {
    val params = listOfNotNull(
        topic?.let { "topic=${Uri.encode(it)}" },
        fromDate?.let { "from=${Uri.encode(it)}" },
    )
    return if (params.isEmpty()) "study" else "study?" + params.joinToString("&")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the system bar icons must be light whatever the phone's theme.
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val app = application as ClueStudyApp
        setContent {
            ClueStudyTheme {
                // Belongs to the activity, so the topic and settings screens share it.
                val sync: SyncViewModel = viewModel(
                    factory = SyncViewModel.factory(app.resultsDb.results(), app.syncSettings, app.syncer),
                )
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = TOPICS) {
                    composable(TOPICS) {
                        val vm: TopicPickerViewModel =
                            viewModel(factory = TopicPickerViewModel.factory(app.clueDb.clues()))
                        TopicPickerScreen(vm, sync, onSettings = { nav.navigate(SETTINGS) }, onStart = { topic, season ->
                            nav.navigate(studyRoute(topic.topic, season.fromDate))
                        })
                    }
                    composable(SETTINGS) {
                        val pack by produceState<PackInfo?>(null) {
                            value = runCatching { PackInfo.from(app.clueDb.clues().meta()) }.getOrNull()
                        }
                        SettingsScreen(sync, pack, BuildConfig.VERSION_NAME, onExit = { nav.popBackStack() })
                    }
                    composable(
                        STUDY,
                        arguments = listOf(
                            navArgument("topic") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("from") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { entry ->
                        val topic = entry.arguments?.getString("topic")
                        val from = entry.arguments?.getString("from")
                        // Scoped to this screen: leaving it ends the session and its timer.
                        val vm: StudyViewModel = viewModel(
                            factory = StudyViewModel.factory(app.clueDb.clues(), app.recorder, topic, from),
                        )
                        // The session is over, however the screen was left.
                        DisposableEffect(Unit) { onDispose { SyncWorker.syncSoon(app) } }
                        StudyScreen(vm, onExit = { nav.popBackStack() })
                    }
                }
            }
        }
    }
    override fun onStart() {
        super.onStart()
        SyncWorker.syncSoon(this)
    }

    override fun onStop() {
        super.onStop()
        SyncWorker.syncSoon(this)
    }
}
