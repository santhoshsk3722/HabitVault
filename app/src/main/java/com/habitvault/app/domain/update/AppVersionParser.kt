package com.habitvault.app.domain.update

object AppVersionParser {

    private val STRICT_RELEASE_REGEX = Regex("^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?$")
    private val INSTALLED_DEV_REGEX = Regex("^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?-dev$")

    /**
     * Parses a published release tag or strict version name (e.g. `v0.26`, `0.26`, `v1.2.3`).
     * Rejects malformed tags, prerelease suffixes, and segments >= 1000.
     *
     * Does NOT invent a remote Android versionCode.
     */
    fun parseReleaseVersion(rawTag: String?): SemanticVersion? {
        val trimmed = rawTag?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = STRICT_RELEASE_REGEX.matchEntire(trimmed) ?: return null

        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        if (major < 0 || minor !in 0..999 || patch !in 0..999) return null
        if (major == 0 && minor == 0 && patch == 0) return null

        return SemanticVersion(major = major, minor = minor, patch = patch, isDevBuild = false)
    }

    /**
     * Parses the currently installed app versionName, supporting local `0.1.0-dev` builds.
     */
    fun parseInstalledVersion(rawVersionName: String?): SemanticVersion? {
        val trimmed = rawVersionName?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        parseReleaseVersion(trimmed)?.let { return it }

        val devMatch = INSTALLED_DEV_REGEX.matchEntire(trimmed) ?: return null
        val major = devMatch.groupValues[1].toIntOrNull() ?: return null
        val minor = devMatch.groupValues[2].toIntOrNull() ?: return null
        val patch = devMatch.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        if (major < 0 || minor !in 0..999 || patch !in 0..999) return null

        return SemanticVersion(major = major, minor = minor, patch = patch, isDevBuild = true)
    }

    fun isRemoteNewer(remoteVersion: SemanticVersion, installedVersionName: String?): Boolean {
        val installed = parseInstalledVersion(installedVersionName) ?: return false
        return remoteVersion > installed
    }
}
