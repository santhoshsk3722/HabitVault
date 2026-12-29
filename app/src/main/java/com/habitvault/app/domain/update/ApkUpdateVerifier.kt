package com.habitvault.app.domain.update

import java.io.File

interface ApkUpdateVerifier {
    fun verify(
        apkFile: File,
        expectedAsset: GitHubReleaseAsset,
        installedVersionCode: Long
    ): ApkVerificationResult
}

object ApkMetadataPolicy {

    /**
     * Pure security policy evaluating parsed APK metadata before launching the system installer.
     */
    fun evaluate(
        apkFile: File,
        metadata: ApkMetadata,
        expectedAsset: GitHubReleaseAsset,
        installedVersionCode: Long,
        expectedPackageName: String = UpdateConstants.EXPECTED_PACKAGE_NAME,
        expectedCertSha256: String = UpdateConstants.EXPECTED_RELEASE_CERT_SHA256
    ): ApkVerificationResult {
        if (metadata.fileSizeBytes <= 0L) {
            return ApkVerificationResult.Rejected("Downloaded APK file is empty.")
        }

        if (expectedAsset.sizeBytes > 0L && metadata.fileSizeBytes != expectedAsset.sizeBytes) {
            return ApkVerificationResult.Rejected(
                "APK size mismatch: expected ${expectedAsset.sizeBytes} bytes, got ${metadata.fileSizeBytes} bytes."
            )
        }

        val integrityMode: VerificationIntegrityMode = if (expectedAsset.sha256Digest != null) {
            if (!metadata.fileSha256.equals(expectedAsset.sha256Digest, ignoreCase = true)) {
                return ApkVerificationResult.Rejected(
                    "APK SHA-256 digest mismatch. The download may be corrupted or tampered with."
                )
            }
            if (!metadata.isValidZipWithManifest) {
                return ApkVerificationResult.Rejected("Downloaded file is not a valid Android APK archive.")
            }
            VerificationIntegrityMode.DIGEST_AND_SIGNATURE
        } else {
            // Explicit fallback when GitHub digest is absent: require exact byte size + valid APK archive + signature.
            if (expectedAsset.sizeBytes <= 0L) {
                return ApkVerificationResult.Rejected(
                    "Cannot verify APK integrity: release digest and expected file size are both unavailable."
                )
            }
            if (!metadata.isValidZipWithManifest) {
                return ApkVerificationResult.Rejected(
                    "Downloaded file failed archive integrity verification (missing AndroidManifest.xml)."
                )
            }
            VerificationIntegrityMode.SIZE_ARCHIVE_AND_SIGNATURE_FALLBACK
        }

        if (metadata.packageName != expectedPackageName) {
            return ApkVerificationResult.Rejected(
                "Unexpected package ID '${metadata.packageName}'. Expected '$expectedPackageName'."
            )
        }

        if (metadata.versionCode <= installedVersionCode) {
            return ApkVerificationResult.Rejected(
                "Update rejected: APK versionCode (${metadata.versionCode}) is not newer than installed ($installedVersionCode)."
            )
        }

        val normalizedSigners = metadata.signerSha256List.map { it.lowercase().replace(":", "") }
        val expectedNormalized = expectedCertSha256.lowercase().replace(":", "")
        if (normalizedSigners.isEmpty()) {
            return ApkVerificationResult.Rejected("Downloaded APK contains no valid signing certificate.")
        }
        if (normalizedSigners.size != 1 || normalizedSigners.single() != expectedNormalized) {
            return ApkVerificationResult.Rejected(
                "APK signing certificate does not match the official HabitVault release certificate."
            )
        }

        return ApkVerificationResult.Verified(
            file = apkFile,
            apkVersionCode = metadata.versionCode,
            apkVersionName = metadata.versionName,
            fileSha256 = metadata.fileSha256.lowercase(),
            integrityMode = integrityMode
        )
    }
}
