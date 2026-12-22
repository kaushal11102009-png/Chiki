package com.chiki.apikeychecker

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class SecureKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("chiki_vault", Context.MODE_PRIVATE)
    private val alias = "chiki_aes_v1"
    private fun key(): java.security.Key {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(alias)) {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            gen.generateKey()
        }
        return ks.getKey(alias, null)
    }
    fun save(id: String, provider: String, secret: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val payload = "$provider\n$secret".toByteArray(Charsets.UTF_8)
        val packed = cipher.iv + cipher.doFinal(payload)
        prefs.edit().putString(id, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }
    fun read(id: String): Pair<String,String>? = runCatching {
        val packed = Base64.decode(prefs.getString(id, null), Base64.NO_WRAP)
        val iv = packed.copyOfRange(0,12)
        val data = packed.copyOfRange(12, packed.size)
        val plain = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv)); doFinal(data) }
        val parts = String(plain,Charsets.UTF_8).split("\n", limit=2)
        parts[0] to parts[1]
    }.getOrNull()
    fun ids(): Set<String> = prefs.all.keys
    fun delete(id: String) { prefs.edit().remove(id).apply() }
}
