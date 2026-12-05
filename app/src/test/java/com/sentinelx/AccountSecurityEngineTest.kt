package com.sentinelx

import com.sentinelx.domain.*
import org.junit.Assert.*
import org.junit.Test

class AccountSecurityEngineTest {

    private fun verifiedChecks() = AccountCheck.values().map {
        AccountCheckResult(it, CheckState.VERIFIED_SECURE, EvidenceSource.PROVIDER)
    }

    @Test
    fun allProviderVerifiedChecksAreVerifiedGood() {
        val result = AccountSecurityEngine.assess(verifiedChecks())

        assertEquals(AccountPosture.VERIFIED_GOOD, result.posture)
        assertEquals(5, result.verifiedSecure)
        assertEquals(100, result.coveragePercent)
    }

    @Test
    fun userReportedChecksAreNotProviderVerified() {
        val results = AccountCheck.values().map {
            AccountCheckResult(it, CheckState.USER_REPORTED_SECURE, EvidenceSource.USER)
        }

        val result = AccountSecurityEngine.assess(results)

        assertEquals(AccountPosture.USER_REPORTED_GOOD, result.posture)
        assertEquals(0, result.verifiedSecure)
        assertEquals(5, result.userReportedSecure)
    }

    @Test
    fun actionRequiredTakesPriorityOverUnknownChecks() {
        val results = listOf(
            AccountCheckResult(
                AccountCheck.TWO_FACTOR,
                CheckState.ACTION_REQUIRED,
                EvidenceSource.USER
            )
        )

        val result = AccountSecurityEngine.assess(results)

        assertEquals(AccountPosture.REVIEW_REQUIRED, result.posture)
        assertEquals(1, result.actionRequired)
        assertEquals(4, result.unknown)
        assertEquals(20, result.coveragePercent)
    }

    @Test
    fun missingChecksAreUnknown() {
        val result = AccountSecurityEngine.assess(emptyList())

        assertEquals(AccountPosture.INCOMPLETE, result.posture)
        assertEquals(5, result.unknown)
        assertEquals(0, result.coveragePercent)
    }

    @Test
    fun duplicateChecksAreRejected() {
        val duplicate = AccountCheckResult(
            AccountCheck.TWO_FACTOR,
            CheckState.UNKNOWN,
            EvidenceSource.NONE
        )

        assertThrows(IllegalArgumentException::class.java) {
            AccountSecurityEngine.assess(listOf(duplicate, duplicate))
        }
    }

    @Test
    fun verifiedStateCannotUseUserEvidence() {
        assertThrows(IllegalArgumentException::class.java) {
            AccountCheckResult(
                AccountCheck.TWO_FACTOR,
                CheckState.VERIFIED_SECURE,
                EvidenceSource.USER
            )
        }
    }
}
