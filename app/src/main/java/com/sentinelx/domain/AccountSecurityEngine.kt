package com.sentinelx.domain

enum class AccountCheck(val label: String) {
    TWO_FACTOR("المصادقة الثنائية"),
    RECOVERY_METHODS("وسائل استرداد الحساب"),
    ACTIVE_SESSIONS("الجلسات النشطة"),
    SECURITY_ALERTS("التنبيهات الأمنية"),
    UNIQUE_PASSWORD("تفرد كلمة المرور")
}

enum class CheckState {
    VERIFIED_SECURE,
    USER_REPORTED_SECURE,
    ACTION_REQUIRED,
    UNKNOWN
}

enum class EvidenceSource {
    PROVIDER,
    USER,
    NONE
}

data class AccountCheckResult(
    val check: AccountCheck,
    val state: CheckState,
    val evidence: EvidenceSource,
    val note: String = ""
) {
    init {
        require(
            when (state) {
                CheckState.VERIFIED_SECURE -> evidence == EvidenceSource.PROVIDER
                CheckState.USER_REPORTED_SECURE -> evidence == EvidenceSource.USER
                CheckState.ACTION_REQUIRED -> evidence != EvidenceSource.NONE
                CheckState.UNKNOWN -> evidence == EvidenceSource.NONE
            }
        ) { "Evidence source does not match check state" }
    }
}

enum class AccountPosture {
    VERIFIED_GOOD,
    USER_REPORTED_GOOD,
    REVIEW_REQUIRED,
    INCOMPLETE
}

data class AccountSecurityAssessment(
    val posture: AccountPosture,
    val verifiedSecure: Int,
    val userReportedSecure: Int,
    val actionRequired: Int,
    val unknown: Int,
    val coveragePercent: Int
)

object AccountSecurityEngine {

    fun assess(results: List<AccountCheckResult>): AccountSecurityAssessment {
        require(results.map { it.check }.distinct().size == results.size) {
            "Duplicate account security check"
        }

        val byCheck = results.associateBy { it.check }
        val states = AccountCheck.values().map {
            byCheck[it]?.state ?: CheckState.UNKNOWN
        }

        val verified = states.count { it == CheckState.VERIFIED_SECURE }
        val reported = states.count { it == CheckState.USER_REPORTED_SECURE }
        val actions = states.count { it == CheckState.ACTION_REQUIRED }
        val unknown = states.count { it == CheckState.UNKNOWN }

        val posture = when {
            actions > 0 -> AccountPosture.REVIEW_REQUIRED
            unknown > 0 -> AccountPosture.INCOMPLETE
            reported > 0 -> AccountPosture.USER_REPORTED_GOOD
            else -> AccountPosture.VERIFIED_GOOD
        }

        val known = verified + reported + actions

        return AccountSecurityAssessment(
            posture = posture,
            verifiedSecure = verified,
            userReportedSecure = reported,
            actionRequired = actions,
            unknown = unknown,
            coveragePercent = known * 100 / AccountCheck.values().size
        )
    }
}
