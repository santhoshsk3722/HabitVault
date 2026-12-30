package com.habitvault.app.domain.update

import java.io.File

object UpdateConstants {
    const val REPOSITORY_OWNER = "santhoshsk3722"
    const val REPOSITORY_NAME = "HabitVault"
    const val REPOSITORY_URL = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME"
    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/latest"

    const val EXPECTED_PACKAGE_NAME = "com.habitvault.app"

    // Established HabitVault permanent release signing certificate SHA-256 (lowercase, no colons).
    const val EXPECTED_RELEASE_CERT_SHA256 =
        "aeda07345d7de96fbbb99e08cae848c3393d4197fd573b3532b6fcac605481b0"

    const val PERIODIC_CHECK_HOURS = 6L
    const val FOREGROUND_CHECK_THROTTLE_MILLIS = 6L * 60L * 60L * 1_000L // 6 hours
    const val REMINDER_COOLDOWN_MILLIS = 72L * 60L * 60L * 1_000L // 72 hours after selecting Later
    const val MAX_DOWNLOAD_RETRIES = 3
}

data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val isDevBuild: Boolean = false
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int {
        val majorCmp = major.compareTo(other.major)
        if (majorCmp != 0) return majorCmp
        val minorCmp = minor.compareTo(other.minor)
        if (minorCmp != 0) return minorCmp
        val patchCmp = patch.compareTo(other.patch)
        if (patchCmp != 0) return patchCmp
        // A dev build (e.g. 0.1.0-dev) is considered older than the released 0.1.0.
        return when {
            isDevBuild && !other.isDevBuild -> -1
            !isDevBuild && other.isDevBuild -> 1
            else -> 0
        }
    }

    fun toVersionCode(): Long = major * 1_000_000L + minor * 1_000L + patch
}

data class GitHubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256Digest: String?
)

data class GitHubRelease(
    val tagName: String,
    val version: SemanticVersion,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAtIso: String,
    val isPrerelease: Boolean,
    val isDraft: Boolean,
    val apkAsset: GitHubReleaseAsset
)

sealed interface ReleaseCheckResult {
    data class UpdateAvailable(val release: GitHubRelease) : ReleaseCheckResult
    data class UpToDate(val latestTag: String?) : ReleaseCheckResult
    data class NoInstallableRelease(val reason: String) : ReleaseCheckResult
    data class RateLimited(val retryAfterSeconds: Long?) : ReleaseCheckResult
    data class Failure(val message: String, val isTransient: Boolean) : ReleaseCheckResult
}

enum class VerificationIntegrityMode {
    DIGEST_AND_SIGNATURE,
    SIZE_ARCHIVE_AND_SIGNATURE_FALLBACK
}

data class ApkMetadata(
    val packageName: String,
    val versionCode: Long,
    val versionName: String?,
    val signerSha256List: List<String>,
    val fileSizeBytes: Long,
    val fileSha256: String,
    val isValidZipWithManifest: Boolean
)

sealed interface ApkVerificationResult {
    data class Verified(
        val file: File,
        val apkVersionCode: Long,
        val apkVersionName: String?,
        val fileSha256: String,
        val integrityMode: VerificationIntegrityMode
    ) : ApkVerificationResult

    data class Rejected(val reason: String) : ApkVerificationResult
}

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    INSTALLING,
    INSTALL_CANCELLED,
    ERROR
}

data class AppUpdateState(
    val installedVersionName: String = "",
    val installedVersionCode: Long = 0L,
    val status: UpdateStatus = UpdateStatus.IDLE,
    val availableRelease: GitHubRelease? = null,
    val isPromptDismissed: Boolean = false,
    val lastCheckEpochMillis: Long = 0L,
    val downloadProgressPercent: Int = 0,
    val downloadedApkPath: String? = null,
    val downloadedVersionName: String? = null,
    val verificationMode: VerificationIntegrityMode? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val justUpgradedToVersion: String? = null
)
