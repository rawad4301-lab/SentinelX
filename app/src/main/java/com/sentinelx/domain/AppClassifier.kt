package com.sentinelx.domain

enum class CategoryEvidence(val label: String) {
    USER_ROLE("دور اختاره المستخدم (رسائل أو اتصال)"), DECLARED("فئة يعلنها التطبيق"),
    CAPABILITY("وظيفة يعلنها التطبيق (كاميرا أو خرائط)"), NONE("لا يوجد")
}

data class Classification(val category: AppCategory, val evidence: CategoryEvidence)

/** Strongest evidence first. Only the user role cannot be self-declared by an app. */
object AppClassifier {
    fun classify(declared: AppCategory, defaultMessagingOrDialer: Boolean, handlesCamera: Boolean, handlesMaps: Boolean) =
        when {
            defaultMessagingOrDialer -> Classification(AppCategory.COMMUNICATION, CategoryEvidence.USER_ROLE)
            declared != AppCategory.GENERAL -> Classification(declared, CategoryEvidence.DECLARED)
            handlesMaps -> Classification(AppCategory.MAPS, CategoryEvidence.CAPABILITY)
            handlesCamera -> Classification(AppCategory.MEDIA, CategoryEvidence.CAPABILITY)
            else -> Classification(AppCategory.GENERAL, CategoryEvidence.NONE)
        }
}
