package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import org.koishi.launcher.h2co3core.fakefx.collections.FXCollections
import org.koishi.launcher.h2co3launcher.keycodes.GamepadKeycodeMap

class GamepadButtonBindingDialog(
    context: Context,
    val map: MutableMap<Int, Int>
) : H2CO3ComposeDialog(context) {

    private var bindingRevision by mutableIntStateOf(0)

    init {
        setCancelable(false)
        setDialogContent {
            GamepadBindingContent()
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
            bindingRevision++
        }.show()
    }

    @Composable
    private fun PadKeyButton(label: String, keyCode: Int, modifier: Modifier = Modifier) {
        val value = map.getOrDefault(keyCode, -1)
        OutlinedButton(
            onClick = { bindingAction(keyCode) },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            modifier = modifier.heightIn(min = 48.dp).padding(2.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, fontSize = 11.sp, textAlign = TextAlign.Center)
                Text(
                    value.toString(),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    @Composable
    private fun GamepadBindingContent() {
        val revision = bindingRevision
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.gamepad_button_binding),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row {
                        PadKeyButton("LT", KeyEvent.KEYCODE_BUTTON_L2)
                        PadKeyButton("LB", KeyEvent.KEYCODE_BUTTON_L1)
                    }
                    Row {
                        PadKeyButton("RT", KeyEvent.KEYCODE_BUTTON_R2)
                        PadKeyButton("RB", KeyEvent.KEYCODE_BUTTON_R1)
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    PadKeyButton("SELECT", KeyEvent.KEYCODE_BUTTON_SELECT, Modifier.widthIn(min = 84.dp))
                    PadKeyButton("START", KeyEvent.KEYCODE_BUTTON_START, Modifier.widthIn(min = 84.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PadKeyButton("Y", KeyEvent.KEYCODE_BUTTON_Y)
                    PadKeyButton("X", KeyEvent.KEYCODE_BUTTON_X)
                    PadKeyButton("B", KeyEvent.KEYCODE_BUTTON_B)
                    PadKeyButton("A", KeyEvent.KEYCODE_BUTTON_A)
                }

                Text(
                    text = stringResource(R.string.joystick_l),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                    PadKeyButton("PRESS", KeyEvent.KEYCODE_BUTTON_THUMBL, Modifier.weight(1f))
                    PadKeyButton("LEFT", GamepadKeycodeMap.LEFT_JOYSTICK_LEFT, Modifier.weight(1f))
                    PadKeyButton("UP", GamepadKeycodeMap.LEFT_JOYSTICK_UP, Modifier.weight(1f))
                    PadKeyButton("RIGHT", GamepadKeycodeMap.LEFT_JOYSTICK_RIGHT, Modifier.weight(1f))
                    PadKeyButton("DOWN", GamepadKeycodeMap.LEFT_JOYSTICK_DOWN, Modifier.weight(1f))
                }

                Text(
                    text = stringResource(R.string.joystick_r),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    PadKeyButton("PRESS", KeyEvent.KEYCODE_BUTTON_THUMBR, Modifier.widthIn(min = 64.dp))
                }

                Text(
                    text = stringResource(R.string.gamepad_dpad),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    PadKeyButton("LEFT", KeyEvent.KEYCODE_DPAD_LEFT, Modifier.weight(1f))
                    PadKeyButton("UP", KeyEvent.KEYCODE_DPAD_UP, Modifier.weight(1f))
                    PadKeyButton("RIGHT", KeyEvent.KEYCODE_DPAD_RIGHT, Modifier.weight(1f))
                    PadKeyButton("DOWN", KeyEvent.KEYCODE_DPAD_DOWN, Modifier.weight(1f))
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                Button(onClick = { dismiss() },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.R.string.dialog_positive))
                }
            }
        }
    }
}