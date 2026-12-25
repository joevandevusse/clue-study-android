package org.cluestudy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import org.cluestudy.ui.theme.ClueStudyTheme
import org.cluestudy.ui.topics.TopicPickerScreen
import org.cluestudy.ui.topics.TopicPickerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ClueStudyApp
        setContent {
            ClueStudyTheme {
                val vm: TopicPickerViewModel =
                    viewModel(factory = TopicPickerViewModel.factory(app.clueDb.clues()))
                TopicPickerScreen(vm)
            }
        }
    }
}
