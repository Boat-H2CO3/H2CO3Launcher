package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.KeyEvent
import android.view.View
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.fakefx.collections.FXCollections
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherButton
import org.koishi.launcher.h2co3launcher.keycodes.GamepadKeycodeMap

class GamepadButtonBindingDialog(
    context: Context,
    val map: MutableMap<Int, Int>
) : H2CO3LauncherDialog(context) {

    init {
        setCancelable(false)
        val root = layoutInflater.inflate(R.layout.view_gamepad, null)
        setContentView(root)
        bind(root, R.id.gamepad_lt, KeyEvent.KEYCODE_BUTTON_L2)
        bind(root, R.id.gamepad_lb, KeyEvent.KEYCODE_BUTTON_L1)
        bind(root, R.id.gamepad_rt, KeyEvent.KEYCODE_BUTTON_R2)
        bind(root, R.id.gamepad_rb, KeyEvent.KEYCODE_BUTTON_R1)
        bind(root, R.id.gamepad_select, KeyEvent.KEYCODE_BUTTON_SELECT)
        bind(root, R.id.gamepad_start, KeyEvent.KEYCODE_BUTTON_START)
        bind(root, R.id.gamepad_y, KeyEvent.KEYCODE_BUTTON_Y)
        bind(root, R.id.gamepad_x, KeyEvent.KEYCODE_BUTTON_X)
        bind(root, R.id.gamepad_b, KeyEvent.KEYCODE_BUTTON_B)
        bind(root, R.id.gamepad_a, KeyEvent.KEYCODE_BUTTON_A)
        bind(root, R.id.right_joystick_press, KeyEvent.KEYCODE_BUTTON_THUMBR)
        bind(root, R.id.gamepad_thumbl, KeyEvent.KEYCODE_BUTTON_THUMBL)
        bind(root, R.id.joystick_left_left, GamepadKeycodeMap.LEFT_JOYSTICK_LEFT)
        bind(root, R.id.joystick_left_up, GamepadKeycodeMap.LEFT_JOYSTICK_UP)
        bind(root, R.id.joystick_left_right, GamepadKeycodeMap.LEFT_JOYSTICK_RIGHT)
        bind(root, R.id.joystick_left_down, GamepadKeycodeMap.LEFT_JOYSTICK_DOWN)
        bind(root, R.id.dpad_left, KeyEvent.KEYCODE_DPAD_LEFT)
        bind(root, R.id.dpad_up, KeyEvent.KEYCODE_DPAD_UP)
        bind(root, R.id.dpad_right, KeyEvent.KEYCODE_DPAD_RIGHT)
        bind(root, R.id.dpad_down, KeyEvent.KEYCODE_DPAD_DOWN)
        root.findViewById<H2CO3LauncherButton>(R.id.positive).setOnClickListener { dismiss() }
    }

    private fun bind(root: View, viewId: Int, keyCode: Int) {
        root.findViewById<H2CO3LauncherButton>(viewId).setOnClickListener {
            bindingAction(keyCode)
        }
    }

    fun bindingAction(gamepadKey: Int) {
        val list = FXCollections.observableList(mutableListOf(map.getOrDefault(gamepadKey, -1)))
        SelectKeycodeDialog(
            context,
            list,
            true, true
        ) {
            map[gamepadKey] = it.selectionProperty().get()
        }.show()
    }
}
