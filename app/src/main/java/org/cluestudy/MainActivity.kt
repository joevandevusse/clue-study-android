package org.cluestudy

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.cluestudy.ui.study.StudyScreen
import org.cluestudy.ui.study.StudyViewModel
import org.cluestudy.ui.theme.ClueStudyTheme
import org.cluestudy.ui.topics.TopicPickerScreen
import org.cluestudy.ui.topics.TopicPickerViewModel

private const val TOPICS = "topics"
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
        enableEdgeToEdge()
        val app = application as ClueStudyApp
        setContent {
            ClueStudyTheme {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = TOPICS) {
                    composable(TOPICS) {
                        val vm: TopicPickerViewModel =
                            viewModel(factory = TopicPickerViewModel.factory(app.clueDb.clues()))
                        TopicPickerScreen(vm, onStart = { topic, season ->
                            nav.navigate(studyRoute(topic.topic, season.fromDate))
                        })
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
                        StudyScreen(vm, onExit = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}
