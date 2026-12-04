package com.yagay.yprojectjav.catalog

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.*
import org.junit.Test

class NetworkFailureTest {
    @Test fun distinguishesNetworkFailuresWithoutLeakingAddresses() {
        assertEquals(FailureKind.TIMEOUT, networkFailure(SocketTimeoutException("private URL")).kind)
        assertEquals(FailureKind.OFFLINE, networkFailure(UnknownHostException("private host")).kind)
        assertEquals(FailureKind.SECURITY, networkFailure(SSLHandshakeException("private certificate")).kind)
        assertFalse(networkFailure(IllegalStateException("private URL")).message.contains("private"))
    }

    @Test fun serverRestrictionsAreNotTransientTransportFailures() {
        assertEquals(FailureKind.RESTRICTED, networkFailure(HttpFailure(403)).kind)
        assertEquals(FailureKind.RATE_LIMIT, networkFailure(HttpFailure(429)).kind)
        assertEquals(FailureKind.UNAVAILABLE, networkFailure(HttpFailure(503)).kind)
        assertEquals(FailureKind.NOT_FOUND, networkFailure(HttpFailure(404)).kind)
        assertFalse(networkFailure(HttpFailure(429)).message.contains("http://"))
    }

    @Test fun distinguishesMalformedAndUnsafeResponses() {
        assertEquals(FailureKind.SECURITY, networkFailure(ResponseFailure(FailureKind.SECURITY)).kind)
        assertEquals(FailureKind.INVALID_RESPONSE, networkFailure(ResponseFailure(FailureKind.INVALID_RESPONSE)).kind)
    }
}
