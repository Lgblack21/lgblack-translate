package com.lgblack.translate.translation.cloud

import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/** Translates a batch of subtitle lines in the cloud. One translation per line, same order. */
fun interface CloudBatchTranslator {
    suspend fun translate(lines: List<String>, history: List<Pair<String, String>>): List<String>
}

/** A gateway call failed. [message] is user-facing Indonesian; [retryable] = worth trying again soon. */
class GatewayException(message: String, val httpStatus: Int? = null, val retryable: Boolean = true) : Exception(message)

data class GatewayHealth(val ok: Boolean, val provider: String, val model: String, val providerConfigured: Boolean, val authConfigured: Boolean)

/**
 * HTTP client for the LGBlack Cloudflare gateway (`worker/`). The app only knows the gateway URL
 * and its APP_TOKEN; the Claude API key stays in Cloudflare.
 */
class HttpGatewayClient(
    private val baseUrl: () -> String,
    private val appToken: () -> String,
    private val connectTimeoutMs: Int = 4_000,
    private val readTimeoutMs: Int = 12_000,
    /** Called after every successful translation with the reported usage/cost. */
    private val onUsage: suspend (CloudUsage) -> Unit = {},
) : CloudBatchTranslator {

    override suspend fun translate(lines: List<String>, history: List<Pair<String, String>>): List<String> {
        val body = GatewayJson.request(lines, history)
        val (status, text) = post("/v1/translate", body)
        if (status != 200) throw GatewayJson.error(status, text)
        val result = GatewayJson.translations(text, lines.size)
        GatewayJson.usage(text, lines.size)?.let { u ->
            try {
                onUsage(u)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "Could not record usage", e)
            }
        }
        return result
    }

    suspend fun health(): GatewayHealth {
        val (status, text) = request("GET", "/health", null, auth = false)
        if (status != 200) throw GatewayException("Gateway menjawab HTTP $status", status)
        return GatewayJson.health(text)
    }

    private suspend fun post(path: String, body: String) = request("POST", path, body, auth = true)

    private suspend fun request(method: String, path: String, body: String?, auth: Boolean): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val base = baseUrl().trim().trimEnd('/')
            if (!base.startsWith("https://")) throw GatewayException("URL gateway belum diisi (harus https://)", retryable = false)
            val token = appToken()
            if (auth && token.isBlank()) throw GatewayException("Token aplikasi belum diisi", retryable = false)
            val conn = try {
                URL(base + path).openConnection() as HttpURLConnection
            } catch (e: Exception) {
                throw GatewayException("URL gateway tidak valid", retryable = false)
            }
            try {
                conn.requestMethod = method
                conn.connectTimeout = connectTimeoutMs
                conn.readTimeout = readTimeoutMs
                conn.setRequestProperty("Accept", "application/json")
                if (auth) conn.setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                status to text
            } catch (e: SocketTimeoutException) {
                throw GatewayException("Gateway terlalu lama menjawab")
            } catch (e: IOException) {
                AppLog.w(TAG, "Gateway I/O error: ${e.javaClass.simpleName}")
                throw GatewayException("Tidak bisa terhubung ke gateway (cek internet)")
            } finally {
                conn.disconnect()
            }
        }

    private companion object { const val TAG = "Gateway" }
}

/** JSON encoding/decoding of the gateway protocol (pure, unit-tested). */
object GatewayJson {
    fun request(lines: List<String>, history: List<Pair<String, String>>, domain: String = "game"): String =
        JSONObject()
            .put("lines", JSONArray(lines))
            .put(
                "context",
                JSONObject()
                    .put("domain", domain)
                    .put("history", JSONArray(history.map { (s, t) -> JSONObject().put("source", s).put("target", t) })),
            )
            .toString()

    fun translations(body: String, expected: Int): List<String> {
        try {
            val arr = JSONObject(body).getJSONArray("translations")
            val out = (0 until arr.length()).map { arr.getString(it).trim() }
            if (out.size != expected || out.any { it.isEmpty() }) {
                throw GatewayException("Jawaban AI tidak lengkap")
            }
            return out
        } catch (e: JSONException) {
            throw GatewayException("Jawaban gateway tidak bisa dibaca")
        }
    }

    /** The optional "usage" object; null if the gateway did not report usage. */
    fun usage(body: String, lines: Int): CloudUsage? = try {
        val u = JSONObject(body).optJSONObject("usage")
        u?.let {
            CloudUsage(
                lines = lines,
                inputTokens = it.optLong("inputTokens"),
                outputTokens = it.optLong("outputTokens"),
                costUsd = if (it.isNull("costUsd") || !it.has("costUsd")) null else it.getDouble("costUsd"),
            )
        }
    } catch (e: JSONException) {
        null
    }

    fun health(body: String): GatewayHealth = try {
        val o = JSONObject(body)
        GatewayHealth(
            ok = o.optBoolean("ok"),
            provider = o.optString("translationProvider"),
            model = o.optString("model"),
            providerConfigured = o.optBoolean("providerConfigured"),
            authConfigured = o.optBoolean("authConfigured"),
        )
    } catch (e: JSONException) {
        throw GatewayException("Alamat ini bukan gateway LGBlack")
    }

    /** Maps the gateway's error codes to user-facing messages. */
    fun error(status: Int, body: String): GatewayException {
        val code = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
        return when {
            status == 401 -> GatewayException("Token aplikasi salah", status, retryable = false)
            code == "credits_exhausted" || status == 402 ->
                GatewayException("Saldo Claude API habis — isi saldo di Claude Console", status, retryable = false)
            code == "provider_auth" -> GatewayException("API key Claude di Cloudflare ditolak", status, retryable = false)
            code == "provider_not_configured" -> GatewayException("API key Claude belum dipasang di Cloudflare", status, retryable = false)
            code == "rate_limited" || status == 429 -> GatewayException("Batas permintaan Claude tercapai, coba lagi sebentar", status)
            code == "refused" -> GatewayException("Claude menolak menerjemahkan baris ini", status)
            status == 404 -> GatewayException("Gateway tidak ditemukan (cek URL)", status, retryable = false)
            else -> GatewayException("Gateway error HTTP $status", status)
        }
    }
}
