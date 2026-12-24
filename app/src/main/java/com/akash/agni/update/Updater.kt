package com.akash.agni.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAt: Long) : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val apk: File, val signatureChecked: Boolean) : UpdateState
    /** [release] is set when getting that update failed, and null when the check itself failed. */
    data class Failed(val error: UpdateError, val release: Release? = null) : UpdateState
}

/**
 * Self-updater for a sideloaded personal app. Each GitHub Actions build publishes a release tagged
 * "build-N" with the APK attached; N is also the app's versionCode. If the latest release is newer than
 * what's installed, the app downloads the APK and hands it to Android's installer. Updates install over
 * the existing app (keeping your data) because Android trusts the key of every build (see signing/sign.sh).
 */
class Updater(private val context: Context) {

    private val latestUrl = "https://api.github.com/repos/AbKathiriya/agni/releases/latest"
    private var lastCheck = 0L

    /** Work goes on here when he leaves the screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutable = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutable

    private val prefs get() = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val dir get() = File(context.cacheDir, "updates")

    val currentBuild: Long
        get() = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    val currentVersionName: String
        get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    /** The time of the last check that got an answer, or null. */
    val lastSuccess: Long? get() = prefs.getLong("last_success", 0).takeIf { it > 0 }

    /** Asks GitHub for a newer build. Unless forced, an answer from the last 30 minutes stands. */
    @Synchronized
    fun check(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val before = mutable.value
        if (before is UpdateState.Checking || before is UpdateState.Downloading) return
        if (!force && (before is UpdateState.Ready || now - lastCheck < 30 * 60_000)) return
        mutable.value = UpdateState.Checking
        scope.launch {
            mutable.value = try {
                val release = latest()
                lastCheck = System.currentTimeMillis()
                prefs.edit().putLong("last_success", lastCheck).apply()
                deleteOld()
                if (release != null && release.build > currentBuild) UpdateState.Available(release)
                else UpdateState.UpToDate(lastCheck)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(errorFor(e))
            }
        }
    }

    private fun latest(): Release? {
        val conn = URL(latestUrl).openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        val body = try {
            val code = conn.responseCode
            if (code != 200) throw UpdateFailure(httpError(code, conn::getHeaderField, System.currentTimeMillis()))
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
        return parseRelease(body)
    }

    /** Downloads [release] and examines the file. Ends in Ready or Failed. */
    @Synchronized
    fun download(release: Release) {
        if (mutable.value is UpdateState.Downloading) return
        mutable.value = UpdateState.Downloading(release, 0f)
        scope.launch {
            mutable.value = try {
                val apk = fetch(release)
                val verdict = examine(apk)
                UpdateState.Ready(release, apk, signatureChecked = verdict == SignatureVerdict.TRUSTED)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                dir.listFiles()?.forEach { it.delete() }
                UpdateState.Failed(errorFor(e), release)
            }
        }
    }

    private fun fetch(release: Release): File {
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        if (dir.usableSpace < release.sizeBytes + SPARE_BYTES) throw UpdateFailure(UpdateError.NoSpace)
        val part = File(dir, "agni-${release.build}.part")
        val digest = MessageDigest.getInstance("SHA-256")
        var read = 0L
        val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            val code = conn.responseCode
            if (code != 200) throw UpdateFailure(httpError(code, conn::getHeaderField, System.currentTimeMillis()))
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var shown = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        read += n
                        val percent = if (total > 0) (read * 100 / total).toInt().coerceIn(0, 100) else 0
                        if (percent != shown) {
                            shown = percent
                            mutable.value = UpdateState.Downloading(release, percent / 100f)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        val file = File(dir, "agni-${release.build}.apk")
        if (!fileMatches(release, read, digest.digest().hex()) || !part.renameTo(file)) {
            throw UpdateFailure(UpdateError.Damaged)
        }
        return file
    }

    /** Right app, newer, and a key that may replace ours. Throws [UpdateFailure] otherwise. */
    private fun examine(apk: File): SignatureVerdict {
        val pm = context.packageManager
        // Android 9 and 10 fill in a file's certificates only when the old flag is asked for too.
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.path, flags) ?: throw UpdateFailure(UpdateError.Damaged)
        val verdict = signatureVerdict(
            signers(pm.getPackageInfo(context.packageName, flags)), signers(archive),
            historyKnown = Build.VERSION.SDK_INT >= 28,
        )
        apkProblem(
            archive.packageName, PackageInfoCompat.getLongVersionCode(archive),
            context.packageName, currentBuild, verdict,
        )?.let { throw UpdateFailure(it) }
        return verdict
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Signers {
        fun hashes(list: Array<Signature>?) =
            list.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }.toSet()
        if (Build.VERSION.SDK_INT < 28) return Signers(hashes(info.signatures))
        val signing = info.signingInfo ?: return Signers()
        val current = hashes(signing.apkContentsSigners)
        val multiple = signing.hasMultipleSigners()
        return Signers(current, if (multiple) current else hashes(signing.signingCertificateHistory), multiple)
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    /** Downloads of this build or an older one are of no more use. */
    private fun deleteOld() {
        dir.listFiles()?.forEach { file ->
            val build = file.name.removePrefix("agni-").substringBefore('.').toLongOrNull()
            if (build == null || build <= currentBuild) file.delete()
        }
    }

    /** Android requires a one-time "Install unknown apps" permission for Agni. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun allowInstallsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Null if the file is gone (Android may clear the cache); the state then offers a new download. */
    fun installIntent(ready: UpdateState.Ready): Intent? {
        if (!ready.apk.exists()) {
            mutable.value = UpdateState.Available(ready.release)
            return null
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", ready.apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {
        /** Left free beside the download, for the installer. */
        const val SPARE_BYTES = 50L * 1024 * 1024
    }
}
