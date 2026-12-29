package com.tandem.mobile.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins which API base URLs may use cleartext HTTP.
 *
 * <p>The debug network security config
 * (`src/debug/res/xml/network_security_config_debug.xml`) permits cleartext
 * for exactly the local hosts accepted here; release builds ship no such
 * config and stay HTTPS-only.
 */
class ApiClientUrlPolicyTest {
    @Test fun httpsIsAllowedForAnyHost() {
        assertTrue(isAllowedApiBaseUrl("https://tandem-35h5.onrender.com/"))
        assertTrue(isAllowedApiBaseUrl("https://192.168.0.5:8080/"))
    }

    @Test fun httpIsAllowedOnlyForExactLocalHosts() {
        assertTrue(isAllowedApiBaseUrl("http://localhost:8080/"))
        assertTrue(isAllowedApiBaseUrl("http://127.0.0.1:8080/"))
        assertTrue(isAllowedApiBaseUrl("http://10.0.2.2:8080/"))
        assertTrue(isAllowedApiBaseUrl("http://192.168.0.5:8080/"))
        assertTrue(isAllowedApiBaseUrl("http://192.168.0.255:8080/"))
    }

    @Test fun httpIsRejectedForRemoteAndNeighbouringHosts() {
        assertFalse(isAllowedApiBaseUrl("http://example.com/"))
        assertFalse(isAllowedApiBaseUrl("http://192.168.1.5:8080/"))
        assertFalse(isAllowedApiBaseUrl("http://10.0.2.3:8080/"))
        assertFalse(isAllowedApiBaseUrl("http://127.0.0.2:8080/"))
    }

    @Test fun httpPrefixLookalikesDoNotQualifyAsLocal() {
        // The previous string-prefix check accepted all of these.
        assertFalse(isAllowedApiBaseUrl("http://192.168.0.example.com/"))
        assertFalse(isAllowedApiBaseUrl("http://127.0.0.1.example.com/"))
        assertFalse(isAllowedApiBaseUrl("http://10.0.2.2.example.com/"))
        assertFalse(isAllowedApiBaseUrl("http://127.0.0.1@example.com/"))
        assertFalse(isAllowedApiBaseUrl("http://localhost.example.com/"))
    }

    @Test fun nonHttpSchemesAndMissingHostsAreRejected() {
        assertFalse(isAllowedApiBaseUrl("ftp://127.0.0.1/"))
        assertFalse(isAllowedApiBaseUrl("https:///"))
        assertFalse(isAllowedApiBaseUrl(""))
        assertFalse(isAllowedApiBaseUrl("not a url"))
    }
}
