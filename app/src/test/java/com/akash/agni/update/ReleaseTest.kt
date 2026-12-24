package com.akash.agni.update

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

/** Parses GitHub's real answer for build 17, saved as it came. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [34])
class ReleaseTest {
    private val body = javaClass.classLoader!!.getResource("github-release-build-17.json")!!.readText()

    @Test
    fun readsThePhoneApk() {
        val release = parseRelease(body)!!
        assertEquals(17, release.build)
        assertEquals("https://github.com/AbKathiriya/agni/releases/download/build-17/agni-17.apk", release.apkUrl)
        assertEquals(18084052L, release.sizeBytes)
        assertEquals("b49fa02f544a0765284fbd06c0294c2f26c6839d86238faa1cbe3833f071e4db", release.sha256)
        assertEquals(Instant.parse("2026-12-18T05:26:45Z"), release.published)
    }

    @Test
    fun theWatchApkIsNeverOffered() {
        // The watch APK first in the list, and then as the only APK.
        val watchOnly = body.replace("\"agni-17.apk\"", "\"agni-17.txt\"")
        assertNull(parseRelease(watchOnly))
        val watchFirst = """{"tag_name":"build-3","assets":[
            {"name":"agni-wear-3.apk","browser_download_url":"w","size":1},
            {"name":"agni-3.apk","browser_download_url":"p","size":2}]}"""
        val release = parseRelease(watchFirst)!!
        assertEquals("p", release.apkUrl)
        assertNull(release.sha256)
    }

    @Test
    fun aTagThatIsNotABuildIsIgnored() = assertNull(parseRelease("""{"tag_name":"v1","assets":[]}"""))
}
