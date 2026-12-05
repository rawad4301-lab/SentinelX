package com.sentinelx


import com.sentinelx.domain.*
import org.junit.Assert.*
import org.junit.Test

class AccountProfileTest {

    private fun profile() = AccountProfile(
        id = "account-001",
        provider = AccountProvider.GOOGLE,
        displayName = "Personal Google",
        accountHint = "user@example.com",
        createdAtMillis = 1000,
        updatedAtMillis = 1000,
        registrationSource = AccountRegistrationSource.MANUAL
    )

    @Test
    fun validAccountCanBeCreated() {
        assertEquals(AccountProvider.GOOGLE, profile().provider)
    }

    @Test
    fun accountHintCanBeEmpty() {
        assertEquals("", profile().copy(accountHint = "").accountHint)
    }

    @Test
    fun duplicateProviderAccountsCanHaveDifferentIds() {
        val first = profile()
        val second = profile().copy(id = "account-002")
        assertNotEquals(first.id, second.id)
        assertEquals(first.provider, second.provider)
    }

    @Test
    fun blankAccountIdIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            profile().copy(id = "")
        }
    }

    @Test
    fun invalidTimestampOrderIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            profile().copy(updatedAtMillis = 500)
        }
    }

    @Test
    fun accountNameCannotBeBlank() {
        assertThrows(IllegalArgumentException::class.java) {
            profile().copy(displayName = " ")
        }
    }
}

