package dev.xenon.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.xenon.Model
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Account is a sign-in to a model provider, such as ChatGPT: email is "" while signed out.
data class Account(val provider: String, val name: String, val email: String, val problem: String) {
    constructor(json: JSONObject) : this(json.getString("provider"), json.getString("name"), json.optString("email"), json.optString("problem"))
}

// Accounts follows this phone's sign-ins to model providers; Go keeps the sign-ins.
class Accounts(private val call: (name: String, args: String) -> String) {
    var list by mutableStateOf(emptyList<Account>())
        private set

    // The provider being signed in to, while its browser page is open.
    var signingIn by mutableStateOf<String?>(null)
        private set

    suspend fun load() {
        val listed = JSONArray(xenon("accounts", JSONObject()))
        list = List(listed.length()) { Account(listed.getJSONObject(it)) }
    }

    fun onEvent(body: String) {
        val news = Account(JSONObject(body))
        list = if (list.any { it.provider == news.provider }) list.map { if (it.provider == news.provider) news else it } else list + news
    }

    // It waits for the person in the browser, which can take minutes.
    suspend fun signIn(provider: String): Account {
        signingIn = provider
        try {
            return Account(JSONObject(xenon("account.signIn", JSONObject().put("provider", provider))))
        } finally {
            signingIn = null
        }
    }

    suspend fun cancel(provider: String) {
        xenon("account.cancel", JSONObject().put("provider", provider))
    }

    suspend fun signOut(provider: String) {
        xenon("account.signOut", JSONObject().put("provider", provider))
    }

    // The first model the account's plan offers, once it's signed in.
    suspend fun firstModel(provider: String): Model? {
        val providers = JSONArray(xenon("models", JSONObject()))
        for (i in 0 until providers.length()) {
            val listed = providers.getJSONObject(i)
            val models = listed.optJSONArray("models") ?: continue
            if (listed.getString("id") == provider && models.length() > 0) return Model(provider, models.getJSONObject(0).getString("id"), "", listed.getString("name"))
        }
        return null
    }

    private suspend fun xenon(name: String, args: JSONObject): String =
        withContext(Dispatchers.IO) { call(name, args.toString()) }

    companion object {
        const val CHATGPT = "chatgpt"
    }
}
