package org.koishi.launcher.h2co3.control

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import org.koishi.launcher.h2co3.control.data.QuickInputTexts
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge
import org.koishi.launcher.h2co3launcher.keycodes.H2CO3LauncherKeycodes

class QuickInputDialog(
    context: Context,
    private val menu: GameMenu
) : H2CO3ComposeDialog(context) {

    private var refreshTick by mutableStateOf(0)

    private fun sendInputText(string: String) {
        if (StringUtils.isNotBlank(string)) {
            if (menu.cursorMode == H2CO3LauncherBridge.CursorEnabled) {
                for (i in string.indices) {
                    menu.input.sendChar(string[i])
                }
            } else {
                menu.input.sendKeyEvent(H2CO3LauncherKeycodes.KEY_T, true)
                menu.input.sendKeyEvent(H2CO3LauncherKeycodes.KEY_T, false)
                Handler(Looper.getMainLooper()).postDelayed({
                    for (i in string.indices) {
                        menu.input.sendChar(string[i])
                    }
                    menu.input.sendKeyEvent(H2CO3LauncherKeycodes.KEY_ENTER, true)
                    menu.input.sendKeyEvent(H2CO3LauncherKeycodes.KEY_ENTER, false)
                }, 50)
            }
        }
        dismiss()
    }

    init {
        setCancelable(false)
        setDialogContent {
            QuickInputListContent()
        }
    }

    @Composable
    private fun QuickInputListContent() {
        val observable = QuickInputTexts.getInputTexts()
        DisposableEffect(observable) {
            val listener = InvalidationListener { refreshTick++ }
            observable.addListener(listener)
            onDispose { observable.removeListener(listener) }
        }
        val items = remember(refreshTick) { observable.toList() }

        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 420.dp)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = stringResource(R.string.quick_input_title),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = {
                    AddInputTextDialog(context, object : AddInputTextDialog.Callback {
                        override fun onTextAdd() {
                            refreshTick++
                        }
                    }).show()
                },
                modifier = Modifier.heightIn(min = 48.dp).padding(top = 10.dp)
            ) {
                Text(stringResource(R.string.quick_input_add), fontSize = 13.sp)
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(top = 8.dp)
            ) {
                items(items, key = { it }) { inputText ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { sendInputText(inputText) }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Text(
                            text = inputText,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            QuickInputTexts.removeInputText(inputText)
                            refreshTick++
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_baseline_delete_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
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