package dev.xenon

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager

// Keys stores API keys in shared preferences, encrypted with Tink using a key
// held in the Android Keystore.
class Keys(context: Context) {
    private val saved = context.getSharedPreferences("keys", Context.MODE_PRIVATE)
    private val aead: Aead

    init {
        AeadConfig.register()
        aead = AndroidKeysetManager.Builder()
            .withSharedPref(context, "keyset", "tink")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://xenon")
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    // null if missing or unreadable, e.g. restored from another device's backup.
    operator fun get(provider: String): String? = runCatching {
        val sealed = Base64.decode(saved.getString(provider, null), Base64.NO_WRAP)
        String(aead.decrypt(sealed, provider.toByteArray()))
    }.getOrNull()

    operator fun set(provider: String, key: String) {
        val sealed = aead.encrypt(key.toByteArray(), provider.toByteArray())
        saved.edit().putString(provider, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }
}
