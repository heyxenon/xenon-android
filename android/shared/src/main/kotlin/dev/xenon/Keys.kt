package dev.xenon

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager

// Keys stores secrets, such as API keys, account sign-ins and the network
// identity, in shared preferences, encrypted with Tink using a key held in
// the Android Keystore.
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
    operator fun get(name: String): String? = runCatching {
        val sealed = Base64.decode(saved.getString(name, null), Base64.NO_WRAP)
        String(aead.decrypt(sealed, name.toByteArray()))
    }.getOrNull()

    // An empty secret deletes it.
    operator fun set(name: String, secret: String) {
        if (secret.isEmpty()) return saved.edit().remove(name).apply()
        val sealed = aead.encrypt(secret.toByteArray(), name.toByteArray())
        saved.edit().putString(name, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }
}
