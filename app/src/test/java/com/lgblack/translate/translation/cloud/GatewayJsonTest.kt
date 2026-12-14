package com.lgblack.translate.translation.cloud

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GatewayJsonTest {
    @Test fun requestCarriesLinesAndContext() {
        val o = JSONObject(GatewayJson.request(listOf("Run!", "He said \"go\""), listOf("Hi" to "Hai")))
        assertEquals("He said \"go\"", o.getJSONArray("lines").getString(1))
        val h = o.getJSONObject("context").getJSONArray("history").getJSONObject(0)
        assertEquals("Hi", h.getString("source"))
        assertEquals("Hai", h.getString("target"))
    }

    @Test fun parsesTranslationsAndChecksCount() {
        assertEquals(listOf("Lari!", "Ayo"), GatewayJson.translations("""{"translations":[" Lari! ","Ayo"]}""", 2))
        expectGatewayError { GatewayJson.translations("""{"translations":["a"]}""", 2) }
        expectGatewayError { GatewayJson.translations("""{"translations":["a",""]}""", 2) }
        expectGatewayError { GatewayJson.translations("<html>", 1) }
    }

    @Test fun mapsErrors() {
        val auth = GatewayJson.error(401, """{"error":"unauthorized"}""")
        assertFalse(auth.retryable)
        assertTrue(auth.message!!.contains("Token"))
        val credits = GatewayJson.error(402, """{"error":"credits_exhausted"}""")
        assertTrue(credits.message!!.contains("Saldo"))
        assertTrue(GatewayJson.error(429, """{"error":"rate_limited"}""").retryable)
        assertTrue(GatewayJson.error(503, "not json").message!!.contains("503"))
    }

    @Test fun healthParsing() {
        val h = GatewayJson.health("""{"ok":true,"translationProvider":"anthropic","model":"claude-haiku-5-5","providerConfigured":true,"authConfigured":false}""")
        assertTrue(h.ok && h.providerConfigured)
        assertFalse(h.authConfigured)
        assertEquals("claude-haiku-5-5", h.model)
        expectGatewayError { GatewayJson.health("<html>") }
    }

    private fun expectGatewayError(block: () -> Unit) {
        try { block(); fail("expected GatewayException") } catch (_: GatewayException) {}
    }
}

class GatewayUsageJsonTest {
    @Test fun parsesUsageWhenPresent() {
        val u = GatewayJson.usage("""{"translations":["a"],"usage":{"inputTokens":120,"outputTokens":30,"costUsd":0.000027}}""", 1)!!
        assertEquals(120L, u.inputTokens)
        assertEquals(30L, u.outputTokens)
        assertEquals(0.000027, u.costUsd!!, 1e-12)
        val unpriced = GatewayJson.usage("""{"usage":{"inputTokens":1,"outputTokens":1,"costUsd":null}}""", 1)!!
        assertEquals(null, unpriced.costUsd)
        assertEquals(null, GatewayJson.usage("""{"translations":["a"]}""", 1))
    }
}
