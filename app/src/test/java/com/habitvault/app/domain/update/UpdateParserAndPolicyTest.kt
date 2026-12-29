package com.habitvault.app.domain.update

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class UpdateParserAndPolicyTest {

    private val sampleDigest = "1".repeat(64)
    private val validCert = UpdateConstants.EXPECTED_RELEASE_CERT_SHA256

    private fun releaseJson(
        tagName: String = "v0.26",
        draft: Boolean = false,
        prerelease: Boolean = false,
        assetsJson: String = """
            [
              {
                "name": "HabitVault-$tagName.apk",
                "browser_download_url": "https://github.com/santhoshsk3722/HabitVault/releases/download/$tagName/HabitVault-$tagName.apk",
                "size": 15200000,
                "digest": "sha256:$sampleDigest"
              }
            ]
        """.trimIndent()
    ): String = """
        {
          "tag_name": "$tagName",
          "name": "HabitVault $tagName",
          "body": "- Actionable reminders\n- In-app updates",
          "html_url": "https://github.com/santhoshsk3722/HabitVault/releases/tag/$tagName",
          "published_at": "2026-12-30T10:00:00Z",
          "draft": $draft,
          "prerelease": $prerelease,
          "assets": $assetsJson
        }
    """.trimIndent()

    @Test
    fun parsesValidLatestReleaseWithDigestAndWithoutDigest() {
        val withDigest = GitHubReleaseParser.parseLatestRelease(releaseJson("v0.26"))
        assertTrue(withDigest is ReleaseParseOutcome.Parsed)
        val release = (withDigest as ReleaseParseOutcome.Parsed).release
        assertEquals("v0.26", release.tagName)
        assertEquals(SemanticVersion(0, 26, 0), release.version)
        assertEquals("HabitVault-v0.26.apk", release.apkAsset.name)
        assertEquals(15_200_000L, release.apkAsset.sizeBytes)
        assertEquals(sampleDigest, release.apkAsset.sha256Digest)
        assertTrue(release.releaseNotes.contains("In-app updates"))

        val withoutDigestJson = releaseJson(
            tagName = "v0.27",
            assetsJson = """
                [
                  {
                    "name": "HabitVault-v0.27.apk",
                    "browser_download_url": "https://objects.githubusercontent.com/some/path/HabitVault-v0.27.apk",
                    "size": 16000000
                  }
                ]
            """.trimIndent()
        )
        val withoutDigest = GitHubReleaseParser.parseLatestRelease(withoutDigestJson)
        assertTrue(withoutDigest is ReleaseParseOutcome.Parsed)
        assertNull((withoutDigest as ReleaseParseOutcome.Parsed).release.apkAsset.sha256Digest)
    }

    @Test
    fun rejectsDraftPrereleaseMissingApkAndMalformedTags() {
        assertTrue(GitHubReleaseParser.parseLatestRelease(releaseJson(draft = true)) is ReleaseParseOutcome.Rejected)
        assertTrue(GitHubReleaseParser.parseLatestRelease(releaseJson(prerelease = true)) is ReleaseParseOutcome.Rejected)
        assertTrue(
            GitHubReleaseParser.parseLatestRelease(releaseJson(assetsJson = "[]")) is ReleaseParseOutcome.Rejected
        )
        assertTrue(
            GitHubReleaseParser.parseLatestRelease(
                releaseJson(
                    tagName = "v0.26",
                    assetsJson = """
                        [{"name": "notes.txt", "browser_download_url": "https://github.com/santhoshsk3722/HabitVault/releases/download/v0.26/notes.txt", "size": 120}]
                    """.trimIndent()
                )
            ) is ReleaseParseOutcome.Rejected
        )
        assertTrue(GitHubReleaseParser.parseLatestRelease(releaseJson(tagName = "latest")) is ReleaseParseOutcome.Rejected)
        assertTrue(GitHubReleaseParser.parseLatestRelease(releaseJson(tagName = "v0.26-beta")) is ReleaseParseOutcome.Rejected)
        assertTrue(GitHubReleaseParser.parseLatestRelease(releaseJson(tagName = "v0.1000.0")) is ReleaseParseOutcome.Rejected)
        assertTrue(GitHubReleaseParser.parseLatestRelease(releaseJson(tagName = "v0.0.0")) is ReleaseParseOutcome.Rejected)
        assertTrue(GitHubReleaseParser.parseLatestRelease("") is ReleaseParseOutcome.Rejected)
    }

    @Test
    fun rejectsArbitraryOrInsecureDownloadUrls() {
        assertTrue(
            UpdateUrlValidator.isAllowedHttpsUrl(
                "https://github.com/santhoshsk3722/HabitVault/releases/download/v0.26/HabitVault-v0.26.apk"
            )
        )
        assertTrue(
            UpdateUrlValidator.isAllowedHttpsUrl(
                "https://release-assets.githubusercontent.com/github-production-release-asset/123"
            )
        )
        assertFalse(UpdateUrlValidator.isAllowedHttpsUrl("http://github.com/a/b.apk"))
        assertFalse(UpdateUrlValidator.isAllowedHttpsUrl("https://evil.com/HabitVault-v0.26.apk"))
        assertFalse(UpdateUrlValidator.isAllowedHttpsUrl("https://github.com.evil.com/HabitVault-v0.26.apk"))
        assertFalse(UpdateUrlValidator.isAllowedHttpsUrl("https://user:pass@github.com/a/b.apk"))
        assertFalse(UpdateUrlValidator.isAllowedHttpsUrl("https://github.com:8443/a/b.apk"))

        val badAssetJson = releaseJson(
            tagName = "v0.26",
            assetsJson = """
                [{"name": "HabitVault-v0.26.apk", "browser_download_url": "https://evil.com/HabitVault-v0.26.apk", "size": 15200000}]
            """.trimIndent()
        )
        assertTrue(GitHubReleaseParser.parseLatestRelease(badAssetJson) is ReleaseParseOutcome.Rejected)
    }

    @Test
    fun comparesSemanticVersionsNumericallyAndHandlesDevAndDowngrades() {
        val v09 = AppVersionParser.parseReleaseVersion("v0.9")!!
        val v010 = AppVersionParser.parseReleaseVersion("v0.10")!!
        val v025 = AppVersionParser.parseReleaseVersion("v0.25")!!
        val v026 = AppVersionParser.parseReleaseVersion("v0.26")!!
        val v0261 = AppVersionParser.parseReleaseVersion("v0.26.1")!!
        val v100 = AppVersionParser.parseReleaseVersion("v1.0.0")!!

        // Non-lexicographic check: 0.10 > 0.9
        assertTrue(v010 > v09)
        assertTrue(v026 > v025)
        assertTrue(v0261 > v026)
        assertTrue(v100 > v0261)

        // New release vs identical vs downgrade
        assertTrue(AppVersionParser.isRemoteNewer(v026, "0.25"))
        assertFalse(AppVersionParser.isRemoteNewer(v026, "0.26"))
        assertFalse(AppVersionParser.isRemoteNewer(v025, "0.26"))

        // Local dev build
        assertTrue(AppVersionParser.isRemoteNewer(v026, "0.1.0-dev"))
        assertTrue(AppVersionParser.isRemoteNewer(AppVersionParser.parseReleaseVersion("v0.1.0")!!, "0.1.0-dev"))

        // Malformed tags
        assertNull(AppVersionParser.parseReleaseVersion("not-a-version"))
        assertNull(AppVersionParser.parseReleaseVersion("v1.2-rc1"))
    }

    @Test
    fun apkPolicyEnforcesPackageIdSignatureDigestDowngradeAndExplicitFallback() {
        val dummyFile = File("HabitVault-v0.26.apk")
        val assetWithDigest = GitHubReleaseAsset(
            name = "HabitVault-v0.26.apk",
            downloadUrl = "https://github.com/santhoshsk3722/HabitVault/releases/download/v0.26/HabitVault-v0.26.apk",
            sizeBytes = 1000L,
            sha256Digest = sampleDigest
        )
        val validMeta = ApkMetadata(
            packageName = UpdateConstants.EXPECTED_PACKAGE_NAME,
            versionCode = 26_000L,
            versionName = "0.26",
            signerSha256List = listOf(validCert),
            fileSizeBytes = 1000L,
            fileSha256 = sampleDigest,
            isValidZipWithManifest = true
        )

        // Valid digest + signature
        val verified = ApkMetadataPolicy.evaluate(dummyFile, validMeta, assetWithDigest, installedVersionCode = 25_000L)
        assertTrue(verified is ApkVerificationResult.Verified)
        assertEquals(
            VerificationIntegrityMode.DIGEST_AND_SIGNATURE,
            (verified as ApkVerificationResult.Verified).integrityMode
        )

        // SHA-256 mismatch
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(fileSha256 = "2".repeat(64)),
                assetWithDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )

        // Wrong signing cert
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(signerSha256List = listOf("f".repeat(64))),
                assetWithDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )

        // Extra untrusted multi-signer
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(signerSha256List = listOf(validCert, "e".repeat(64))),
                assetWithDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )

        // Wrong package ID
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(packageName = "com.evil.habitvault"),
                assetWithDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )

        // Downgrade / equal versionCode
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(versionCode = 25_000L),
                assetWithDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(versionCode = 24_000L),
                assetWithDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )

        // Explicit fallback when GitHub digest is absent
        val assetWithoutDigest = assetWithDigest.copy(sha256Digest = null)
        val fallbackVerified = ApkMetadataPolicy.evaluate(
            dummyFile,
            validMeta,
            assetWithoutDigest,
            installedVersionCode = 25_000L
        )
        assertTrue(fallbackVerified is ApkVerificationResult.Verified)
        assertEquals(
            VerificationIntegrityMode.SIZE_ARCHIVE_AND_SIGNATURE_FALLBACK,
            (fallbackVerified as ApkVerificationResult.Verified).integrityMode
        )

        // Fallback rejects missing AndroidManifest.xml / corrupt archive
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(isValidZipWithManifest = false),
                assetWithoutDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )

        // Fallback rejects size mismatch
        assertTrue(
            ApkMetadataPolicy.evaluate(
                dummyFile,
                validMeta.copy(fileSizeBytes = 999L),
                assetWithoutDigest,
                installedVersionCode = 25_000L
            ) is ApkVerificationResult.Rejected
        )
    }
}
