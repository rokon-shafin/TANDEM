package com.tandem.mobile.data

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Drives the real Android client against a running API v1 backend.
 *
 * <p>The test is skipped unless `TANDEM_LIVE_BASE_URL` is set, so it never affects the
 * normal suite. It exists to prove the client code path used by the APK can authenticate
 * and use the contract against a live server.
 */
class LiveBackendApiJourneyTest {
    private val baseUrl: String? = System.getenv("TANDEM_LIVE_BASE_URL")

    private class MemoryStore : SessionTokenStore {
        private var tokens: TokenState? = null
        private var appearance: DeviceAppearance? = null
        override fun readDeviceAppearance() = appearance
        override fun writeDeviceAppearance(value: DeviceAppearance) { appearance = value }
        override fun read() = tokens
        override fun write(tokens: TokenResponse) {
            this.tokens = TokenState(
                tokens.accessToken, tokens.refreshToken, tokens.user.id,
                tokens.user.displayName, tokens.user.role, tokens.user.timezone
            )
        }
        override fun updateAccess(tokens: TokenResponse) { write(tokens) }
        override fun clear() { tokens = null }
    }

    private class NoCache : CacheDao {
        override suspend fun module(account: Long, module: String) = emptyList<CachedRecord>()
        override suspend fun putAll(rows: List<CachedRecord>) = Unit
        override suspend fun clearModule(account: Long, module: String) = Unit
        override suspend fun clearExpiredShared(account: Long, cutoff: Long) = Unit
        override suspend fun clearAccount(account: Long) = Unit
        override suspend fun clearAll() = Unit
    }

    @Test fun theAndroidClientAuthenticatesAndReadsTheLiveContract() {
        val url = baseUrl ?: return
        assumeTrue("live backend not configured", url.isNotBlank())
        val email = System.getenv("TANDEM_LIVE_EMAIL") ?: "apidev@example.test"
        val password = System.getenv("TANDEM_LIVE_PASSWORD") ?: "SuperSecret12345"

        val store = MemoryStore()
        val api = ApiClient.create(url.trimEnd('/') + "/", store)
        val repository = WorkspaceRepository(api, store, AccountCache(NoCache()))

        val token = runBlocking { repository.login(email, password) }
        assertNotNull("live login returned no access token", token.accessToken)
        assertTrue("live access token was blank", token.accessToken.isNotBlank())
        assertTrue("live refresh token was blank", token.refreshToken.isNotBlank())
        assertEquals(email, token.user.email)

        val me = runBlocking { api.me() }
        assertEquals(email, me.email)
        assertEquals(token.user.id, me.id)

        // The stored token must be usable without another login round-trip.
        val stored = store.read()
        assertNotNull("client did not persist the session", stored)
        assertEquals(token.accessToken, stored?.accessToken)

        println("LIVE_LOGIN_OK session=" + token.session.sessionId)
        println("LIVE_ME_OK " + Gson().toJson(me))
    }
}
