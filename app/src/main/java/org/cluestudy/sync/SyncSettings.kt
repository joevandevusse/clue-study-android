package org.cluestudy.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where to sync to, and when it last worked. */
interface SyncSettings {
    /** Base URL of ClueApi, or null until it's set up. */
    val serverUrl: StateFlow<String?>
    /** Epoch milliseconds of the last successful sync. */
    val lastSyncAt: StateFlow<Long?>
    fun setServerUrl(url: String?)
    fun setLastSyncAt(at: Long)
}

class PrefsSyncSettings(context: Context) : SyncSettings {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    private val _serverUrl = MutableStateFlow(prefs.getString(URL, null))
    override val serverUrl = _serverUrl.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(prefs.getLong(LAST, 0L).takeIf { it > 0 })
    override val lastSyncAt = _lastSyncAt.asStateFlow()

    override fun setServerUrl(url: String?) {
        prefs.edit().putString(URL, url).apply()
        _serverUrl.value = url
    }

    override fun setLastSyncAt(at: Long) {
        prefs.edit().putLong(LAST, at).apply()
        _lastSyncAt.value = at
    }

    private companion object {
        const val URL = "server_url"
        const val LAST = "last_sync_at"
    }
}
