package com.habitvault.app.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.habitvault.app.domain.update.ApkMetadata
import com.habitvault.app.domain.update.ApkMetadataPolicy
import com.habitvault.app.domain.update.ApkUpdateVerifier
import com.habitvault.app.domain.update.ApkVerificationResult
import com.habitvault.app.domain.update.GitHubReleaseAsset
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

class AndroidApkUpdateVerifier(
    context: Context
) : ApkUpdateVerifier {

    private val packageManager = context.applicationContext.packageManager

    override fun verify(
        apkFile: File,
        expectedAsset: GitHubReleaseAsset,
        installedVersionCode: Long
    ): ApkVerificationResult {
        if (!apkFile.isFile) {
            return ApkVerificationResult.Rejected("Downloaded APK file does not exist.")
        }

        val fileSize = apkFile.length()
        if (fileSize <= 0L) {
            return ApkVerificationResult.Rejected("Downloaded APK file is empty.")
        }

        val fileSha256 = try {
            computeSha256Hex(apkFile)
        } catch (e: Exception) {
            return ApkVerificationResult.Rejected("Failed to compute APK SHA-256: ${e.message}")
        }

        val isValidArchive = hasAndroidManifestInZip(apkFile)
        if (!isValidArchive) {
            return ApkVerificationResult.Rejected("Downloaded file is not a valid Android APK archive.")
        }

        val packageInfo = readArchivePackageInfo(apkFile.absolutePath)
            ?: return ApkVerificationResult.Rejected("Android could not parse the downloaded APK package info.")

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }

        val signers = extractSignerSha256s(packageInfo)
        val metadata = ApkMetadata(
            packageName = packageInfo.packageName.orEmpty(),
            versionCode = versionCode,
            versionName = packageInfo.versionName,
            signerSha256List = signers,
            fileSizeBytes = fileSize,
            fileSha256 = fileSha256,
            isValidZipWithManifest = true
        )

        return ApkMetadataPolicy.evaluate(
            apkFile = apkFile,
            metadata = metadata,
            expectedAsset = expectedAsset,
            installedVersionCode = installedVersionCode
        )
    }

    private fun readArchivePackageInfo(apkPath: String): PackageInfo? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                packageManager.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
            info?.applicationInfo?.let { appInfo ->
                appInfo.sourceDir = apkPath
                appInfo.publicSourceDir = apkPath
            }
            info
        } catch (_: Exception) {
            null
        }
    }

    private fun extractSignerSha256s(packageInfo: PackageInfo): List<String> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = packageInfo.signingInfo ?: return emptyList()
                val signatures = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                } ?: return emptyList()
                // For rotated single-signer history, the current active signer is the last entry.
                val effective = if (!signingInfo.hasMultipleSigners() && signatures.size > 1) {
                    arrayOf(signatures.last())
                } else {
                    signatures
                }
                effective.map { sha256Hex(it.toByteArray()) }
            } else {
                @Suppress("DEPRECATION")
                val signatures = packageInfo.signatures ?: return emptyList()
                signatures.map { sha256Hex(it.toByteArray()) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun computeSha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            return digest.digest(bytes).joinToString("") { "%02x".format(it) }
        }

        fun hasAndroidManifestInZip(file: File): Boolean = try {
            ZipFile(file).use { zip ->
                zip.getEntry("AndroidManifest.xml") != null
            }
        } catch (_: Exception) {
            false
        }
    }
}
