package io.github.hoford.siegeweave.app

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.hypot

/** Android reports both Xbox and DualShock sticks with positive Y pointing down. */
internal fun stick(
    x: Float,
    y: Float,
): Pair<Float, Float> {
    val length = hypot(x, y)
    if (length <= 0.18f) return 0f to 0f
    val scale = ((length - 0.18f) / 0.82f).coerceAtMost(1f) / length
    return x * scale to y * scale
}

internal class Gamepad(
    private val activity: Activity,
    private val ui: GameUi,
) : InputManager.InputDeviceListener {
    private val root = activity.window.decorView
    private val devices = activity.getSystemService(InputManager::class.java)
    private val radius = (10 * root.resources.displayMetrics.density).toInt()
    private val cursor =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x66000000)
            setStroke(radius / 4, Color.CYAN)
        }
    private var deviceId = -1
    private var x = -1f
    private var y = 0f
    private var dx = 0f
    private var dy = 0f
    private var steering = false
    private var last = 0L
    private val hide = Runnable { root.overlay.remove(cursor) }

    init {
        devices.registerInputDeviceListener(this, null)
    }

    private fun show() {
        if (x < 0) {
            x = root.width / 2f
            y = root.height / 2f
        }
        val cx = x.toInt()
        val cy = y.toInt()
        cursor.setBounds(cx - radius, cy - radius, cx + radius, cy + radius)
        root.overlay.add(cursor)
        root.removeCallbacks(hide)
        root.postDelayed(hide, 3500)
    }

    private val move =
        object : Runnable {
            override fun run() {
                val now = SystemClock.uptimeMillis()
                val distance = root.height * (now - last).coerceAtMost(50) / 900f
                last = now
                x = (x + dx * distance).coerceIn(0f, root.width - 1f)
                y = (y + dy * distance).coerceIn(0f, root.height - 1f)
                show()
                root.postOnAnimation(this)
            }
        }

    private fun click() {
        show()
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, time, action, x, y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            activity.dispatchTouchEvent(event)
            event.recycle()
        }
    }

    fun motion(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.action != MotionEvent.ACTION_MOVE) return false
        deviceId = event.deviceId
        val left = stick(event.x, event.y)
        val right = stick(event.getAxisValue(MotionEvent.AXIS_Z), event.getAxisValue(MotionEvent.AXIS_RZ))
        val alternate = stick(event.getAxisValue(MotionEvent.AXIS_RX), event.getAxisValue(MotionEvent.AXIS_RY))
        val flight = ui.flying
        if (flight && left != ZERO) {
            ui.steer(left.first, ui.controls.flightY(left.second))
            steering = true
        } else {
            stopShip()
        }
        val pointer =
            when {
                right != ZERO -> right
                alternate != ZERO -> alternate
                !flight -> left
                else -> ZERO
            }
        dx = pointer.first
        dy = ui.controls.cursorY(pointer.second)
        if (pointer == ZERO) {
            root.removeCallbacks(move)
            last = 0
        } else if (last == 0L) {
            show()
            last = SystemClock.uptimeMillis()
            root.postOnAnimation(move)
        }
        return true
    }

    fun key(event: KeyEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_GAMEPAD) &&
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK)
        ) {
            return false
        }
        val code = event.keyCode
        val button = buttons.indexOf(code)
        if (button < 0) return false
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return true
        deviceId = event.deviceId
        when (ui.controls.actions[button]) {
            PadAction.SELECT -> click()
            PadAction.BACK -> ui.back()
            PadAction.PAUSE -> ui.controllerPause()
            PadAction.GRAB -> ui.controllerAction("grab")
            PadAction.ARMY -> ui.controllerAction("army")
        }
        if (!ui.flying) stopShip()
        return true
    }

    private fun stopShip() {
        if (steering) ui.steer(0f, 0f)
        steering = false
    }

    fun reset() {
        stopShip()
        root.removeCallbacks(move)
        root.removeCallbacks(hide)
        hide.run()
        last = 0L
    }

    override fun onInputDeviceRemoved(id: Int) {
        if (deviceId == id) reset()
    }

    override fun onInputDeviceAdded(id: Int) = Unit

    override fun onInputDeviceChanged(id: Int) = Unit

    fun dispose() {
        reset()
        devices.unregisterInputDeviceListener(this)
    }

    private companion object {
        val ZERO = 0f to 0f
        val buttons =
            listOf(
                KeyEvent.KEYCODE_BUTTON_A,
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_START,
                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y,
            )
    }
}
