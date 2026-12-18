package com.tandem.mobile.data

import com.google.gson.Gson
import com.google.gson.JsonParser
import okhttp3.ResponseBody.Companion.toResponseBody
import com.tandem.mobile.ui.requestErrorMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.http.POST
import retrofit2.http.PUT

class AuthenticationNetworkContractTest {
    @Test fun loginUsesBackendPostRouteAndExpectedJsonFields() {
        val method = TandemApi::class.java.methods.single { it.name == "login" }
        assertEquals("api/v1/auth/login", method.getAnnotation(POST::class.java)?.value)

        val request = LoginRequest("person@example.com", "not-logged", "Redmi Note", "Android")
        val json = JsonParser.parseString(Gson().toJson(request)).asJsonObject
        assertEquals("person@example.com", json.get("email").asString)
        assertEquals("not-logged", json.get("password").asString)
        assertEquals("Redmi Note", json.get("deviceName").asString)
        assertEquals("Android", json.get("platform").asString)
    }

    @Test fun loginResponseDeserializesTokensAndUserForSecureSessionStorage() {
        val json = """{"accessToken":"access-fixture","refreshToken":"refresh-fixture","tokenType":"Bearer","expiresIn":900,"session":{"sessionId":"session-fixture","deviceName":"Redmi Note","platform":"Android","createdAt":"2026-12-02T00:00:00Z","lastUsedAt":"2026-12-02T00:00:00Z","expiresAt":"2026-12-02T01:00:00Z","current":true},"user":{"id":42,"email":"person@example.com","displayName":"Person","role":"USER","timezone":"Asia/Dhaka"}}"""
        val response = Gson().fromJson(json, TokenResponse::class.java)
        assertEquals("access-fixture", response.accessToken)
        assertEquals("refresh-fixture", response.refreshToken)
        assertEquals(42L, response.user.id)
        assertEquals("Asia/Dhaka", response.user.timezone)
        assertTrue(response.session.current)
    }

    @Test fun networkTimeoutsAllowRenderColdStartButRemainBounded() {
        assertEquals(30L, API_CONNECT_TIMEOUT_SECONDS)
        assertEquals(120L, API_READ_TIMEOUT_SECONDS)
        assertEquals(30L, API_WRITE_TIMEOUT_SECONDS)
        assertEquals(120L, API_CALL_TIMEOUT_SECONDS)
    }

    @Test fun timeoutAndHttpFailuresRemainExplicit() {
        val timeout = requestErrorMessage(java.net.SocketTimeoutException())
        assertTrue(timeout.contains("did not respond in time"))
        assertTrue(timeout.contains("could not confirm"))
        assertTrue(requestErrorMessage(java.io.InterruptedIOException("timeout")).contains("exceeded its time limit"))

        val unauthorized = HttpException(Response.error<Any>(401, "unauthorized".toResponseBody()))
        assertTrue(requestErrorMessage(unauthorized).contains("Authentication was rejected (401)"))
        val serverError = HttpException(Response.error<Any>(503, "unavailable".toResponseBody()))
        assertTrue(requestErrorMessage(serverError).contains("server error (503)"))
    }

    @Test fun firebaseDeviceTokenRegistrationUsesAuthenticatedBackendRoutes() {
        val register = TandemApi::class.java.methods.single { it.name == "registerDeviceToken" }
        val revoke = TandemApi::class.java.methods.single { it.name == "removeDeviceToken" }
        assertEquals("api/v1/notifications/device-token", register.getAnnotation(PUT::class.java)?.value)
        assertEquals("api/v1/notifications/device-token/revoke", revoke.getAnnotation(POST::class.java)?.value)
        val json = JsonParser.parseString(Gson().toJson(PushTokenRequest("fixture-device-token"))).asJsonObject
        assertEquals("fixture-device-token", json.get("token").asString)
    }

    @Test fun pushRegistrationCannotCrossAccountOrRunWithoutFirebaseConfiguration() {
        assertTrue(com.tandem.mobile.notifications.pushRegistrationMatchesSession(8, 8, true))
        assertFalse(com.tandem.mobile.notifications.pushRegistrationMatchesSession(8, 9, true))
        assertFalse(com.tandem.mobile.notifications.pushRegistrationMatchesSession(8, 8, false))
    }
}
