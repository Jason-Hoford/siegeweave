package io.github.hoford.siegeweave.app

// Default order matches the Android key codes in Gamepad and the controller document.
internal enum class PadAction { SELECT, BACK, PAUSE, GRAB, ARMY }

internal data class ControllerSettings(
    val actions: List<PadAction> = PadAction.entries,
    val invertFlight: Boolean = false,
    val invertCursor: Boolean = false,
) {
    fun flightY(y: Float) = if (invertFlight) -y else y

    fun cursorY(y: Float) = if (invertCursor) -y else y

    fun swap(first: Int, second: Int): ControllerSettings {
        val next = actions.toMutableList()
        next[first] = actions[second]
        next[second] = actions[first]
        return copy(actions = next)
    }

    fun encode() = "$invertFlight,$invertCursor," + actions.joinToString(",") { it.name }

    companion object {
        fun decode(saved: String?): ControllerSettings {
            val values = saved?.split(",") ?: return ControllerSettings()
            val actions = values.drop(2).map { name ->
                PadAction.entries.find { it.name == name } ?: return ControllerSettings()
            }
            if (actions.size != PadAction.entries.size || actions.toSet().size != actions.size) return ControllerSettings()
            return ControllerSettings(actions, values[0].toBoolean(), values[1].toBoolean())
        }
    }
}
