
package com.sentinelx.data

import android.content.Context
import com.sentinelx.domain.AccountProfile
import com.sentinelx.domain.AccountProvider
import com.sentinelx.domain.AccountRegistrationSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * Independent encrypted storage for account profiles.
 * No passwords, OAuth tokens, or authentication secrets are stored.
 */
class AccountVault(context: Context) {

    private val appContext = context.applicationContext

    private val vaultFile: File
        get() = File(appContext.noBackupFilesDir, "account-vault.enc")

    companion object {
        private const val FORMAT_VERSION = 1
        private const val IV_SIZE = 12
        private const val TAG_SIZE_BITS = 128
        private const val MAX_FILE_SIZE = 1024 * 1024
    }

    @Synchronized
    fun save(accounts: List<AccountProfile>) {
        require(accounts.size <= 500) { "Too many accounts" }
        require(accounts.map { it.id }.distinct().size == accounts.size) {
            "Duplicate account ID"
        }

        val plaintext = encode(accounts)
        require(plaintext.size <= MAX_FILE_SIZE) { "Vault is too large" }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, AccountVaultKey.getOrCreate())

        val iv = cipher.iv
        require(iv.size == IV_SIZE) { "Unexpected encryption IV size" }

        val encrypted = cipher.doFinal(plaintext)

        val output = byteArrayOf(FORMAT_VERSION.toByte()) +
            iv + encrypted

        writeAtomically(output)
    }

    @Synchronized
    fun load(): List<AccountProfile> {
        if (!vaultFile.exists()) return emptyList()

        check(AccountVaultKey.exists()) {
            "Account vault key is missing. Encrypted data cannot be opened."
        }

        val data = vaultFile.readBytes()

        if (data.size < 1 + IV_SIZE + 16 || data.size > MAX_FILE_SIZE) {
            throw GeneralSecurityException("Invalid vault file")
        }

        val version = data[0].toInt() and 0xFF
        if (version != FORMAT_VERSION) {
            throw GeneralSecurityException("Unsupported vault format")
        }

        val iv = data.copyOfRange(1, 1 + IV_SIZE)
        val ciphertext = data.copyOfRange(1 + IV_SIZE, data.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            AccountVaultKey.getOrCreate(),
            GCMParameterSpec(TAG_SIZE_BITS, iv)
        )

        val plaintext = cipher.doFinal(ciphertext)
        return decode(plaintext)
    }

    @Synchronized
    fun delete() {
        if (vaultFile.exists()) {
            check(vaultFile.delete()) {
                "Could not delete account vault file"
            }
        }

        AccountVaultKey.delete()
    }

    private fun encode(accounts: List<AccountProfile>): ByteArray {
        val array = JSONArray()

        accounts.forEach { account ->
            array.put(
                JSONObject().apply {
                    put("id", account.id)
                    put("provider", account.provider.name)
                    put("displayName", account.displayName)
                    put("accountHint", account.accountHint)
                    put("createdAtMillis", account.createdAtMillis)
                    put("updatedAtMillis", account.updatedAtMillis)
                    put("registrationSource", account.registrationSource.name)
                }
            )
        }

        return JSONObject()
            .put("version", FORMAT_VERSION)
            .put("accounts", array)
            .toString()
            .toByteArray(Charsets.UTF_8)
    }

    private fun decode(bytes: ByteArray): List<AccountProfile> {
        val root = JSONObject(String(bytes, Charsets.UTF_8))

        require(root.getInt("version") == FORMAT_VERSION) {
            "Unsupported account data version"
        }

        val array = root.getJSONArray("accounts")
        require(array.length() <= 500) { "Too many accounts" }

        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)

                add(
                    AccountProfile(
                        id = item.getString("id"),
                        provider = AccountProvider.valueOf(
                            item.getString("provider")
                        ),
                        displayName = item.getString("displayName"),
                        accountHint = item.getString("accountHint"),
                        createdAtMillis = item.getLong("createdAtMillis"),
                        updatedAtMillis = item.getLong("updatedAtMillis"),
                        registrationSource = AccountRegistrationSource.valueOf(
                            item.getString("registrationSource")
                        )
                    )
                )
            }
        }.also { accounts ->
            require(accounts.map { it.id }.distinct().size == accounts.size) {
                "Duplicate account ID"
            }
        }
    }

    private fun writeAtomically(data: ByteArray) {
        val target = vaultFile
        val temporary = File(target.parentFile, "${target.name}.tmp")

        try {
            temporary.outputStream().use { stream ->
                stream.write(data)
                stream.fd.sync()
            }

            if (target.exists() && !target.delete()) {
                throw IllegalStateException("Could not replace account vault")
            }

            if (!temporary.renameTo(target)) {
                throw IllegalStateException("Could not finalize account vault")
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}0

