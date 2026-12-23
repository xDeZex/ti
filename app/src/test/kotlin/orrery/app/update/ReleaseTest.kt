package orrery.app.update

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import okio.IOException
import org.junit.Test

class ReleaseTest {
    private val hash = "0123456789abcdef".repeat(4)

    private fun json(apk: String = "orrery.apk", sha256: String = hash, size: Long = 1234567) =
        """{"versionCode":57,"versionName":"0.57","apk":"$apk","sha256":"$sha256","size":$size,"notes":"New","x":1}"""

    @Test
    fun `reads the published description and ignores fields it does not know`() {
        assertEquals(Release(57, "0.57", "orrery.apk", hash, 1234567, "New"), Release.parse(json()))
    }

    @Test
    fun `takes the apk from its own release, not from the latest`() {
        assertEquals("https://github.com/xDeZex/ti/releases/download/v57/orrery.apk", Release.parse(json()).apkUrl)
    }

    @Test
    fun `refuses what does not describe a release`() {
        val unusable = listOf("", "<html>", "{}", json(apk = "../v1/orrery.apk"), json(sha256 = "abc"), json(size = 0))
        unusable.forEach { text -> assertFailsWith<IOException>(text) { Release.parse(text) } }
    }
}
