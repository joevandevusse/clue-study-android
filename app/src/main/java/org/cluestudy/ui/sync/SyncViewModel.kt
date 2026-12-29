package org.cluestudy.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.cluestudy.data.ResultDao
import org.cluestudy.sync.SyncOutcome
import org.cluestudy.sync.SyncSettings
import org.cluestudy.sync.Syncer
import org.cluestudy.sync.parseServerAddress

data class SyncState(
    val serverUrl: String? = null,
    /** Null until counted. */
    val waiting: Int? = null,
    val running: Boolean = false,
    val lastSyncAt: Long? = null,
    /** What the last tap on Sync now or Save did. */
    val message: String? = null,
    val messageIsError: Boolean = false,
)

private data class Message(val text: String, val isError: Boolean)

class SyncViewModel(
    results: ResultDao,
    private val settings: SyncSettings,
    private val syncer: Syncer,
) : ViewModel() {

    private val message = MutableStateFlow<Message?>(null)

    val state: StateFlow<SyncState> = combine(
        settings.serverUrl, results.unsyncedCountFlow(), syncer.running, settings.lastSyncAt, message,
    ) { url, waiting, running, last, msg ->
        SyncState(url, waiting, running, last, msg?.text, msg?.isError == true)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SyncState(serverUrl = settings.serverUrl.value))

    fun syncNow() {
        message.value = null
        viewModelScope.launch { message.value = describe(syncer.sync(checkConnection = true)) }
    }

    /** Saves the address and tries it straight away. Returns false if it isn't usable. */
    fun saveAddress(input: String): Boolean {
        val url = parseServerAddress(input)
        if (url == null) {
            message.value = Message(
                "That isn't a home network address. Use the Mac's IP address, like 192.168.1.20, or its name, like my-mac.local.",
                isError = true,
            )
            return false
        }
        settings.setServerUrl(url)
        syncNow()
        return true
    }

    private fun describe(outcome: SyncOutcome): Message = when (outcome) {
        is SyncOutcome.Done -> when (outcome.sent) {
            0 -> Message("Connected. Nothing to sync.", false)
            1 -> Message("Synced 1 result.", false)
            else -> Message("Synced ${outcome.sent} results.", false)
        }
        SyncOutcome.NotSetUp -> Message("Add your Mac's address first.", true)
        SyncOutcome.Unreachable -> Message(
            "Couldn't reach your Mac. Check that you're on home Wi-Fi, the Mac is awake and ClueApi is running. " +
                "Your results are safe on the phone.",
            true,
        )
        is SyncOutcome.Failed -> Message("${outcome.message} Your results are safe on the phone.", true)
    }

    companion object {
        fun factory(results: ResultDao, settings: SyncSettings, syncer: Syncer): ViewModelProvider.Factory =
            viewModelFactory { initializer { SyncViewModel(results, settings, syncer) } }
    }
}
