package com.akash.agni.update

import com.akash.agni.update.SignatureVerdict.TRUSTED
import com.akash.agni.update.SignatureVerdict.UNKNOWN
import com.akash.agni.update.SignatureVerdict.UNTRUSTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class UpdateRulesTest {
    private val old = Signers(setOf("old"))
    private val rotated = Signers(current = setOf("new"), history = setOf("old", "new"))

    private fun verdict(installed: Signers, update: Signers, historyKnown: Boolean = true) =
        signatureVerdict(installed, update, historyKnown)

    @Test
    fun sameKeyIsTrusted() {
        assertEquals(TRUSTED, verdict(old, old))
        assertEquals(TRUSTED, verdict(old, old, historyKnown = false))
    }

    @Test
    fun rotatedKeyWithLineageReplacesTheOldOne() {
        assertEquals(TRUSTED, verdict(old, rotated))
        assertEquals(TRUSTED, verdict(rotated, rotated))
    }

    @Test
    fun unknownKeyIsRejected() {
        assertEquals(UNTRUSTED, verdict(old, Signers(setOf("evil"))))
        assertEquals(UNTRUSTED, verdict(old, Signers(setOf("evil"), history = setOf("other", "evil"))))
    }

    @Test
    fun theOldKeyAloneIsRejectedAfterTheRotation() {
        assertEquals(UNTRUSTED, verdict(rotated, old))
    }

    @Test
    fun beforeAndroid9OnlyEqualCertificatesPass() {
        assertEquals(UNTRUSTED, verdict(old, rotated, historyKnown = false))
    }

    @Test
    fun severalSignersMustAllMatch() {
        val both = Signers(setOf("a", "b"), multiple = true)
        assertEquals(TRUSTED, verdict(both, both))
        assertEquals(UNTRUSTED, verdict(Signers(setOf("a")), both))
    }

    @Test
    fun missingInformationIsLeftToAndroid() {
        assertEquals(UNKNOWN, verdict(old, Signers()))
        assertEquals(UNKNOWN, verdict(Signers(), old))
        assertNull(apkProblem("com.akash.agni", 18, "com.akash.agni", 17, UNKNOWN))
    }

    @Test
    fun onlyANewerAgniWithATrustedKeyIsInstalled() {
        val pkg = "com.akash.agni"
        assertNull(apkProblem(pkg, 18, pkg, 17, TRUSTED))
        assertEquals(UpdateError.WrongApp, apkProblem("com.other", 18, pkg, 17, TRUSTED))
        assertEquals(UpdateError.NotNewer, apkProblem(pkg, 17, pkg, 17, TRUSTED))
        assertEquals(UpdateError.NotNewer, apkProblem(pkg, 16, pkg, 17, TRUSTED))
        assertEquals(UpdateError.WrongSignature, apkProblem(pkg, 18, pkg, 17, UNTRUSTED))
    }

    @Test
    fun sizeAndDigestMustMatch() {
        val release = Release(18, "u", 10, "ab", null)
        assertTrue(fileMatches(release, 10, "ab"))
        assertFalse(fileMatches(release, 9, "ab"))
        assertFalse(fileMatches(release, 10, "cd"))
        assertTrue(fileMatches(release.copy(sha256 = null), 10, "cd"))
    }

    private fun http(code: Int, vararg headers: Pair<String, String>) = httpError(code, mapOf(*headers)::get, now = 1_000)

    @Test
    fun githubLimitSaysWhenToTryAgain() {
        assertEquals(
            UpdateError.RateLimited(5_000_000),
            http(403, "X-RateLimit-Remaining" to "0", "X-RateLimit-Reset" to "5000"),
        )
        assertEquals(UpdateError.RateLimited(61_000), http(429, "Retry-After" to "60"))
        assertEquals(UpdateError.RateLimited(null), http(429))
        assertEquals("GitHub limit reached. Try again at 14:05.", UpdateError.RateLimited(1).text { "14:05" })
    }

    @Test
    fun otherFailuresKeepTheirReason() {
        assertEquals(UpdateError.Server(403), http(403, "X-RateLimit-Remaining" to "12"))
        assertEquals(UpdateError.Server(500), http(500))
        assertEquals(UpdateError.NoInternet, errorFor(UnknownHostException("api.github.com")))
        assertEquals(UpdateError.NoSpace, errorFor(IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals(UpdateError.Damaged, errorFor(UpdateFailure(UpdateError.Damaged)))
        assertEquals(UpdateError.BadAnswer, errorFor(IllegalStateException()))
    }
}
