package com.tandem.mobile.data

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class AuthenticationApiClientIntegrationTest {
    @Test fun repositoryLoginPostsCredentialsWithoutBearerAndPersistsReturnedSession() {
        val authorization = AtomicReference<String?>()
        val submittedEmail = AtomicReference<String?>()
        withServer { server ->
            server.handler = { request ->
            if (request.path == "/api/v1/auth/login") {
                authorization.set(request.header("authorization"))
                val login = Gson().fromJson(request.body, LoginRequest::class.java)
                submittedEmail.set(login.email)
                reply(200, Gson().toJson(tokenResponse("access-1", "refresh-1")))
            } else reply(404, "{}")
            }
            val store = MemoryTokenStore()
            val repository = WorkspaceRepository(ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()))
            val token = runBlocking { repository.login("  person@example.com  ", "provided-by-test") }

            assertEquals("person@example.com", submittedEmail.get())
            assertNull(authorization.get())
            assertEquals("access-1", token.accessToken)
            assertEquals("refresh-1", store.read()?.refreshToken)
            assertEquals(42L, store.read()?.accountId)
        }
    }

    @Test fun rejectedCredentialsProduceTerminal401WithoutWritingAToken() {
        withServer { server ->
            server.handler = { reply(401, "{\"status\":401,\"code\":\"authentication_failed\"}") }
            val store = MemoryTokenStore()
            val repository = WorkspaceRepository(ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()))
            val result = runBlocking { runAuthenticationAttempt { repository.login("person@example.com", "incorrect-test-secret") } }
            assertTrue(result is AuthenticationAttempt.Failed)
            assertEquals(401, (result as AuthenticationAttempt.Failed).cause.let { (it as retrofit2.HttpException).code() })
            assertNull(store.read())
        }
    }

    @Test fun loginServerErrorIsReturnedAsFailureWithoutCreatingASession() {
        withServer { server ->
            server.handler = { reply(503, "{}") }
            val store = MemoryTokenStore()
            val repository = WorkspaceRepository(ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()))
            val result = runBlocking { runAuthenticationAttempt { repository.login("person@example.com", "test-only") } }
            assertTrue(result is AuthenticationAttempt.Failed)
            assertEquals(503, (result as AuthenticationAttempt.Failed).cause.let { (it as retrofit2.HttpException).code() })
            assertNull(store.read())
        }
    }

    @Test fun malformedLoginResponseFailsTerminallyWithoutPersistingASession() {
        withServer { server ->
            server.handler = { reply(200, "{malformed") }
            val store = MemoryTokenStore()
            val repository = WorkspaceRepository(ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()))
            val result = runBlocking { runAuthenticationAttempt { repository.login("person@example.com", "test-only") } }
            assertTrue(result is AuthenticationAttempt.Failed)
            assertNull(store.read())
        }
    }

    @Test fun delayedLoginHttpResponseHitsAttemptTimeoutAndDoesNotPersistASession() {
        withServer { server ->
            server.handler = { Thread.sleep(150); reply(200, Gson().toJson(tokenResponse("late-access", "late-refresh"))) }
            val store = MemoryTokenStore()
            val repository = WorkspaceRepository(ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()))
            val result = runBlocking { runAuthenticationAttempt(timeoutMillis = 20) { repository.login("person@example.com", "test-only") } }
            assertEquals(AuthenticationAttempt.TimedOut, result)
            assertNull(store.read())
        }
    }

    @Test fun secureTokenPersistenceFailureIsTerminalAndDoesNotReportLoginSuccess() {
        withServer { server ->
            server.handler = { reply(200, Gson().toJson(tokenResponse("access", "refresh"))) }
            val store = MemoryTokenStore(failWrite = true)
            val repository = WorkspaceRepository(ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()))
            val result = runBlocking { runAuthenticationAttempt { repository.login("person@example.com", "test-only") } }
            assertTrue(result is AuthenticationAttempt.Failed)
            assertNull(store.read())
        }
    }

    @Test fun failedProfileRequestAfterLoginDoesNotInvalidatePersistedAuthentication() {
        withServer { server ->
            server.handler = { request -> if (request.path == "/api/v1/auth/login") reply(200, Gson().toJson(tokenResponse("access", "refresh"))) else reply(503, "{}") }
            val store = MemoryTokenStore()
            val api = ApiClient.create(server.baseUrl, store)
            val repository = WorkspaceRepository(api, store, AccountCache(EmptyCacheDao()))
            val login = runBlocking { repository.login("person@example.com", "test-only") }
            val bootstrap = runBlocking { runPostLoginBootstrap(2_000) { api.me() } }
            assertTrue(login.accessToken.isNotBlank())
            assertTrue(bootstrap is BootstrapOutcome.Failed)
            assertEquals("access", store.read()?.accessToken)
        }
    }

    @Test fun authenticatedProfileRequestAddsBearerAccessToken() {
        val received = AtomicReference<String?>()
        withServer { server ->
            server.handler = { request ->
                received.set(request.header("authorization"))
                reply(200, Gson().toJson(ApiUser(42, "person@example.com", "Person", "USER", "Asia/Dhaka")))
            }
            val store = MemoryTokenStore(tokenState("access-current", "refresh-current"))
            val user = runBlocking { ApiClient.create(server.baseUrl, store).me() }
            assertEquals("Bearer access-current", received.get())
            assertEquals("Person", user.displayName)
        }
    }

    @Test fun expiredAccessOnAuthMeRotatesRefreshTokenAndRetriesProfileRequest() {
        val profileRequests = AtomicInteger()
        val refreshAuthorization = AtomicReference<String?>()
        val refreshBody = AtomicReference<String?>()
        withServer { server ->
            server.handler = { request -> when (request.path) {
                "/api/v1/auth/me" -> {
                    profileRequests.incrementAndGet()
                    if (request.header("authorization") == "Bearer access-new") reply(200, Gson().toJson(ApiUser(42, "person@example.com", "Person", "USER", "Asia/Dhaka")))
                    else reply(401, "{}")
                }
                "/api/v1/auth/refresh" -> {
                    refreshAuthorization.set(request.header("authorization"))
                    refreshBody.set(request.body)
                    reply(200, Gson().toJson(tokenResponse("access-new", "refresh-new")))
                }
                else -> reply(404, "{}")
            } }
            val store = MemoryTokenStore(tokenState("access-expired", "refresh-valid"))
            val profile = runBlocking { ApiClient.create(server.baseUrl, store).me() }
            assertEquals("Person", profile.displayName)
            assertEquals(2, profileRequests.get())
            assertNull(refreshAuthorization.get())
            assertTrue(refreshBody.get().orEmpty().contains("refresh-valid"))
            assertEquals("access-new", store.read()?.accessToken)
            assertEquals("refresh-new", store.read()?.refreshToken)
        }
    }

    @Test fun invalidRefreshClearsRevokedSessionAndReturnsAReauthenticationFailure() {
        withServer { server ->
            server.handler = { reply(401, "{}") }
            val store = MemoryTokenStore(tokenState("access-expired", "refresh-revoked"))
            val failure = runCatching { runBlocking { ApiClient.create(server.baseUrl, store).me() } }.exceptionOrNull()
            assertTrue(failure is InvalidSessionException)
            assertNull(store.read())
        }
    }

    @Test fun temporaryRefreshServerFailurePreservesCredentialsForRetry() {
        withServer { server ->
            server.handler = { request -> if (request.path == "/api/v1/auth/refresh") reply(503, "{}") else reply(401, "{}") }
            val initial = tokenState("access-expired", "refresh-valid")
            val store = MemoryTokenStore(initial)
            val failure = runCatching { runBlocking { ApiClient.create(server.baseUrl, store).me() } }.exceptionOrNull()
            assertTrue(failure is java.io.IOException)
            assertTrue(failure !is InvalidSessionException)
            assertEquals(initial, store.read())
        }
    }

    @Test fun accountSwitchDuring401DoesNotReplayOldRequestWithNewAccountToken() {
        val refreshRequests = AtomicInteger()
        val profileTokens = java.util.Collections.synchronizedList(mutableListOf<String?>())
        lateinit var store: MemoryTokenStore
        withServer { server ->
            server.handler = { request -> when (request.path) {
                "/api/v1/auth/me" -> {
                    profileTokens += request.header("authorization")
                    // Simulate the user switching accounts after the request left the device.
                    store.write(tokenResponse("account-b-token", "account-b-refresh").copy(
                        user = ApiUser(99, "other@example.com", "Other", "USER", "Asia/Dhaka")))
                    reply(401, "{}")
                }
                "/api/v1/auth/refresh" -> { refreshRequests.incrementAndGet(); reply(200, Gson().toJson(tokenResponse("unexpected", "unexpected"))) }
                else -> reply(404, "{}")
            } }
            store = MemoryTokenStore(tokenState("account-a-token", "account-a-refresh"))
            val failure = runCatching { runBlocking { ApiClient.create(server.baseUrl, store).me() } }.exceptionOrNull()
            assertTrue(failure is retrofit2.HttpException)
            assertEquals(1, profileTokens.size)
            assertEquals("Bearer account-a-token", profileTokens.single())
            assertEquals(0, refreshRequests.get())
            assertEquals("account-b-token", store.read()?.accessToken)
            assertEquals(99L, store.read()?.accountId)
        }
    }

    @Test fun sessionRevocationUsesCapturedRefreshTokenWithoutCurrentAccountBearer() {
        val authorization = AtomicReference<String?>()
        val body = AtomicReference<String?>()
        withServer { server ->
            server.handler = { request ->
                if (request.path == "/api/v1/auth/logout") {
                    authorization.set(request.header("authorization"))
                    body.set(request.body)
                    reply(204, "")
                } else reply(404, "{}")
            }
            val store = MemoryTokenStore(tokenState("new-account-access", "new-account-refresh"))
            val response = runBlocking {
                ApiClient.create(server.baseUrl, store).logout(LogoutRequest("old-account-refresh"))
            }
            assertTrue(response.isSuccessful)
            assertNull(authorization.get())
            assertTrue(body.get().orEmpty().contains("old-account-refresh"))
        }
    }

    @Test fun offlineLogoutQueuesCapturedSessionForBackgroundRevocationAndClearsLocalAccount() {
        val logoutBody = AtomicReference<String?>()
        val revoked = AtomicInteger()
        withServer { server ->
            server.handler = { request -> when (request.path) {
                "/api/v1/auth/logout" -> { logoutBody.set(request.body); reply(503, "{}") }
                else -> reply(404, "{}")
            } }
            val store = MemoryTokenStore(tokenState("old-access", "old-refresh"))
            val pending = FakePendingLogoutStore()
            var scheduled = 0
            val repository = WorkspaceRepository(
                ApiClient.create(server.baseUrl, store), store, AccountCache(EmptyCacheDao()),
                PendingOperations(), { revoked.incrementAndGet() }, pending, { scheduled++ }
            )

            runBlocking { repository.logout() }

            assertTrue(logoutBody.get().orEmpty().contains("old-refresh"))
            assertNull(store.read())
            assertEquals(1, revoked.get())
            assertEquals(1, scheduled)
            assertEquals("old-refresh", pending.pending.single().refreshToken)
        }
    }

    @Test fun authOnlyCredentialIssuanceRoutesSkipBearerWhileMeCanRefresh() {
        assertNull(authorizationHeader("/api/v1/auth/login", "token"))
        assertNull(authorizationHeader("/api/v1/auth/refresh", "token"))
        assertEquals("Bearer token", authorizationHeader("/api/v1/auth/me", "token"))
        assertEquals("Bearer token", authorizationHeader("/api/v1/dashboard", "token"))
        assertTrue(invalidRefreshStatus(401))
        assertTrue(!invalidRefreshStatus(429))
        assertTrue(!invalidRefreshStatus(503))
    }

    @Test fun diagnosticStagesAreLimitedToTheAuthAndPostLoginRequests() {
        assertEquals("login_http_request", authDiagnosticStage("/api/v1/auth/login"))
        assertEquals("profile_request", authDiagnosticStage("/api/v1/auth/me"))
        assertEquals("appearance_settings_request", authDiagnosticStage("/api/v1/settings"))
        assertEquals("dashboard_data_request", authDiagnosticStage("/api/v1/dashboard"))
        assertEquals("module_access_request", authDiagnosticStage("/api/v1/access"))
        assertNull(authDiagnosticStage("/api/v1/tasks"))
    }

    private fun tokenState(access: String, refresh: String) = TokenState(access, refresh, 42, "Person", "USER", "Asia/Dhaka")

    private fun tokenResponse(access: String, refresh: String) = TokenResponse(
        access, refresh, "Bearer", 900,
        DeviceSession("session-1", "Test device", "Android", "2026-12-02T00:00:00Z", "2026-12-02T00:00:00Z", "2026-12-03T00:00:00Z", true),
        ApiUser(42, "person@example.com", "Person", "USER", "Asia/Dhaka")
    )

    private class FakePendingLogoutStore : PendingLogoutTokenStore {
        val pending = mutableListOf<PendingSessionRevocation>()
        override fun queueLogout(tokens: TokenState): String {
            val id = "queued-${tokens.accountId}"
            pending.removeAll { it.id == id }
            pending += PendingSessionRevocation(id, tokens.refreshToken)
            return id
        }
        override fun pendingLogouts() = pending.toList()
        override fun completeLogout(id: String) { pending.removeAll { it.id == id } }
    }

    private fun withServer(block: (TestHttpServer) -> Unit) {
        TestHttpServer().use(block)
    }

    private data class Request(val path: String, val headers: Map<String, String>, val body: String) {
        fun header(name: String) = headers[name.lowercase()]
    }
    private data class Response(val status: Int, val body: String)
    private fun reply(status: Int, body: String) = Response(status, body)

    private class TestHttpServer : AutoCloseable {
        @Volatile var handler: (Request) -> Response = { Response(404, "{}") }
        private val socket = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))
        val baseUrl = "http://127.0.0.1:${socket.localPort}/"
        private val thread = Thread { while (!socket.isClosed) runCatching { socket.accept().use(::serve) } }.apply { isDaemon = true; start() }

        private fun serve(client: Socket) {
            val input = client.getInputStream()
            val head = ByteArrayOutputStream()
            var marker = 0
            while (marker != 4) {
                val byte = input.read()
                if (byte < 0) return
                head.write(byte)
                marker = when {
                    marker == 0 && byte == 13 -> 1
                    marker == 1 && byte == 10 -> 2
                    marker == 2 && byte == 13 -> 3
                    marker == 3 && byte == 10 -> 4
                    byte == 13 -> 1
                    else -> 0
                }
            }
            val lines = head.toString(StandardCharsets.ISO_8859_1.name()).split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().split(' ')
            val headers = lines.drop(1).mapNotNull { line ->
                val split = line.indexOf(':')
                if (split <= 0) null else line.substring(0, split).lowercase() to line.substring(split + 1).trim()
            }.toMap()
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(length)
            var read = 0
            while (read < length) { val amount = input.read(bodyBytes, read, length - read); if (amount < 0) break; read += amount }
            val result = handler(Request(requestLine.getOrNull(1).orEmpty(), headers, String(bodyBytes, StandardCharsets.UTF_8)))
            val payload = result.body.toByteArray(StandardCharsets.UTF_8)
            val reason = when (result.status) { 200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"; 429 -> "Too Many Requests"; 503 -> "Service Unavailable"; else -> "Not Found" }
            val responseHead = "HTTP/1.1 ${result.status} $reason\r\nContent-Type: application/json\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
            client.getOutputStream().apply { write(responseHead.toByteArray(StandardCharsets.US_ASCII)); write(payload); flush() }
        }

        override fun close() { socket.close(); thread.join(1_000) }
    }

    private class MemoryTokenStore(private var tokens: TokenState? = null, private val failWrite: Boolean = false) : SessionTokenStore {
        private var appearance: DeviceAppearance? = null
        override fun readDeviceAppearance() = appearance
        override fun writeDeviceAppearance(value: DeviceAppearance) { appearance = value }
        override fun read() = tokens
        override fun write(tokens: TokenResponse) { if (failWrite) throw SecurityException("test token vault failure"); this.tokens = TokenState(tokens.accessToken, tokens.refreshToken, tokens.user.id, tokens.user.displayName, tokens.user.role, tokens.user.timezone) }
        override fun updateAccess(tokens: TokenResponse) = write(tokens)
        override fun clear() { tokens = null }
    }

    private class EmptyCacheDao : CacheDao {
        override suspend fun module(account: Long, module: String) = emptyList<CachedRecord>()
        override suspend fun putAll(rows: List<CachedRecord>) = Unit
        override suspend fun clearModule(account: Long, module: String) = Unit
        override suspend fun clearExpiredShared(account: Long, cutoff: Long) = Unit
        override suspend fun clearAccount(account: Long) = Unit
        override suspend fun clearAll() = Unit
    }
}
