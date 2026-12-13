package com.glassfinderpro.aakif

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Strict pre-install APK verifier and resumable HTTP Range decision helpers.
 *
 * Verifies every downloaded APK before handing it to PackageInstaller or Android's installer:
 * 1. Valid ZIP/APK header and minimum size (> 1 MB)
 * 2. Exact package name match (`context.packageName`)
 * 3. Strictly higher `versionCode` than the currently installed build
 * 4. Same signing certificate SHA-256 digest (supporting Android v3 key rotation lineage)
 */
sealed class ApkVerificationResult {
    data class Valid(
        val packageName: String,
        val versionName: String,
        val versionCode: Long
    ) : ApkVerificationResult()

    data class PackageMismatch(
        val expectedPackage: String,
        val actualPackage: String
    ) : ApkVerificationResult()

    data class VersionNotNewer(
        val installedVersionCode: Long,
        val candidateVersionCode: Long
    ) : ApkVerificationResult()

    data class SignatureMismatch(
        val reason: String
    ) : ApkVerificationResult()

    data class CorruptApk(
        val reason: String
    ) : ApkVerificationResult()
}

enum class RangeResponseAction {
    APPEND_PARTIAL,
    RESTART_FULL,
    ALREADY_COMPLETE,
    RESET_AND_RETRY
}

data class RangeDecision(
    val action: RangeResponseAction,
    val startOffsetBytes: Long,
    val totalBytes: Long
)

object AppUpdateVerifier {
    private const val MIN_VALID_APK_BYTES = 1_000_000L
    private val CONTENT_RANGE_REGEX = Regex("""^bytes\s+(\d+)-(\d+)/(\d+|\*)$""", RegexOption.IGNORE_CASE)
    private val CONTENT_RANGE_UNSATISFIED_REGEX = Regex("""^bytes\s+\*/(\d+)$""", RegexOption.IGNORE_CASE)

    fun hasZipApkMagicHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Pure metadata & certificate comparison separated from Android framework classes for unit testing.
     */
    fun verifyApkMetadataAndCerts(
        expectedPackageName: String,
        installedVersionCode: Long,
        installedCurrentCertSha256s: Set<String>,
        candidatePackageName: String?,
        candidateVersionName: String?,
        candidateVersionCode: Long,
        candidateCurrentCertSha256s: Set<String>,
        candidateHistoryCertSha256s: Set<String> = emptySet()
    ): ApkVerificationResult {
        if (candidatePackageName.isNullOrBlank()) {
            return ApkVerificationResult.CorruptApk("Downloaded APK is missing a valid package manifest.")
        }
        if (candidatePackageName != expectedPackageName) {
            return ApkVerificationResult.PackageMismatch(
                expectedPackage = expectedPackageName,
                actualPackage = candidatePackageName
            )
        }
        if (candidateVersionCode <= installedVersionCode) {
            return ApkVerificationResult.VersionNotNewer(
                installedVersionCode = installedVersionCode,
                candidateVersionCode = candidateVersionCode
            )
        }
        if (installedCurrentCertSha256s.isEmpty() || candidateCurrentCertSha256s.isEmpty()) {
            return ApkVerificationResult.SignatureMismatch(
                "Unable to verify APK signing certificate."
            )
        }

        val normalizedInstalled = installedCurrentCertSha256s.map { it.lowercase() }.toSet()
        val normalizedCandidate = candidateCurrentCertSha256s.map { it.lowercase() }.toSet()
        val normalizedHistory = candidateHistoryCertSha256s.map { it.lowercase() }.toSet()

        val exactMatch = normalizedInstalled == normalizedCandidate
        val validRotationLineage = normalizedHistory.isNotEmpty() &&
            normalizedInstalled.all { it in normalizedHistory }

        if (!exactMatch && !validRotationLineage) {
            return ApkVerificationResult.SignatureMismatch(
                "APK signing certificate does not match the installed Glass Finder build."
            )
        }

        return ApkVerificationResult.Valid(
            packageName = candidatePackageName,
            versionName = candidateVersionName.orEmpty(),
            versionCode = candidateVersionCode
        )
    }

    /**
     * Verifies a downloaded APK file on disk against the currently installed app.
     */
    fun verifyApkFile(context: Context, apkFile: File): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ApkVerificationResult.CorruptApk("Downloaded APK file does not exist.")
        }
        if (apkFile.length() <= MIN_VALID_APK_BYTES) {
            return ApkVerificationResult.CorruptApk(
                "Downloaded APK is incomplete (${apkFile.length()} bytes)."
            )
        }
        if (!hasZipApkMagicHeader(apkFile)) {
            return ApkVerificationResult.CorruptApk("Downloaded file is not a valid APK archive.")
        }

        val pm = context.packageManager
        val installedInfo = getInstalledPackageInfoWithSigners(pm, context.packageName)
            ?: return ApkVerificationResult.CorruptApk("Unable to inspect installed app signature.")

        val archiveInfo = getArchivePackageInfoWithSigners(pm, apkFile.absolutePath)
            ?: return ApkVerificationResult.CorruptApk("Downloaded APK archive could not be parsed.")

        val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
        val candidateVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)

        val installedCerts = extractCurrentSignerSha256s(installedInfo)
        val candidateCerts = extractCurrentSignerSha256s(archiveInfo)
        val candidateHistoryCerts = extractSignerHistorySha256s(archiveInfo)

        return verifyApkMetadataAndCerts(
            expectedPackageName = context.packageName,
            installedVersionCode = installedVersionCode,
            installedCurrentCertSha256s = installedCerts,
            candidatePackageName = archiveInfo.packageName,
            candidateVersionName = archiveInfo.versionName,
            candidateVersionCode = candidateVersionCode,
            candidateCurrentCertSha256s = candidateCerts,
            candidateHistoryCertSha256s = candidateHistoryCerts
        )
    }

    /**
     * Pure HTTP Range decision logic for resumable downloads.
     */
    fun decideRangeResponseAction(
        httpCode: Int,
        existingBytes: Long,
        contentRangeHeader: String?,
        contentLength: Long,
        expectedTotalBytes: Long
    ): RangeDecision {
        return when (httpCode) {
            206 -> {
                val match = contentRangeHeader?.trim()?.let { CONTENT_RANGE_REGEX.matchEntire(it) }
                if (match != null) {
                    val start = match.groupValues[1].toLongOrNull() ?: -1L
                    val totalFromHeader = match.groupValues[3].toLongOrNull() ?: -1L
                    if (start == existingBytes && existingBytes > 0L) {
                        val resolvedTotal = when {
                            totalFromHeader > 0L -> totalFromHeader
                            contentLength > 0L -> existingBytes + contentLength
                            else -> expectedTotalBytes
                        }
                        RangeDecision(
                            action = RangeResponseAction.APPEND_PARTIAL,
                            startOffsetBytes = existingBytes,
                            totalBytes = resolvedTotal
                        )
                    } else {
                        RangeDecision(
                            action = RangeResponseAction.RESET_AND_RETRY,
                            startOffsetBytes = 0L,
                            totalBytes = expectedTotalBytes
                        )
                    }
                } else {
                    RangeDecision(
                        action = RangeResponseAction.RESET_AND_RETRY,
                        startOffsetBytes = 0L,
                        totalBytes = expectedTotalBytes
                    )
                }
            }

            200 -> {
                val resolvedTotal = if (contentLength > 0L) contentLength else expectedTotalBytes
                RangeDecision(
                    action = RangeResponseAction.RESTART_FULL,
                    startOffsetBytes = 0L,
                    totalBytes = resolvedTotal
                )
            }

            416 -> {
                val unsatisfiedMatch = contentRangeHeader?.trim()
                    ?.let { CONTENT_RANGE_UNSATISFIED_REGEX.matchEntire(it) }
                val serverTotal = unsatisfiedMatch?.groupValues?.get(1)?.toLongOrNull()
                    ?: expectedTotalBytes
                if (serverTotal > 0L && existingBytes == serverTotal) {
                    RangeDecision(
                        action = RangeResponseAction.ALREADY_COMPLETE,
                        startOffsetBytes = existingBytes,
                        totalBytes = serverTotal
                    )
                } else {
                    RangeDecision(
                        action = RangeResponseAction.RESET_AND_RETRY,
                        startOffsetBytes = 0L,
                        totalBytes = expectedTotalBytes
                    )
                }
            }

            else -> RangeDecision(
                action = RangeResponseAction.RESET_AND_RETRY,
                startOffsetBytes = 0L,
                totalBytes = expectedTotalBytes
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfoWithSigners(
        pm: PackageManager,
        packageName: String
    ): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfoWithSigners(
        pm: PackageManager,
        apkPath: String
    ): PackageInfo? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun extractCurrentSignerSha256s(packageInfo: PackageInfo): Set<String> {
        val signatures: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        }
        return signatures?.mapNotNull { sha256Hex(it.toByteArray()) }?.toSet().orEmpty()
    }

    private fun extractSignerHistorySha256s(packageInfo: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptySet()
        val history = packageInfo.signingInfo?.signingCertificateHistory ?: return emptySet()
        return history.mapNotNull { sha256Hex(it.toByteArray()) }.toSet()
    }

    fun sha256Hex(bytes: ByteArray): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            buildString(digest.size * 2) {
                for (b in digest) {
                    val v = b.toInt() and 0xFF
                    append(HEX_CHARS[v ushr 4])
                    append(HEX_CHARS[v and 0x0F])
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private val HEX_CHARS = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'
    )
}
