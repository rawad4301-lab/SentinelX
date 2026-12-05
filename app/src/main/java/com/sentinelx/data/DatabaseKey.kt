package com.sentinelx.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A random database key, stored only after AES-GCM wrapping with a non-exportable Keystore key. */
object DatabaseKey {
    private const val ALIAS = "sentinel_db_wrapper"
    private const val STORE = "AndroidKeyStore"
    private fun file(c: Context) = File(c.noBackupFilesDir, "db.key")

    fun load(context: Context, databaseExists: Boolean): ByteArray {
        val file = file(context)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        if (file.exists()) {
            val data = AtomicFile(file).readFully()
            val ivSize = data[0].toInt()
            cipher.init(Cipher.DECRYPT_MODE, wrapper(create = false), GCMParameterSpec(128, data, 1, ivSize))
            return cipher.doFinal(data, 1 + ivSize, data.size - 1 - ivSize)
        }
        // Never silently replace the key of an existing database.
        check(!databaseExists) { "مفتاح قاعدة البيانات مفقود. استخدم حذف البيانات للبدء من جديد" }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, wrapper(create = true))
        val out = byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + cipher.doFinal(key)
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try { stream.write(out); atomic.finishWrite(stream) } catch (e: Exception) { atomic.failWrite(stream); throw e }
        return key
    }

    fun delete(context: Context) {
        AtomicFile(file(context)).delete()
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS)
    }

    private fun wrapper(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as SecretKey?)?.let { return it }
        check(create) { "مفتاح Keystore مفقود. استخدم حذف البيانات للبدء من جديد" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
}
