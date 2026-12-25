package org.cluestudy

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.cluestudy.data.ClueDao
import org.cluestudy.data.ClueEntity
import org.cluestudy.data.MetaEntity
import org.cluestudy.data.ResultEntity
import org.cluestudy.data.ResultRecorder
import org.cluestudy.ui.study.StudyViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudyViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    // ── Fakes ────────────────────────────────────────────────────────────────

    private fun clue(i: Int, round: String = "J") =
        ClueEntity("id$i", "Question $i", "Answer $i", "CATEGORY", "Topic", "$400", round, "2024-09-09")

    /** Returns clues in a rotating window, so each call hands out the next batch. */
    private class FakeClueDao(val clues: List<ClueEntity>, val temporary: Boolean) : ClueDao {
        var randomCalls = 0
        override suspend fun topics() = clues.map { it.canonicalTopic }.distinct()
        override suspend fun count(topic: String?, fromDate: String?) = clues.size
        override suspend fun random(topic: String?, fromDate: String?, limit: Int): List<ClueEntity> {
            val start = randomCalls++ * limit
            if (clues.isEmpty()) return emptyList()
            return (0 until minOf(limit, clues.size)).map { clues[(start + it) % clues.size] }
        }
        override suspend fun meta() = listOf(MetaEntity("temporary", temporary.toString()))
    }

    private class FakeRecorder : ResultRecorder {
        val results = mutableListOf<ResultEntity>()
        override suspend fun record(result: ResultEntity) { results += result }
    }

    private lateinit var dao: FakeClueDao
    private lateinit var recorder: FakeRecorder

    private fun TestScope.study(
        clues: List<ClueEntity> = (1..30).map { clue(it) },
        temporary: Boolean = false,
    ): StudyViewModel {
        dao = FakeClueDao(clues, temporary)
        recorder = FakeRecorder()
        var id = 0
        val vm = StudyViewModel(
            clues = dao,
            recorder = recorder,
            topic = null,
            fromDate = null,
            monotonicMs = { testScheduler.currentTime },
            wallClockMs = { 1_000_000L },
            newId = { "uuid${id++}" },
        )
        runCurrent() // load the pack and show the first clue
        return vm
    }

    private fun TestScope.passSeconds(n: Int) {
        advanceTimeBy(n * 1_000L)
        runCurrent()
    }

    // ── Tests ────────────────────────────────────────────────────────────────

    @Test
    fun firstClueGets15Seconds() = runTest(dispatcher) {
        val vm = study()
        val s = vm.state.value
        assertEquals("id1", s.current?.id)
        assertEquals(15, s.secondsLeft)
        assertFalse(s.revealed)
    }

    @Test
    fun finalJeopardyGets40Seconds() = runTest(dispatcher) {
        val vm = study(listOf(clue(1, round = "FJ")))
        assertEquals(40, vm.state.value.secondsLeft)
        assertEquals(40, vm.state.value.totalSeconds)
    }

    @Test
    fun countdownTicksOncePerSecond() = runTest(dispatcher) {
        val vm = study()
        passSeconds(4)
        assertEquals(11, vm.state.value.secondsLeft)
    }

    @Test
    fun timeoutRecordsExactlyOneMiss() = runTest(dispatcher) {
        val vm = study()
        vm.setTracking(true)
        passSeconds(15)
        val s = vm.state.value
        assertTrue(s.revealed)
        assertTrue(s.timedOut)
        assertEquals(1, s.failed)
        assertEquals(1, s.timeouts)
        assertEquals(1, recorder.results.size)
        assertFalse(recorder.results.single().passed)
        assertEquals(15_000, recorder.results.single().responseMs)

        passSeconds(60) // nothing else happens while the answer is showing
        assertEquals(1, vm.state.value.failed)
        assertEquals(1, recorder.results.size)
    }

    @Test
    fun gradingIsIgnoredAfterTimeoutAndNextMovesOn() = runTest(dispatcher) {
        val vm = study()
        vm.setTracking(true)
        passSeconds(15)
        vm.grade(true)
        runCurrent()
        assertEquals(0, vm.state.value.passed)
        assertEquals("id1", vm.state.value.current?.id)

        vm.next()
        runCurrent()
        assertEquals("id2", vm.state.value.current?.id)
        assertEquals(15, vm.state.value.secondsLeft)
        assertEquals(1, recorder.results.size)
    }

    @Test
    fun pauseFreezesTheCountdown() = runTest(dispatcher) {
        val vm = study()
        passSeconds(5)
        vm.togglePause()
        passSeconds(30)
        assertTrue(vm.state.value.paused)
        assertEquals(10, vm.state.value.secondsLeft)
        assertFalse(vm.state.value.revealed)

        vm.togglePause()
        passSeconds(10)
        assertTrue(vm.state.value.timedOut)
    }

    @Test
    fun goingToTheBackgroundPauses() = runTest(dispatcher) {
        val vm = study()
        passSeconds(2)
        vm.onBackgrounded()
        passSeconds(20)
        assertTrue(vm.state.value.paused)
        assertEquals(13, vm.state.value.secondsLeft)
    }

    @Test
    fun revealIsBlockedWhilePaused() = runTest(dispatcher) {
        val vm = study()
        vm.togglePause()
        vm.reveal()
        assertFalse(vm.state.value.revealed)
    }

    @Test
    fun gradeRecordsResponseTimeWithoutPauses() = runTest(dispatcher) {
        val vm = study()
        vm.setTracking(true)
        passSeconds(3)
        vm.togglePause()
        passSeconds(10)
        vm.togglePause()
        passSeconds(2)
        vm.reveal()
        passSeconds(5) // reading the answer doesn't count either
        vm.grade(true)
        runCurrent()

        val r = recorder.results.single()
        assertTrue(r.passed)
        assertEquals(5_000, r.responseMs)
        assertEquals("id1", r.clueId)
        assertEquals("Topic", r.canonicalTopic)
        assertEquals("CATEGORY", r.jeopardyCategory)
        assertEquals("uuid0", r.clientUuid)
        assertFalse(r.synced)

        val s = vm.state.value
        assertEquals(1, s.passed)
        assertEquals("id2", s.current?.id)
        assertEquals(15, s.secondsLeft)
    }

    @Test
    fun practiceModeRecordsNothing() = runTest(dispatcher) {
        val vm = study()
        vm.reveal()
        vm.grade(false)
        runCurrent()
        assertEquals(1, vm.state.value.failed)
        assertTrue(recorder.results.isEmpty())
    }

    @Test
    fun temporaryPackHidesTrackingAndRecordsNothing() = runTest(dispatcher) {
        val vm = study(temporary = true)
        vm.setTracking(true)
        assertFalse(vm.state.value.trackingAvailable)
        assertFalse(vm.state.value.tracking)
        passSeconds(15)
        assertEquals(1, vm.state.value.failed)
        assertTrue(recorder.results.isEmpty())
    }

    @Test
    fun queueRefillsWhenFewerThanFiveLeft() = runTest(dispatcher) {
        val vm = study()
        assertEquals(1, dao.randomCalls)
        repeat(15) { vm.reveal(); vm.grade(true); runCurrent() } // 16th clue showing, 4 queued
        assertEquals(2, dao.randomCalls)
        assertEquals("id16", vm.state.value.current?.id)
    }

    @Test
    fun cluesDoNotRepeatAndSessionFinishesWhenAllAreSeen() = runTest(dispatcher) {
        val vm = study((1..3).map { clue(it) })
        val shown = mutableListOf<String>()
        repeat(3) {
            shown += vm.state.value.current!!.id
            vm.reveal(); vm.grade(true); runCurrent()
        }
        assertEquals(listOf("id1", "id2", "id3"), shown)
        assertTrue(vm.state.value.finished)
        assertNull(vm.state.value.current)
    }

    @Test
    fun noMatchingCluesShowsEmpty() = runTest(dispatcher) {
        val vm = study(emptyList())
        assertTrue(vm.state.value.empty)
        assertNull(vm.state.value.current)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun newClueResetsRevealAndTimer() = runTest(dispatcher) {
        val vm = study()
        passSeconds(6)
        vm.reveal()
        vm.grade(false)
        runCurrent()
        val s = vm.state.value
        assertNotEquals("id1", s.current?.id)
        assertFalse(s.revealed)
        assertFalse(s.timedOut)
        assertEquals(15, s.secondsLeft)
    }
}
