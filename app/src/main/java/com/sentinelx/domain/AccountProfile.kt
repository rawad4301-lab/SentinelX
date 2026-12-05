package com.sentinelx.domain


enum class AccountProvider(val label: String) {
    GOOGLE("Google"),
    MICROSOFT("Microsoft"),
    APPLE("Apple"),
    FACEBOOK("Facebook"),
    INSTAGRAM("Instagram"),
    X("X"),
    OTHER("Other")
}

enum class AccountRegistrationSource {
    MANUAL,
    OAUTH
}

data class AccountProfile(
    val id: String,
    val provider: AccountProvider,
    val displayName: String,
    val accountHint: String = "",
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val registrationSource: AccountRegistrationSource
) {
    init {
        require(id.isNotBlank() && id.length <= 128)
        require(displayName.isNotBlank() && displayName.length <= 80)
        require(accountHint.length <= 160)
        require(createdAtMillis >= 0)
        require(updatedAtMillis >= createdAtMillis)
    }
}

