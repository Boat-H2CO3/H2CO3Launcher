/*
 * Fold Craft Launcher
 * 首次手柄输入时的输入模式选择弹窗（对齐 ZalithLauncher2 的 GamepadModePromptDialog）
 */
package org.koishi.launcher.h2co3.game.sdl

import android.app.Activity
import android.view.KeyEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import java.lang.ref.WeakReference
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog

/**
 * 首次手柄输入时弹窗选择输入模式（确认前所有手柄输入都会被吞掉）。
 */
class GamepadModePromptDialog private constructor(activity: Activity) : H2CO3ComposeDialog(activity) {

    // 默认选中当前设置的模式
    private var mode by mutableStateOf(SdlSettings.gamepadInputMode.value)

    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        setPreferredMaxWidth(380f)
        setDialogContent {
            PromptContent()
        }
    }

    private fun select(newMode: GamepadInputMode) {
        mode = newMode
    }

    private fun confirm() {
        SdlSettings.setGamepadInputMode(mode)
        SdlSettings.setGamepadInputModePrompted(true)
        dismiss()
    }

    /**
     * The dialog is not cancelable and swallows gamepad input from the game, so the gamepad
     * itself must be able to operate it: D-pad up/down selects, A/Cross or Start confirms.
     */
    private fun handleGamepadKey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) {
            return false
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> select(GamepadInputMode.MAPPED)
            KeyEvent.KEYCODE_DPAD_DOWN -> select(GamepadInputMode.SDL_DIRECT)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_START -> confirm()
            else -> return false
        }
        return true
    }

    @Composable
    private fun PromptContent() {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            // 弹窗内容取得焦点后，手柄按键才会经 onPreviewKeyEvent 送达
            runCatching { focusRequester.requestFocus() }
        }
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 380.dp)
                .fillMaxWidth()
                .onPreviewKeyEvent { event -> handleGamepadKey(event.nativeKeyEvent) }
                .focusRequester(focusRequester)
                .focusable()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "选择手柄输入模式",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "检测到手柄输入，请选择手柄的工作方式。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ModeOptionRow(
                title = "映射控制布局",
                description = "使用启动器的按键映射与触屏控制布局",
                selected = mode == GamepadInputMode.MAPPED,
                onClick = { select(GamepadInputMode.MAPPED) }
            )
            ModeOptionRow(
                title = "直通游戏（SDL）",
                description = "把手柄按键与摇杆直接交给游戏处理",
                selected = mode == GamepadInputMode.SDL_DIRECT,
                onClick = { select(GamepadInputMode.SDL_DIRECT) }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = { confirm() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = "确认")
                }
            }
        }
    }

    companion object {
        private var sInstance: WeakReference<GamepadModePromptDialog>? = null

        /**
         * 首次手柄输入时弹窗选择输入模式。
         * @return true 表示弹窗已显示或显示中，调用方应吞掉本次手柄输入；
         *         false 表示无需弹窗，按原逻辑处理
         */
        @JvmStatic
        fun checkAndShow(activity: Activity): Boolean {
            if (SdlSettings.isGamepadInputModePrompted()) {
                return false
            }
            val existing = sInstance?.get()
            if (existing != null && existing.isShowing) {
                return true
            }
            if (activity.isFinishing || activity.isDestroyed) {
                return false
            }
            val dialog = GamepadModePromptDialog(activity)
            sInstance = WeakReference(dialog)
            dialog.show()
            return true
        }
    }
}

@Composable
private fun ModeOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
