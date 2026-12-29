package com.habitvault.app.data.update

import com.habitvault.app.domain.update.AppVersionParser
import com.habitvault.app.domain.update.GitHubReleaseAsset
import com.habitvault.app.domain.update.GitHubReleaseParser
import com.habitvault.app.domain.update.ReleaseCheckResult
import com.habitvault.app.domain.update.ReleaseParseOutcome
import com.habitvault.app.domain.update.UpdateConstants
import com.habitvault.app.domain.update.UpdateUrlValidator
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

sealed interface DownloadOutcome {
    data class Success(val file: File) : DownloadOutcome
    data class Failure(val message: String, val isTransient: Boolean) : DownloadOutcome
}

interface ReleaseApiClient {
    fun fetchLatestRelease(installedVersionName: String): ReleaseCheckResult
    fun downloadApk(
        asset: GitHubReleaseAsset,
        destinationDir: File,
        onProgress: (percent: Int) -> Unit
    ): DownloadOutcome
}

class GitHubReleaseClient(
    private val apiUrl: String = UpdateConstants.LATEST_RELEASE_API_URL,
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 30_000
) : ReleaseApiClient {

    override fun fetchLatestRelease(installedVersionName: String): ReleaseCheckResult {
        if (!UpdateUrlValidator.isAllowedGitHubApiUrl(apiUrl)) {
            return ReleaseCheckResult.Failure("Disallowed GitHub API URL.", isTransient = false)
        }

        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", "HabitVault-Android/$installedVersionName")
            }

            val code = connection.responseCode
            val rateRemaining = connection.getHeaderField("X-RateLimit-Remaining")?.toLongOrNull()
            val retryAfterSeconds = connection.getHeaderField("Retry-After")?.toLongOrNull()

            when {
                code == 429 || (code == 403 && rateRemaining == 0L) -> {
                    ReleaseCheckResult.RateLimited(retryAfterSeconds)
                }
                code == 404 -> {
                    ReleaseCheckResult.NoInstallableRelease("No published GitHub release found yet.")
                }
                code in 500..599 -> {
                    ReleaseCheckResult.Failure("GitHub returned server error HTTP $code.", isTransient = true)
                }
                code != HttpURLConnection.HTTP_OK -> {
                    ReleaseCheckResult.Failure("GitHub API returned HTTP $code.", isTransient = false)
                }
                else -> {
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    when (val parsed = GitHubReleaseParser.parseLatestRelease(body)) {
                        is ReleaseParseOutcome.Rejected -> {
                            ReleaseCheckResult.NoInstallableRelease(parsed.reason)
                        }
                        is ReleaseParseOutcome.Parsed -> {
                            val release = parsed.release
                            if (AppVersionParser.isRemoteNewer(release.version, installedVersionName)) {
                                ReleaseCheckResult.UpdateAvailable(release)
                            } else {
                                ReleaseCheckResult.UpToDate(release.tagName)
                            }
                        }
                    }
                }
            }
        } catch (e: IOException) {
            ReleaseCheckResult.Failure("Network error: ${e.message ?: "Unable to reach GitHub."}", isTransient = true)
        } catch (e: Exception) {
            ReleaseCheckResult.Failure("Update check failed: ${e.message ?: "Unexpected error."}", isTransient = false)
        } finally {
            connection?.disconnect()
        }
    }

    override fun downloadApk(
        asset: GitHubReleaseAsset,
        destinationDir: File,
        onProgress: (percent: Int) -> Unit
    ): DownloadOutcome {
        if (!UpdateUrlValidator.isAllowedHttpsUrl(asset.downloadUrl)) {
            return DownloadOutcome.Failure("Download URL is not an allowed GitHub release host.", isTransient = false)
        }
        if (asset.sizeBytes <= 0L) {
            return DownloadOutcome.Failure("Release APK asset has an invalid size.", isTransient = false)
        }
        if (!destinationDir.exists() && !destinationDir.mkdirs()) {
            return DownloadOutcome.Failure("Unable to create update cache directory.", isTransient = false)
        }

        val safeName = sanitizeFileName(asset.name)
        val partFile = File(destinationDir, "$safeName.part")
        val targetFile = File(destinationDir, safeName)
        if (partFile.exists()) partFile.delete()

        var currentUrl = asset.downloadUrl
        var redirects = 0

        while (redirects <= MAX_REDIRECTS) {
            if (!UpdateUrlValidator.isAllowedHttpsUrl(currentUrl)) {
                partFile.delete()
                return DownloadOutcome.Failure("Redirect target is not an allowed GitHub domain.", isTransient = false)
            }

            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "HabitVault-Android")
                }

                val status = connection.responseCode
                if (status in REDIRECT_CODES) {
                    val location = connection.getHeaderField("Location")
                    if (location.isNullOrBlank()) {
                        return DownloadOutcome.Failure("Download redirect missing Location header.", isTransient = false)
                    }
                    val resolved = URI(currentUrl).resolve(location).toString()
                    currentUrl = resolved
                    redirects++
                    continue
                }

                if (status == 429 || status in 500..599) {
                    return DownloadOutcome.Failure("GitHub download returned HTTP $status.", isTransient = true)
                }
                if (status != HttpURLConnection.HTTP_OK) {
                    return DownloadOutcome.Failure("Download failed with HTTP $status.", isTransient = false)
                }

                val contentLength = connection.contentLengthLong
                if (contentLength > 0L && contentLength != asset.sizeBytes) {
                    return DownloadOutcome.Failure(
                        "Unexpected download size: server reported $contentLength bytes, expected ${asset.sizeBytes}.",
                        isTransient = false
                    )
                }

                var totalRead = 0L
                var lastReportedPercent = -1
                onProgress(0)

                connection.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            totalRead += read
                            if (totalRead > asset.sizeBytes) {
                                throw IOException("Downloaded data exceeded expected APK size.")
                            }
                            output.write(buffer, 0, read)
                            val percent = ((totalRead * 100L) / asset.sizeBytes).toInt().coerceIn(0, 100)
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                onProgress(percent)
                            }
                        }
                        output.flush()
                    }
                }

                if (totalRead <= 0L) {
                    partFile.delete()
                    return DownloadOutcome.Failure("Downloaded APK file is empty.", isTransient = true)
                }
                if (totalRead != asset.sizeBytes) {
                    partFile.delete()
                    return DownloadOutcome.Failure(
                        "Incomplete download: received $totalRead of ${asset.sizeBytes} bytes.",
                        isTransient = true
                    )
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                onProgress(100)
                return DownloadOutcome.Success(targetFile)
            } catch (e: IOException) {
                partFile.delete()
                return DownloadOutcome.Failure(
                    "Download interrupted: ${e.message ?: "Network error."}",
                    isTransient = true
                )
            } catch (e: Exception) {
                partFile.delete()
                return DownloadOutcome.Failure(
                    "Download failed: ${e.message ?: "Unexpected error."}",
                    isTransient = false
                )
            } finally {
                connection?.disconnect()
            }
        }

        partFile.delete()
        return DownloadOutcome.Failure("Too many redirects while downloading APK.", isTransient = false)
    }

    private fun sanitizeFileName(rawName: String): String =
        rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")

    companion object {
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(
            HttpURLConnection.HTTP_MOVED_PERM,
            HttpURLConnection.HTTP_MOVED_TEMP,
            HttpURLConnection.HTTP_SEE_OTHER,
            307,
            308
        )
    }
}
