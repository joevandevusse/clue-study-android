package org.cluestudy.ui.study

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.cluestudy.data.ClueDao
import org.cluestudy.data.ClueEntity
import org.cluestudy.data.ResultEntity
import org.cluestudy.data.ResultRecorder
import org.cluestudy.model.ALL_TOPICS
import org.cluestudy.model.PackInfo
import org.cluestudy.model.secondsFor

data class StudyState(
    val topicLabel: String,
    val loading: Boolean = true,
    val error: String? = null,
    /** Nothing matched the topic and season at all. */
    val empty: Boolean = false,
    /** Every matching clue has been shown this session. */
    val finished: Boolean = false,

    val current: ClueEntity? = null,
    val revealed: Boolean = false,
    /** The countdown ran out; already counted as a miss. */
    val timedOut: Boolean = false,
    val paused: Boolean = false,
    val secondsLeft: Int = 0,
    val totalSeconds: Int = 0,

    /** False for a temporary pack: its clue IDs won't match the real database. */
    val trackingAvailable: Boolean = false,
    val tracking: Boolean = false,
    val passed: Int = 0,
    val failed: Int = 0,
    /** Goes up on each timeout, so the screen can vibrate once per timeout. */
    val timeouts: Int = 0,
    val saveError: String? = null,
)

/**
 * Study session logic, kept out of the UI so it can be tested with virtual time.
 * Mirrors the web app's StudyMode.tsx: a queue of random clues refilled from the
 * pack, a countdown per clue, reveal, then Miss / Got it.
 */
class StudyViewModel(
    private val clues: ClueDao,
    private val recorder: ResultRecorder,
    private val topic: String?,
    private val fromDate: String?,
    private val monotonicMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _state = MutableStateFlow(StudyState(topicLabel = topic ?: ALL_TOPICS.label))
    val state: StateFlow<StudyState> = _state.asStateFlow()

    private val queue = ArrayDeque<ClueEntity>()
    /** IDs already queued or shown this session, so a clue doesn't repeat. */
    private val seen = HashSet<String>()

    private var timerJob: Job? = null
    private var refillJob: Job? = null

    // Time the current clue has been on screen and unpaused.
    private var activeMs = 0L
    private var runningSince: Long? = null
    private var responseMs = 0

    init {
        viewModelScope.launch {
            try {
                val pack = PackInfo.from(clues.meta())
                _state.update { it.copy(trackingAvailable = !pack.temporary) }
                fill()
                if (queue.isEmpty()) {
                    _state.update { it.copy(loading = false, empty = true) }
                } else {
                    _state.update { it.copy(loading = false) }
                    advance()
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: e.toString()) }
            }
        }
    }

    // ── User actions ─────────────────────────────────────────────────────────

    fun reveal() {
        val s = _state.value
        if (s.current == null || s.revealed || s.paused) return
        stopTimer()
        responseMs = activeMs.toInt()
        _state.update { it.copy(revealed = true) }
    }

    /** Miss / Got it, after a reveal. After a timeout the miss is already counted: use [next]. */
    fun grade(passed: Boolean) {
        val s = _state.value
        val clue = s.current ?: return
        if (!s.revealed || s.timedOut) return
        record(clue, passed)
        _state.update {
            if (passed) it.copy(passed = it.passed + 1) else it.copy(failed = it.failed + 1)
        }
        advance()
    }

    /** Moves on after a timeout. */
    fun next() {
        if (_state.value.timedOut) advance()
    }

    fun togglePause() {
        val s = _state.value
        if (s.current == null || s.revealed) return
        if (s.paused) {
            _state.update { it.copy(paused = false) }
            startTimer()
        } else {
            stopTimer()
            _state.update { it.copy(paused = true) }
        }
    }

    /** The app went to the background: pause a running countdown. */
    fun onBackgrounded() {
        val s = _state.value
        if (s.current != null && !s.revealed && !s.paused) togglePause()
    }

    fun setTracking(on: Boolean) {
        if (_state.value.trackingAvailable) _state.update { it.copy(tracking = on) }
    }

    // ── Queue ────────────────────────────────────────────────────────────────

    private suspend fun fill() {
        clues.random(topic, fromDate, BATCH_SIZE)
            .filter { seen.add(it.id) }
            .forEach(queue::addLast)
    }

    private fun advance() {
        stopTimer()
        val next = queue.removeFirstOrNull()
        if (next == null) {
            val pending = refillJob
            if (pending != null && pending.isActive) {
                _state.update { it.copy(current = null, loading = true) }
                viewModelScope.launch {
                    pending.join()
                    _state.update { it.copy(loading = false) }
                    advance()
                }
            } else {
                _state.update { it.copy(current = null, revealed = false, finished = true) }
            }
            return
        }

        val total = secondsFor(next.round)
        activeMs = 0
        responseMs = 0
        _state.update {
            it.copy(
                current = next,
                revealed = false,
                timedOut = false,
                paused = false,
                secondsLeft = total,
                totalSeconds = total,
                finished = false,
            )
        }
        startTimer()

        if (queue.size < REFILL_BELOW && refillJob?.isActive != true) {
            refillJob = viewModelScope.launch { fill() }
        }
    }

    // ── Timer ────────────────────────────────────────────────────────────────

    private fun startTimer() {
        timerJob?.cancel()
        runningSince = monotonicMs()
        timerJob = viewModelScope.launch {
            while (_state.value.secondsLeft > 0) {
                delay(1_000)
                _state.update { it.copy(secondsLeft = it.secondsLeft - 1) }
            }
            onTimeout()
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        runningSince?.let { activeMs += monotonicMs() - it }
        runningSince = null
    }

    private fun onTimeout() {
        val s = _state.value
        val clue = s.current ?: return
        if (s.revealed) return
        stopTimer()
        responseMs = activeMs.toInt()
        _state.update {
            it.copy(revealed = true, timedOut = true, failed = it.failed + 1, timeouts = it.timeouts + 1)
        }
        record(clue, passed = false)
    }

    // ── Results ──────────────────────────────────────────────────────────────

    private fun record(clue: ClueEntity, passed: Boolean) {
        val s = _state.value
        if (!s.trackingAvailable || !s.tracking) return
        val result = ResultEntity(
            clientUuid = newId(),
            clueId = clue.id,
            canonicalTopic = clue.canonicalTopic,
            jeopardyCategory = clue.category,
            passed = passed,
            responseMs = responseMs,
            recordedAt = wallClockMs(),
        )
        viewModelScope.launch {
            try {
                recorder.record(result)
            } catch (e: Exception) {
                _state.update { it.copy(saveError = "Couldn't save a result: ${e.message ?: e}") }
            }
        }
    }

    companion object {
        const val BATCH_SIZE = 20
        /** Fetch more clues when fewer than this many are queued, as the web app does. */
        const val REFILL_BELOW = 5

        fun factory(
            clues: ClueDao,
            recorder: ResultRecorder,
            topic: String?,
            fromDate: String?,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { StudyViewModel(clues, recorder, topic, fromDate) }
        }
    }
}
