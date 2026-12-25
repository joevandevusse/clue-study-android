package org.cluestudy.ui.topics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cluestudy.data.ClueDao
import org.cluestudy.model.ALL_TOPICS
import org.cluestudy.model.DEFAULT_SEASON
import org.cluestudy.model.PackInfo
import org.cluestudy.model.SeasonOption
import org.cluestudy.model.TopicOption
import org.cluestudy.model.topicOptions

data class TopicPickerState(
    val loading: Boolean = true,
    val error: String? = null,
    val pack: PackInfo? = null,
    val topics: List<TopicOption> = emptyList(),
    val topic: TopicOption = ALL_TOPICS,
    val season: SeasonOption = DEFAULT_SEASON,
    /** Clues matching the current topic and season; null while counting. */
    val matching: Int? = null,
)

class TopicPickerViewModel(private val dao: ClueDao) : ViewModel() {

    private val _state = MutableStateFlow(TopicPickerState())
    val state: StateFlow<TopicPickerState> = _state.asStateFlow()

    private var countJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                // The first query opens the pack, copying it from assets on first launch.
                val pack = PackInfo.from(dao.meta())
                val topics = topicOptions(dao.topics())
                _state.update { it.copy(loading = false, pack = pack, topics = topics) }
                refreshCount()
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: e.toString()) }
            }
        }
    }

    fun selectTopic(topic: TopicOption) {
        _state.update { it.copy(topic = topic) }
        refreshCount()
    }

    fun selectSeason(season: SeasonOption) {
        _state.update { it.copy(season = season) }
        refreshCount()
    }

    private fun refreshCount() {
        countJob?.cancel()
        val s = _state.value
        _state.update { it.copy(matching = null) }
        countJob = viewModelScope.launch {
            val n = dao.count(s.topic.topic, s.season.fromDate)
            _state.update { it.copy(matching = n) }
        }
    }

    companion object {
        fun factory(dao: ClueDao): ViewModelProvider.Factory = viewModelFactory {
            initializer { TopicPickerViewModel(dao) }
        }
    }
}
