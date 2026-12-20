package dev.xenon.tools.tv

import android.content.Context
import android.util.Log
import dev.xenon.access.Setting
import dev.xenon.devices.failure
import dev.xenon.shared.R
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import org.json.JSONObject

// FireRemote presses and types on a Fire TV through the remote service Fire OS
// runs for Amazon's phone app, as Fire OS doesn't let other apps' accessibility
// services on. The service pairs once, by a PIN it shows on the TV.
class FireRemote(private val context: Context) {
    private val kept = context.getSharedPreferences("fire_remote", Context.MODE_PRIVATE)

    val paired get() = kept.getString(TOKEN, "").orEmpty().isNotEmpty()

    // access is the paired remote, for the Permissions page.
    val access =
        Setting(TvCapture.intent(context, pair = true), R.string.access_tv_remote) { paired }

    // pair shows the PIN on the TV, has read find it on the screen, and keeps
    // the token the service gives for it. One pairing at a time, as a second
    // PIN would void the first.
    @Synchronized
    fun pair(read: () -> String) {
        if (paired) return
        call("/v1/FireTV/pin/display", JSONObject().put("friendlyName", "xenon"))
        Thread.sleep(PIN_SHOWN_MS)
        val pin = read()
        val token =
            JSONObject(call("/v1/FireTV/pin/verify", JSONObject().put("pin", pin))).optString(
                "description"
            )
        if (token.isEmpty()) throw failure("tools.remote_refused_pin")
        kept.edit().putString(TOKEN, token).apply()
    }

    fun press(key: String) {
        call(KEYS[key] ?: throw failure("tools.not_a_button", "key" to key))
    }

    // type types into the field the TV's own keyboard is open for. An app that
    // draws its own keys has none open.
    fun type(text: String) {
        if (JSONObject(call(KEYBOARD, method = "GET")).optString("state") !=
            KEYBOARD_OPEN
        ) {
            throw failure("tools.tv_keyboard_closed")
        }
        call(KEYBOARD, JSONObject().put("text", text))
    }

    // call starts the service when it isn't running, as after the TV starts.
    // A press goes with no body: the service fails on any, even {}.
    private fun call(path: String, body: JSONObject? = null, method: String = "POST"): String =
        try {
            send(path, body, method)
        } catch (_: ConnectException) {
            start()
            send(path, body, method)
        }

    // start asks Fire OS to start the service by DIAL, plain HTTP that the app's
    // network rules refuse for URL connections, so it's written by hand.
    private fun start() {
        Socket(LOOPBACK, DIAL_PORT).use { socket ->
            socket.soTimeout = WAIT_MS
            val ask = "POST /apps/FireTVRemote HTTP/1.0\r\nHost: $LOOPBACK\r\n" +
                "Content-Length: 0\r\n\r\n"
            socket.getOutputStream().write(ask.toByteArray())
            socket.getInputStream().read()
        }
        Thread.sleep(STARTING_MS)
    }

    private fun send(path: String, body: JSONObject?, method: String): String {
        val call = URL("https://$LOOPBACK:$REMOTE_PORT$path").openConnection() as HttpsURLConnection
        call.sslSocketFactory = trustingTheTv
        call.hostnameVerifier = onlyThisTv
        call.connectTimeout = WAIT_MS
        call.readTimeout = WAIT_MS
        call.requestMethod = method
        call.setRequestProperty("x-api-key", API_KEY)
        call.setRequestProperty("x-client-token", kept.getString(TOKEN, "").orEmpty())
        call.setRequestProperty("Content-Type", "application/json")
        if (method == "POST") {
            call.doOutput = true
            call.outputStream.use { it.write(body?.toString().orEmpty().toByteArray()) }
        }
        val code = call.responseCode
        val answer =
            (
                if (code <
                    HttpURLConnection.HTTP_BAD_REQUEST
                ) {
                    call.inputStream
                } else {
                    call.errorStream
                }
                )?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code == HttpURLConnection.HTTP_FORBIDDEN &&
            path !in PAIRING
        ) {
            kept.edit().remove(TOKEN).apply()
        }
        if (code >= HttpURLConnection.HTTP_BAD_REQUEST) {
            Log.w(TAG, "the TV's remote answered $path with $code: $answer")
            throw failure("tools.remote_failed", "code" to code.toString())
        }
        return answer
    }

    // The service answers only on this TV, with a certificate of its own making.
    private val trustingTheTv = SSLContext.getInstance("TLS").apply {
        init(
            null,
            arrayOf(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                    Unit

                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
                    Unit

                override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            }),
            null
        )
    }.socketFactory

    private val onlyThisTv = HostnameVerifier { host, _ -> host == LOOPBACK }

    companion object {
        const val FIRE_TV = "amazon.hardware.fire_tv"

        val KEYS = mapOf(
            "up" to "/v1/FireTV?action=dpad_up",
            "down" to "/v1/FireTV?action=dpad_down",
            "left" to "/v1/FireTV?action=dpad_left",
            "right" to "/v1/FireTV?action=dpad_right",
            "center" to "/v1/FireTV?action=select",
            "select" to "/v1/FireTV?action=select",
            "back" to "/v1/FireTV?action=back",
            "home" to "/v1/FireTV?action=home",
            "delete" to "/v1/FireTV?action=backspace",
            "play_pause" to "/v1/media?action=playpause",
            "play" to "/v1/media?action=play",
            "pause" to "/v1/media?action=pause"
        )

        private val PAIRING = setOf("/v1/FireTV/pin/display", "/v1/FireTV/pin/verify")
        private const val KEYBOARD = "/v1/FireTV/keyboard"
        private const val KEYBOARD_OPEN = "visible"
        private const val TOKEN = "token"
        private const val TAG = "xenon"
        private const val LOOPBACK = "127.0.0.1"
        private const val DIAL_PORT = 8009
        private const val REMOTE_PORT = 8080

        // The service's fixed key, the same in every copy of Amazon's app.
        private const val API_KEY = "0987654321"
        private const val WAIT_MS = 10_000
        private const val STARTING_MS = 3_000L
        private const val PIN_SHOWN_MS = 1_500L
    }
}
