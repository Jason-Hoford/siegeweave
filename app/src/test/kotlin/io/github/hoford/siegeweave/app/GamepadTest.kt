package io.github.hoford.siegeweave.app

import org.junit.jupiter.api.Test
import kotlin.math.hypot
import kotlin.test.assertEquals

class GamepadTest {
    @Test
    fun `neutral and drift stop movement`() {
        assertEquals(0f to 0f, stick(0f, 0f))
        assertEquals(0f to 0f, stick(0.12f, -0.12f))
        assertEquals(0f to 0f, stick(0.18f, 0f))
    }

    @Test
    fun `movement ramps smoothly and diagonals stay within full speed`() {
        assertEquals(-0.5f, stick(0f, -0.59f).second, 0.0001f)
        val (x, y) = stick(-1f, 1f)
        assertEquals(-x, y)
        assertEquals(1f, hypot(x, y), 0.0001f)
    }

    @Test
    fun `swaps preserve each action and survive restart`() {
        val changed = ControllerSettings().swap(3, 4).copy(invertFlight = true)
        val loaded = ControllerSettings.decode(changed.encode())
        assertEquals(changed, loaded)
        assertEquals(PadAction.ARMY, loaded.actions[3])
        assertEquals(PadAction.GRAB, loaded.actions[4])
        assertEquals(PadAction.entries, loaded.swap(3, 4).actions)
        assertEquals(-0.6f, loaded.flightY(0.6f))
        assertEquals(0.6f, loaded.cursorY(0.6f))
        assertEquals(-0.6f, loaded.copy(invertCursor = true).cursorY(0.6f))
    }

    @Test
    fun `missing or duplicate bindings restore defaults`() {
        assertEquals(ControllerSettings(), ControllerSettings.decode(null))
        assertEquals(ControllerSettings(), ControllerSettings.decode("true,true,BACK,BACK,PAUSE,GRAB,ARMY"))
    }
}
