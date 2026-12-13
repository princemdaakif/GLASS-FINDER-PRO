package com.glassfinderpro.aakif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppUpdateVerificationTest {

    private val pkg = "com.glassfinderpro.pllpvj"
    private val certA = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
    private val certB = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"

    @Test
    fun verifyApk_validMatchingPackageHigherVersionAndSameCert_passes() {
        val result = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = pkg,
            candidateVersionName = "3.7",
            candidateVersionCode = 19L,
            candidateCurrentCertSha256s = setOf(certA.uppercase())
        )
        assertTrue(result is ApkVerificationResult.Valid)
        val valid = result as ApkVerificationResult.Valid
        assertEquals(pkg, valid.packageName)
        assertEquals("3.7", valid.versionName)
        assertEquals(19L, valid.versionCode)
    }

    @Test
    fun verifyApk_validKeyRotationLineage_passes() {
        val result = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = pkg,
            candidateVersionName = "3.7",
            candidateVersionCode = 19L,
            candidateCurrentCertSha256s = setOf(certB),
            candidateHistoryCertSha256s = setOf(certA, certB)
        )
        assertTrue(result is ApkVerificationResult.Valid)
    }

    @Test
    fun verifyApk_differentPackageName_rejected() {
        val result = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = "com.other.evilapp",
            candidateVersionName = "3.7",
            candidateVersionCode = 19L,
            candidateCurrentCertSha256s = setOf(certA)
        )
        assertTrue(result is ApkVerificationResult.PackageMismatch)
    }

    @Test
    fun verifyApk_sameOrLowerVersionCode_rejected() {
        val equalResult = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = pkg,
            candidateVersionName = "3.6",
            candidateVersionCode = 18L,
            candidateCurrentCertSha256s = setOf(certA)
        )
        assertTrue(equalResult is ApkVerificationResult.VersionNotNewer)

        val lowerResult = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = pkg,
            candidateVersionName = "3.5",
            candidateVersionCode = 17L,
            candidateCurrentCertSha256s = setOf(certA)
        )
        assertTrue(lowerResult is ApkVerificationResult.VersionNotNewer)
    }

    @Test
    fun verifyApk_differentSigningCertificate_rejected() {
        val result = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = pkg,
            candidateVersionName = "3.7",
            candidateVersionCode = 19L,
            candidateCurrentCertSha256s = setOf(certB)
        )
        assertTrue(result is ApkVerificationResult.SignatureMismatch)
    }

    @Test
    fun verifyApk_missingPackageOrCerts_rejected() {
        val noPkg = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = null,
            candidateVersionName = "3.7",
            candidateVersionCode = 19L,
            candidateCurrentCertSha256s = setOf(certA)
        )
        assertTrue(noPkg is ApkVerificationResult.CorruptApk)

        val noCert = AppUpdateVerifier.verifyApkMetadataAndCerts(
            expectedPackageName = pkg,
            installedVersionCode = 18L,
            installedCurrentCertSha256s = setOf(certA),
            candidatePackageName = pkg,
            candidateVersionName = "3.7",
            candidateVersionCode = 19L,
            candidateCurrentCertSha256s = emptySet()
        )
        assertTrue(noCert is ApkVerificationResult.SignatureMismatch)
    }

    @Test
    fun rangeDecision_206MatchingStart_appendsPartial() {
        val decision = AppUpdateVerifier.decideRangeResponseAction(
            httpCode = 206,
            existingBytes = 5_000_000L,
            contentRangeHeader = "bytes 5000000-9999999/10000000",
            contentLength = 5_000_000L,
            expectedTotalBytes = 10_000_000L
        )
        assertEquals(RangeResponseAction.APPEND_PARTIAL, decision.action)
        assertEquals(5_000_000L, decision.startOffsetBytes)
        assertEquals(10_000_000L, decision.totalBytes)
    }

    @Test
    fun rangeDecision_206MismatchedOffset_resetsAndRetries() {
        val decision = AppUpdateVerifier.decideRangeResponseAction(
            httpCode = 206,
            existingBytes = 5_000_000L,
            contentRangeHeader = "bytes 0-9999999/10000000",
            contentLength = 10_000_000L,
            expectedTotalBytes = 10_000_000L
        )
        assertEquals(RangeResponseAction.RESET_AND_RETRY, decision.action)
    }

    @Test
    fun rangeDecision_200Ok_restartsFull() {
        val decision = AppUpdateVerifier.decideRangeResponseAction(
            httpCode = 200,
            existingBytes = 5_000_000L,
            contentRangeHeader = null,
            contentLength = 10_000_000L,
            expectedTotalBytes = 10_000_000L
        )
        assertEquals(RangeResponseAction.RESTART_FULL, decision.action)
        assertEquals(0L, decision.startOffsetBytes)
        assertEquals(10_000_000L, decision.totalBytes)
    }

    @Test
    fun rangeDecision_416AlreadyComplete_marksComplete() {
        val decision = AppUpdateVerifier.decideRangeResponseAction(
            httpCode = 416,
            existingBytes = 10_000_000L,
            contentRangeHeader = "bytes */10000000",
            contentLength = 0L,
            expectedTotalBytes = 10_000_000L
        )
        assertEquals(RangeResponseAction.ALREADY_COMPLETE, decision.action)
        assertEquals(10_000_000L, decision.totalBytes)
    }

    @Test
    fun rangeDecision_416StalePartial_resetsAndRetries() {
        val decision = AppUpdateVerifier.decideRangeResponseAction(
            httpCode = 416,
            existingBytes = 12_000_000L,
            contentRangeHeader = "bytes */10000000",
            contentLength = 0L,
            expectedTotalBytes = 10_000_000L
        )
        assertEquals(RangeResponseAction.RESET_AND_RETRY, decision.action)
    }

    @Test
    fun zipMagicHeader_detectsValidApkAndRejectsHtml() {
        val tempDir = createTempDir("apk_verify_test")
        try {
            val validApk = File(tempDir, "valid.apk")
            validApk.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
            assertTrue(AppUpdateVerifier.hasZipApkMagicHeader(validApk))

            val htmlFile = File(tempDir, "error.apk")
            htmlFile.writeText("<!DOCTYPE html><html>Error</html>")
            assertFalse(AppUpdateVerifier.hasZipApkMagicHeader(htmlFile))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun versionComparison_handlesSemanticVersions() {
        assertTrue(AppUpdateManager.isNewerVersion("3.7", "3.6"))
        assertTrue(AppUpdateManager.isNewerVersion("v3.6.1", "3.6"))
        assertFalse(AppUpdateManager.isNewerVersion("3.6", "3.6"))
        assertFalse(AppUpdateManager.isNewerVersion("3.5.9", "3.6"))
    }
}
