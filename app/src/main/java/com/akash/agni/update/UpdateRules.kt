package com.akash.agni.update

import java.io.IOException

/** Why a check or an update failed. */
sealed interface UpdateError {
    data object NoInternet : UpdateError
    /** [retryAt] is in epoch milliseconds, when GitHub says. */
    data class RateLimited(val retryAt: Long?) : UpdateError
    data class Server(val code: Int) : UpdateError
    data object BadAnswer : UpdateError
    data object NoSpace : UpdateError
    data object Damaged : UpdateError
    data object WrongApp : UpdateError
    data object NotNewer : UpdateError
    data object WrongSignature : UpdateError

    /** Plain words; [time] writes a clock time such as "14:05". */
    fun text(time: (Long) -> String): String = when (this) {
        NoInternet -> "No internet connection, or it dropped."
        is RateLimited -> "GitHub limit reached. Try again ${retryAt?.let { "at ${time(it)}" } ?: "later"}."
        is Server -> "GitHub answered with error $code. Try again later."
        BadAnswer -> "GitHub sent an answer that could not be read."
        NoSpace -> "There is not enough free space for the update."
        Damaged -> "The downloaded file is damaged. Try again."
        WrongApp -> "The downloaded file is not Agni, so it was not installed."
        NotNewer -> "The downloaded file is not newer than the app you have."
        WrongSignature -> "The downloaded file is not signed with your app's key, so it was not installed."
    }
}

class UpdateFailure(val error: UpdateError) : IOException(error.toString())

/** An answer other than 200. GitHub uses 403 or 429 for its limit, and says when it ends. */
fun httpError(code: Int, header: (String) -> String?, now: Long): UpdateError {
    val retryAfter = header("Retry-After")?.toLongOrNull()
    val used = header("X-RateLimit-Remaining") == "0"
    if (code != 429 && !(code == 403 && (used || retryAfter != null))) return UpdateError.Server(code)
    val reset = header("X-RateLimit-Reset")?.toLongOrNull()
    return UpdateError.RateLimited(
        when {
            retryAfter != null -> now + retryAfter * 1000
            used && reset != null -> reset * 1000
            else -> null
        },
    )
}

fun errorFor(e: Throwable): UpdateError = when {
    e is UpdateFailure -> e.error
    generateSequence(e) { it.cause }.any { "ENOSPC" in it.message.orEmpty() } -> UpdateError.NoSpace
    e is IOException -> UpdateError.NoInternet
    else -> UpdateError.BadAnswer
}

/** A package's signing certificates, as hashes. */
data class Signers(
    /** What signs it now. */
    val current: Set<String> = emptySet(),
    /** With Android key rotation, the older certificates and the current one. */
    val history: Set<String> = current,
    val multiple: Boolean = false,
)

enum class SignatureVerdict { TRUSTED, UNTRUSTED, UNKNOWN }

/**
 * May [update] replace [installed]? Its certificate history must contain the installed app's current
 * certificate, so a new key with a lineage passes and, after the rotation, the old key alone does not.
 * Without history (before Android 9) or with several signers, the certificates must be the same.
 * UNKNOWN when Android did not report them; its installer still refuses a wrong key.
 */
fun signatureVerdict(installed: Signers, update: Signers, historyKnown: Boolean): SignatureVerdict {
    if (installed.current.isEmpty() || update.current.isEmpty()) return SignatureVerdict.UNKNOWN
    val trusted = if (!historyKnown || installed.multiple || update.multiple) {
        installed.current == update.current
    } else {
        (update.history + update.current).containsAll(installed.current)
    }
    return if (trusted) SignatureVerdict.TRUSTED else SignatureVerdict.UNTRUSTED
}

/** What is wrong with a downloaded APK, or null. [signature] UNKNOWN is left to Android's installer. */
fun apkProblem(
    packageName: String, versionCode: Long, installedPackage: String, installedVersionCode: Long,
    signature: SignatureVerdict,
): UpdateError? = when {
    packageName != installedPackage -> UpdateError.WrongApp
    versionCode <= installedVersionCode -> UpdateError.NotNewer
    signature == SignatureVerdict.UNTRUSTED -> UpdateError.WrongSignature
    else -> null
}

/** Size and digest of the download against what the release says. */
fun fileMatches(release: Release, size: Long, sha256: String): Boolean =
    (release.sizeBytes <= 0 || size == release.sizeBytes) && (release.sha256 == null || sha256 == release.sha256)
