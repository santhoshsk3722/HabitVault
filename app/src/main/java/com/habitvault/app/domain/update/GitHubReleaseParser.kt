package com.habitvault.app.domain.update

import org.json.JSONException
import org.json.JSONObject

sealed interface ReleaseParseOutcome {
    data class Parsed(val release: GitHubRelease) : ReleaseParseOutcome
    data class Rejected(val reason: String) : ReleaseParseOutcome
}

object GitHubReleaseParser {

    private val SHA256_DIGEST_REGEX = Regex("^sha256:([0-9a-fA-F]{64})$")

    fun parseLatestRelease(rawJson: String): ReleaseParseOutcome {
        if (rawJson.isBlank()) {
            return ReleaseParseOutcome.Rejected("Empty release response from GitHub.")
        }

        val root = try {
            JSONObject(rawJson)
        } catch (e: JSONException) {
            return ReleaseParseOutcome.Rejected("Malformed release JSON: ${e.message}")
        }

        val isDraft = root.optBoolean("draft", false)
        if (isDraft) {
            return ReleaseParseOutcome.Rejected("Release is a draft.")
        }

        val isPrerelease = root.optBoolean("prerelease", false)
        if (isPrerelease) {
            return ReleaseParseOutcome.Rejected("Release is a prerelease.")
        }

        val tagName = root.optString("tag_name", "").trim()
        val parsedVersion = AppVersionParser.parseReleaseVersion(tagName)
            ?: return ReleaseParseOutcome.Rejected("Invalid or unsupported release tag '$tagName'.")

        val assetsArray = root.optJSONArray("assets")
            ?: return ReleaseParseOutcome.Rejected("Release '$tagName' has no downloadable assets.")

        val expectedApkName = "HabitVault-$tagName.apk"
        val validApkAssets = mutableListOf<GitHubReleaseAsset>()

        for (index in 0 until assetsArray.length()) {
            val assetObj = assetsArray.optJSONObject(index) ?: continue
            val name = assetObj.optString("name", "").trim()
            if (!name.endsWith(".apk", ignoreCase = true)) continue

            val downloadUrl = assetObj.optString("browser_download_url", "").trim()
            if (!UpdateUrlValidator.isAllowedHttpsUrl(downloadUrl)) continue

            val sizeBytes = assetObj.optLong("size", 0L)
            if (sizeBytes <= 0L) continue

            val rawDigest = if (assetObj.isNull("digest")) null else assetObj.optString("digest", "")
            val sha256Digest = parseSha256Digest(rawDigest)

            validApkAssets.add(
                GitHubReleaseAsset(
                    name = name,
                    downloadUrl = downloadUrl,
                    sizeBytes = sizeBytes,
                    sha256Digest = sha256Digest
                )
            )
        }

        val matchedAsset = validApkAssets.firstOrNull { it.name.equals(expectedApkName, ignoreCase = true) }
            ?: validApkAssets.singleOrNull { it.name.startsWith("HabitVault-", ignoreCase = true) }
            ?: return ReleaseParseOutcome.Rejected(
                "Release '$tagName' does not contain a valid APK asset matching '$expectedApkName'."
            )

        val title = root.optString("name", "").trim().ifEmpty { "HabitVault $tagName" }
        val body = root.optString("body", "").trim()
        val rawHtmlUrl = root.optString("html_url", "").trim()
        val htmlUrl = if (UpdateUrlValidator.isAllowedReleaseHtmlUrl(rawHtmlUrl)) {
            rawHtmlUrl
        } else {
            UpdateConstants.REPOSITORY_URL
        }
        val publishedAt = root.optString("published_at", "").trim()

        return ReleaseParseOutcome.Parsed(
            GitHubRelease(
                tagName = tagName,
                version = parsedVersion,
                title = title,
                releaseNotes = body,
                htmlUrl = htmlUrl,
                publishedAtIso = publishedAt,
                isPrerelease = false,
                isDraft = false,
                apkAsset = matchedAsset
            )
        )
    }

    fun parseSha256Digest(rawDigest: String?): String? {
        val trimmed = rawDigest?.trim().orEmpty()
        val match = SHA256_DIGEST_REGEX.matchEntire(trimmed) ?: return null
        return match.groupValues[1].lowercase()
    }
}
