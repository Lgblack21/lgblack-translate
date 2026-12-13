package com.lgblack.translate.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GatewayUrlTest {
    @Test fun validation() {
        assertTrue(isValidGatewayUrl(""))
        assertTrue(isValidGatewayUrl("https://lgblack-gateway.example.workers.dev"))
        assertFalse(isValidGatewayUrl("http://insecure.example.com"))
        assertFalse(isValidGatewayUrl("https://"))
        assertFalse(isValidGatewayUrl("https://a b.com"))
    }
}
