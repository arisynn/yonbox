package id.yonbox.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {

    private val mixedAssets = listOf(
        GithubAssetDto("Yonbox-Beta-debug.apk", "https://example.com/beta-dbg.apk", 17_000_000),
        GithubAssetDto("Yonbox-Beta-release.apk", "https://example.com/beta-rel.apk", 8_300_000),
        GithubAssetDto("Yonbox-Official-release.apk", "https://example.com/off-rel.apk", 8_300_000),
        GithubAssetDto("sha256sums.txt", "https://example.com/sha256sums.txt", 256)
    )

    @Test
    fun `selectApkAsset picks strictly matching channel release APK and skips debug`() {
        val official = UpdateChecker.selectApkAsset(mixedAssets, isBetaChannel = false)
        assertEquals("Yonbox-Official-release.apk", official?.name)

        val beta = UpdateChecker.selectApkAsset(mixedAssets, isBetaChannel = true)
        assertEquals("Yonbox-Beta-release.apk", beta?.name)
    }

    @Test
    fun `selectApkAsset supports legacy v0_1_0 single release APK name on official channel`() {
        val legacyAssets = listOf(
            GithubAssetDto("Yonbox-release.apk", "https://example.com/legacy.apk", 8_200_000),
            GithubAssetDto("sha256sums.txt", "https://example.com/sums.txt", 128)
        )
        assertEquals("Yonbox-release.apk", UpdateChecker.selectApkAsset(legacyAssets, isBetaChannel = false)?.name)
        assertNull(UpdateChecker.selectApkAsset(legacyAssets, isBetaChannel = true))
    }

    @Test
    fun `parseSha256ForAsset extracts matching 64-char sha256 digest cleanly`() {
        val raw = """
            aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa  Yonbox-Official-release.apk
            bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb *dist/Yonbox-Beta-release.apk
            not-a-valid-hash  Yonbox-Beta-debug.apk
        """.trimIndent()

        assertEquals(
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
            UpdateChecker.parseSha256ForAsset(raw, "Yonbox-Official-release.apk")
        )
        assertEquals(
            "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            UpdateChecker.parseSha256ForAsset(raw, "Yonbox-Beta-release.apk")
        )
        assertNull(UpdateChecker.parseSha256ForAsset(raw, "Yonbox-Beta-debug.apk"))
        assertNull(UpdateChecker.parseSha256ForAsset(raw, "nonexistent.apk"))
    }
}
