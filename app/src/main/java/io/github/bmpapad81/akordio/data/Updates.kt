package io.github.bmpapad81.akordio.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** A newer Akordio found on GitHub. */
data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val pageUrl: String,
    val date: String,
)

/** Looks for new versions in the GitHub releases of the project and downloads the APK. */
object Updates {
    private const val API = "https://api.github.com/repos/bmpapad81/akordio/releases?per_page=5"
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    /** The newest release if it is newer than [current], else null. Throws on network errors. */
    fun check(current: String): UpdateInfo? {
        val req = Request.Builder().url(API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Akordio/$current")
            .build()
        val body = client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("GitHub ${r.code}")
            r.body?.string() ?: return null
        }
        val releases = (json.parseToJsonElement(body) as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        val latest = releases.firstOrNull { it["draft"]?.jsonPrimitive?.booleanOrNull != true } ?: return null
        val version = latest.str("tag_name")?.removePrefix("v") ?: return null
        if (!isNewer(version, current)) return null
        val apk = (latest["assets"] as? JsonArray)?.mapNotNull { it as? JsonObject }
            ?.firstOrNull { it.str("name")?.endsWith(".apk") == true } ?: return null
        return UpdateInfo(
            version = version,
            notes = latest.str("body").orEmpty().trim(),
            apkUrl = apk.str("browser_download_url") ?: return null,
            sizeBytes = apk["size"]?.jsonPrimitive?.longOrNull ?: 0L,
            pageUrl = latest.str("html_url") ?: "https://github.com/bmpapad81/akordio/releases",
            date = latest.str("published_at")?.take(10).orEmpty(),
        )
    }

    /** "0.10.0" is newer than "0.9.2". */
    fun isNewer(a: String, b: String): Boolean {
        val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Downloads the APK into [dir] (the app's cache), reporting 0..1. */
    fun download(info: UpdateInfo, dir: File, progress: (Float) -> Unit): File {
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "Akordio-v${info.version}.apk")
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", "Akordio").build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("Λήψη ${r.code}")
            val body = r.body ?: throw IllegalStateException("Κενή απάντηση")
            val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
            body.byteStream().use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        if (total > 0) progress((done.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
        }
        return out
    }

    private fun JsonObject.str(k: String): String? =
        (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
}
