package org.cluestudy

import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.cluestudy.data.ResultDao
import org.cluestudy.data.ResultEntity
import org.cluestudy.sync.HttpSyncApi
import org.cluestudy.sync.ServerException
import org.cluestudy.sync.SyncApi
import org.cluestudy.sync.SyncOutcome
import org.cluestudy.sync.SyncSettings
import org.cluestudy.sync.Syncer
import org.cluestudy.sync.parseServerAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun result(i: Int) =
    ResultEntity("uuid$i", "clue$i", "Topic", "CATEGORY", passed = i % 2 == 0, responseMs = 1_000, recordedAt = 5_000L + i)

private class FakeResults(n: Int) : ResultDao {
    val rows = MutableStateFlow((1..n).map { result(it) })
    override suspend fun insert(result: ResultEntity) { rows.value += result }
    override suspend fun unsyncedCount() = rows.value.count { !it.synced }
    override fun unsyncedCountFlow(): Flow<Int> = rows.map { r -> r.count { !it.synced } }
    override suspend fun unsynced(limit: Int) = rows.value.filter { !it.synced }.take(limit)
    override suspend fun markSynced(clientUuids: List<String>) {
        rows.value = rows.value.map { if (it.clientUuid in clientUuids) it.copy(synced = true) else it }
    }
}

private class FakeSettings(url: String? = "http://10.0.0.2:7070") : SyncSettings {
    override val serverUrl = MutableStateFlow(url)
    override val lastSyncAt = MutableStateFlow<Long?>(null)
    override fun setServerUrl(url: String?) { serverUrl.value = url }
    override fun setLastSyncAt(at: Long) { lastSyncAt.value = at }
}

private class FakeApi : SyncApi {
    var healthChecks = 0
    val batches = mutableListOf<List<String>>()
    var onHealth: () -> Unit = {}
    var onSend: (List<ResultEntity>) -> List<String> = { r -> r.map { it.clientUuid } }
    override suspend fun checkHealth(baseUrl: String) { healthChecks++; onHealth() }
    override suspend fun sendResults(baseUrl: String, results: List<ResultEntity>): List<String> {
        batches += results.map { it.clientUuid }
        return onSend(results)
    }
}

class SyncerTest {
    private val api = FakeApi()
    private val settings = FakeSettings()

    private fun syncer(results: FakeResults, settings: FakeSettings = this.settings) =
        Syncer(results, api, settings, now = { 99L })

    @Test
    fun sendsEverythingInBatchesOf500() = runTest {
        val results = FakeResults(1_201)
        assertEquals(SyncOutcome.Done(1_201), syncer(results).sync(false))
        assertEquals(listOf(500, 500, 201), api.batches.map { it.size })
        assertEquals(0, results.unsyncedCount())
        assertEquals(99L, settings.lastSyncAt.value)
    }

    @Test
    fun marksOnlyWhatTheServerStored() = runTest {
        val results = FakeResults(3)
        api.onSend = { if (api.batches.size == 1) listOf("uuid1", "someone-elses") else emptyList() }
        assertTrue(syncer(results).sync(false) is SyncOutcome.Failed)
        assertEquals(listOf("uuid2", "uuid3"), results.unsynced(10).map { it.clientUuid })
        assertNull(settings.lastSyncAt.value)
    }

    @Test
    fun losingTheConnectionHalfwayKeepsTheRestForNextTime() = runTest {
        val results = FakeResults(700)
        api.onSend = { r -> if (api.batches.size == 2) throw IOException("gone") else r.map { it.clientUuid } }
        assertEquals(SyncOutcome.Unreachable, syncer(results).sync(false))
        assertEquals(200, results.unsyncedCount())

        api.onSend = { r -> r.map { it.clientUuid } }
        assertEquals(SyncOutcome.Done(200), syncer(results).sync(false))
    }

    @Test
    fun awayFromHomeNothingIsSent() = runTest {
        val results = FakeResults(2)
        api.onHealth = { throw IOException("no route") }
        assertEquals(SyncOutcome.Unreachable, syncer(results).sync(false))
        assertTrue(api.batches.isEmpty())
        assertEquals(2, results.unsyncedCount())
    }

    @Test
    fun wrongServerIsReported() = runTest {
        api.onHealth = { throw ServerException("not ClueApi") }
        assertEquals(SyncOutcome.Failed("not ClueApi"), syncer(FakeResults(1)).sync(false))
        assertTrue(api.batches.isEmpty())
    }

    @Test
    fun nothingWaitingSkipsTheNetworkUnlessAsked() = runTest {
        val s = syncer(FakeResults(0))
        assertEquals(SyncOutcome.Done(0), s.sync(checkConnection = false))
        assertEquals(0, api.healthChecks)
        assertEquals(SyncOutcome.Done(0), s.sync(checkConnection = true))
        assertEquals(1, api.healthChecks)
    }

    @Test
    fun withoutAnAddressNothingHappens() = runTest {
        assertEquals(SyncOutcome.NotSetUp, syncer(FakeResults(1), FakeSettings(null)).sync(true))
        assertEquals(0, api.healthChecks)
    }
}

class HttpSyncApiTest {
    private fun withServer(code: Int, reply: String, block: suspend (url: String, server: MockWebServer) -> Unit) {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(code).setBody(reply))
            server.start()
            runBlocking { block("http://127.0.0.1:${server.port}", server) }
        }
    }

    private val api = HttpSyncApi()

    @Test
    fun sendsTheFieldsClueApiExpects() = withServer(200, """{"accepted":["uuid2"]}""") { url, server ->
        assertEquals(listOf("uuid2"), api.sendResults(url, listOf(result(2))))
        val request = server.takeRequest()
        assertEquals("POST /api/stats/batch", "${request.method} ${request.path}")
        assertEquals(
            """[{"clientUuid":"uuid2","clueId":"clue2","canonicalTopic":"Topic","jeopardyCategory":"CATEGORY",""" +
                """"passed":true,"responseMs":1000,"recordedAt":5002,"source":"android"}]""",
            request.body.readUtf8(),
        )
    }

    @Test
    fun healthAcceptsOnlyClueApi() {
        withServer(200, """{"service":"clue-api","status":"ok"}""") { url, _ -> api.checkHealth(url) }
        withServer(200, "<html>router login</html>") { url, _ ->
            assertThrows(ServerException::class.java) { runBlocking { api.checkHealth(url) } }
        }
    }

    @Test
    fun errorsAndRedirectsAreNotSuccess() {
        for (code in listOf(302, 400, 500)) withServer(code, "x") { url, _ ->
            assertThrows(ServerException::class.java) { runBlocking { api.sendResults(url, listOf(result(1))) } }
        }
    }

    @Test
    fun nobodyListeningIsAnIOException() {
        assertThrows(IOException::class.java) { runBlocking { api.checkHealth("http://127.0.0.1:1") } }
    }
}

class ServerAddressTest {
    @Test
    fun acceptsHomeNetworkAddresses() {
        assertEquals("http://192.168.1.20:7070", parseServerAddress(" 192.168.1.20 "))
        assertEquals("http://192.168.1.20:8080", parseServerAddress("http://192.168.1.20:8080/"))
        assertEquals("http://10.0.2.2:7070", parseServerAddress("10.0.2.2"))
        assertEquals("http://172.20.0.5:7070", parseServerAddress("172.20.0.5"))
        assertEquals("http://100.101.102.103:7070", parseServerAddress("100.101.102.103"))
        assertEquals("http://my-mac.local:7070", parseServerAddress("My-Mac.local"))
    }

    @Test
    fun rejectsEverythingElse() {
        for (bad in listOf(
            "", "my mac", "example.com", "8.8.8.8", "172.32.0.1", "192.168.1", "192.168.1.999", "https://192.168.1.20",
            "192.168.1.20:99999", "192.168.1.20/path", "evil.com@192.168.1.20", "192.168.1.20.evil.com", ".local",
        )) assertNull(bad, parseServerAddress(bad))
    }
}
