package com.akash.agni.update

import org.json.JSONObject
import java.time.Instant

/** The phone APK of the latest GitHub release. */
data class Release(
    val build: Int,
    val apkUrl: String,
    val sizeBytes: Long,
    /** Lower-case hex, when GitHub sends a digest for the asset. */
    val sha256: String?,
    val published: Instant?,
)

/**
 * Reads GitHub's "latest release" answer. Null if it is not a build release or has no phone APK.
 * The watch APK is never offered to the phone. Throws if the text is not the expected JSON.
 */
fun parseRelease(body: String): Release? {
    val json = JSONObject(body)
    val build = json.getString("tag_name").removePrefix("build-").toIntOrNull() ?: return null
    val assets = json.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
        .firstOrNull { it.getString("name").let { n -> n.endsWith(".apk") && !n.contains("wear") } } ?: return null
    val digest = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
    return Release(
        build = build,
        apkUrl = apk.getString("browser_download_url"),
        sizeBytes = apk.optLong("size"),
        sha256 = digest?.lowercase()?.takeIf { it.length == 64 },
        published = runCatching { Instant.parse(json.getString("published_at")) }.getOrNull(),
    )
}
