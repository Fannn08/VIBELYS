package com.zann.music

import com.zann.music.data.update.AppVersion
import com.zann.music.data.update.ReleaseApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    private fun v(s: String) = AppVersion.parse(s)!!

    @Test fun versionsCompareNumerically() {
        assertTrue(v("v1.10.0") > v("1.9.9"))
        assertTrue(v("1.5.0") > v("1.4.1"))
        assertEquals(0, v("1.5").compareTo(v("1.5.0")))
        assertTrue(v("1.5.0") > v("1.5.0-beta2"))
        assertNull(AppVersion.parse("nightly"))
    }

    private val BASE = "https://vibelys.example.workers.dev"
    private val SHA = "a".repeat(64)

    @Test fun parsesLatestReleaseFromOwnServer() {
        val json = """
            {"ok":true,"release":{"version":"2.1.18","version_code":2118,"size":8000000,"sha256":"$SHA",
             "url":"/v1/update/apk/2.1.18","notes":"### Yang baru\n- **API Streak** dari owner"}}
        """.trimIndent()
        val r = requireNotNull(ReleaseApi.parse(json, BASE))
        assertEquals("2.1.18", r.version.toString())
        assertEquals("$BASE/v1/update/apk/2.1.18", r.apkUrl)
        assertEquals(8000000L, r.apkSize)
        assertEquals(SHA, r.sha256)
        assertEquals("Yang baru\n• API Streak dari owner", r.notes)
        assertTrue("tidak ada GitHub di alamat unduh", !r.apkUrl.contains("github", ignoreCase = true))
    }

    @Test fun noReleaseOrUnsafeUrlIsIgnored() {
        assertNull(ReleaseApi.parse("""{"ok":true,"release":null}""", BASE))
        // Alamat absolut ke host lain tidak boleh dipakai (kunci app tidak boleh keluar dari server kita).
        assertNull(ReleaseApi.parse("""{"release":{"version":"2.1.18","url":"https://evil.example/a.apk","size":1,"sha256":"$SHA"}}""", BASE))
        // Server tanpa HTTPS ditolak.
        assertNull(ReleaseApi.parse("""{"release":{"version":"2.1.18","url":"/v1/update/apk/2.1.18","size":1,"sha256":"$SHA"}}""", "http://x"))
        assertNull(ReleaseApi.parse("""{"release":{"version":"nightly","url":"/v1/update/apk/x","size":1,"sha256":"$SHA"}}""", BASE))
    }

    @Test fun badChecksumIsDroppedSoDownloadFailsClosed() {
        val r = requireNotNull(ReleaseApi.parse("""{"release":{"version":"2.1.18","url":"/v1/update/apk/2.1.18","size":1,"sha256":"zzz"}}""", BASE))
        assertNull(r.sha256)
    }
}
