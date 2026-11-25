package dev.xenon

import dev.xenon.access.Gate
import dev.xenon.tools.Tools

// XenonApp is the phone's DeviceApp. It also answers the person's chat with
// the model they picked.
class XenonApp : DeviceApp() {
    override val gate = Gate(this, MainActivity::class.java)

    // Some tools read the app's context as they're made, which it has only
    // once the app starts.
    override val tools by lazy { Tools(this, gate) }

    private val keys by lazy { Keys(this) }

    // chat is the one chat; it outlives a rejoin.
    val chat = Chat(::call)

    val hasModel get() = pickedModel() != null

    override fun deviceSettings() = settings(this, tools, pickedModel())

    override fun show(topic: String, body: String) {
        if (topic == "step" || topic == "done") {
            chat.onEvent(topic, body)
        } else {
            super.show(topic, body)
        }
    }

    // useModel saves the model and rejoins, since Xenon reads it only at startup.
    fun useModel(model: Model) {
        keys[model.provider] = model.key
        getSharedPreferences(PICKED, MODE_PRIVATE).edit()
            .putString("provider", model.provider)
            .putString("name", model.name)
            .apply()
        rejoin()
    }

    // pickedModel is the model picked last, or null if none was or its key
    // can't be read.
    private fun pickedModel(): Model? {
        val picked = getSharedPreferences(PICKED, MODE_PRIVATE)
        val provider = picked.getString("provider", null) ?: return null
        val name = picked.getString("name", null) ?: return null
        val key = keys[provider] ?: return null
        return Model(provider, name, key)
    }

    private companion object {
        const val PICKED = "model"
    }
}
