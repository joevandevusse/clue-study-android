package org.cluestudy.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.cluestudy.data.ResultEntity

/** One result as ClueApi's POST /api/stats/batch expects it. */
@Serializable
data class StatEntry(
    val clientUuid: String,
    val clueId: String,
    val canonicalTopic: String,
    val jeopardyCategory: String,
    val passed: Boolean,
    val responseMs: Int,
    val recordedAt: Long,
    val source: String,
)

@Serializable
private data class Health(val service: String = "")

@Serializable
private data class BatchResult(val accepted: List<String>)

fun ResultEntity.toStatEntry() = StatEntry(
    clientUuid, clueId, canonicalTopic, jeopardyCategory, passed, responseMs, recordedAt, source = "android",
)

/** The server answered, but not the way ClueApi should. Trying again won't help by itself. */
class ServerException(message: String) : Exception(message)

/** Both calls throw [IOException] when the server can't be reached. */
interface SyncApi {
    /** Returns normally only if ClueApi and its database are up. */
    suspend fun checkHealth(baseUrl: String)

    /** Sends results and returns the client UUIDs the server has stored. */
    suspend fun sendResults(baseUrl: String, results: List<ResultEntity>): List<String>
}

class HttpSyncApi : SyncApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkHealth(baseUrl: String) {
        val body = request("$baseUrl/api/health", null)
        val service = runCatching { json.decodeFromString<Health>(body).service }.getOrNull()
        if (service != "clue-api") throw ServerException("Something answered at that address, but it isn't ClueApi.")
    }

    override suspend fun sendResults(baseUrl: String, results: List<ResultEntity>): List<String> {
        val body = request("$baseUrl/api/stats/batch", json.encodeToString(results.map { it.toStatEntry() }))
        return runCatching { json.decodeFromString<BatchResult>(body).accepted }
            .getOrElse { throw ServerException("ClueApi sent a reply the app doesn't understand.") }
    }

    /** GET, or POST when there's a body. */
    private suspend fun request(url: String, body: String?): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = false // results only ever go to the saved address
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            if (code != 200) throw ServerException("ClueApi answered with an error ($code).")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
