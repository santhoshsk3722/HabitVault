package com.habitvault.app.domain.update

import java.net.URI

object UpdateUrlValidator {

    val ALLOWED_RELEASE_ASSET_HOSTS: Set<String> = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    fun isAllowedHttpsUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }

        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        val port = uri.port
        if (port != -1 && port != 443) return false
        val host = uri.host?.lowercase() ?: return false
        return host in ALLOWED_RELEASE_ASSET_HOSTS
    }

    fun isAllowedGitHubApiUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        return "https".equals(uri.scheme, ignoreCase = true) &&
            uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            "api.github.com".equals(uri.host, ignoreCase = true)
    }

    fun isAllowedReleaseHtmlUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        return "https".equals(uri.scheme, ignoreCase = true) &&
            uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            "github.com".equals(uri.host, ignoreCase = true)
    }
}
