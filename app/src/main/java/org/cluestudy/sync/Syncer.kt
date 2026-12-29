package org.cluestudy.sync

import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.cluestudy.data.ResultDao

sealed interface SyncOutcome {
    /** [sent] is 0 when there was nothing waiting. */
    data class Done(val sent: Int) : SyncOutcome
    data object NotSetUp : SyncOutcome
    /** Away from home, or the computer or ClueApi isn't running. Worth trying later. */
    data object Unreachable : SyncOutcome
    data class Failed(val message: String) : SyncOutcome
}

/**
 * Sends unsynced results to ClueApi. A result is marked synced only once the server
 * says it's stored, and the server ignores repeats, so stopping anywhere is safe.
 */
class Syncer(
    private val results: ResultDao,
    private val api: SyncApi,
    private val settings: SyncSettings,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /**
     * [checkConnection] contacts the server even with nothing to send, so that the
     * Sync now button always says whether the connection works.
     */
    suspend fun sync(checkConnection: Boolean): SyncOutcome = mutex.withLock {
        val url = settings.serverUrl.value ?: return SyncOutcome.NotSetUp
        if (!checkConnection && results.unsyncedCount() == 0) return SyncOutcome.Done(0)
        _running.value = true
        try {
            api.checkHealth(url)
            var sent = 0
            while (true) {
                val batch = results.unsynced(BATCH_SIZE)
                if (batch.isEmpty()) break
                val waiting = batch.mapTo(HashSet()) { it.clientUuid }
                val stored = api.sendResults(url, batch).filter { it in waiting }
                if (stored.isEmpty()) return SyncOutcome.Failed("ClueApi didn't accept the results.")
                results.markSynced(stored)
                sent += stored.size
            }
            settings.setLastSyncAt(now())
            SyncOutcome.Done(sent)
        } catch (e: IOException) {
            SyncOutcome.Unreachable
        } catch (e: ServerException) {
            SyncOutcome.Failed(e.message.orEmpty())
        } finally {
            _running.value = false
        }
    }

    companion object {
        /** ClueApi's limit per batch. */
        const val BATCH_SIZE = 500
    }
}
