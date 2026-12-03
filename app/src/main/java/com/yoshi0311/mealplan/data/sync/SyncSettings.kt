package com.yoshi0311.mealplan.data.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 동기화 설정: 폰 별명(NICK), 동기화 비밀번호(PW), 마지막 동기화 지점.
 * 계정 로그인은 없다. 비밀번호는 Android Keystore 키(AES-GCM)로 암호화해 저장하므로 prefs 파일만 빼가도 못 읽는다.
 * 이 prefs("sync")는 백업에서 뺀다(backup_rules.xml): 다른 폰으로 복원되면 키가 없어 못 풀고, 커서가 따라가면 예전 것을 안 받는다.
 */
@Singleton
class SyncSettings @Inject constructor(@ApplicationContext ctx: Context) {
    private val p = ctx.getSharedPreferences("sync", Context.MODE_PRIVATE)

    var nick: String
        get() = p.getString("nick", "") ?: ""
        set(v) = p.edit().putString("nick", v.trim()).apply()

    val hasPassword: Boolean get() = password() != null
    val ready: Boolean get() = nick.isNotBlank() && hasPassword

    fun setPassword(pw: String) = p.edit().putString("pw", encrypt(pw)).apply()
    /** 저장된 게 없거나 못 풀면(키가 사라짐) null */
    fun password(): String? = p.getString("pw", null)?.let { runCatching { decrypt(it) }.getOrNull() }

    /** 다음 pull의 since (서버가 준 syncedAt) */
    var lastPulledAt: Long
        get() = p.getLong("last_pulled_at", 0)
        set(v) = p.edit().putLong("last_pulled_at", v).apply()
    /** 마지막으로 동기화에 성공한 시각(이 폰 시계) */
    var lastSyncAt: Long
        get() = p.getLong("last_sync_at", 0)
        set(v) = p.edit().putLong("last_sync_at", v).apply()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP) // iv(12바이트) + 암호문
    }

    private fun decrypt(stored: String): String {
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12)) }
        return String(c.doFinal(raw, 12, raw.size - 12))
    }

    private companion object { const val ALIAS = "meal_sync_pw" }
}
