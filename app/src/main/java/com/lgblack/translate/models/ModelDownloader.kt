package com.lgblack.translate.models

import com.lgblack.translate.core.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/**
 * Downloads one file over HTTPS into `<dest>.part`, resuming with an HTTP Range request when a
 * partial file exists, then verifies size + SHA-256 before atomically renaming it to [dest].
 * A corrupt or tampered file is deleted and never used.
 *
 * Pure JVM (no Android APIs) so it is covered by unit tests against a local HTTP server.
 */
class ModelDownloader(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 30_000,
) {
    suspend fun download(
        url: String,
        dest: File,
        expectedSize: Long,
        expectedSha256: String,
        onBytes: (downloadedSoFar: Long) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        if (dest.isFile && dest.length() == expectedSize && sha256(dest) == expectedSha256) {
            onBytes(expectedSize); return@withContext
        }
        dest.parentFile?.mkdirs()
        val part = File(dest.path + ".part")
        if (part.length() > expectedSize) part.delete()

        var offset = part.length()
        if (offset < expectedSize) {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "LGBlackTranslate")
                if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
            }
            try {
                val code = conn.responseCode
                val append = when (code) {
                    HttpURLConnection.HTTP_PARTIAL -> true
                    HttpURLConnection.HTTP_OK -> false // server ignored Range: start over
                    else -> throw IOException("HTTP $code untuk ${dest.name}")
                }
                if (!append) offset = 0
                AppLog.i(TAG, "GET ${dest.name} from byte $offset (HTTP $code)")
                conn.inputStream.use { input ->
                    FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(1 shl 16)
                        var total = offset
                        onBytes(total)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            total += n
                            onBytes(total)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }

        if (part.length() != expectedSize) {
            throw IOException("Ukuran ${dest.name} tidak sesuai (${part.length()} ≠ $expectedSize). Coba lagi.")
        }
        val actual = sha256(part)
        if (actual != expectedSha256) {
            part.delete()
            throw IOException("Checksum ${dest.name} tidak cocok; file dihapus. Coba unduh ulang.")
        }
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) throw IOException("Gagal menyimpan ${dest.name}")
        AppLog.i(TAG, "Verified ${dest.name} ($expectedSize B)")
    }

    companion object {
        private const val TAG = "Download"

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
