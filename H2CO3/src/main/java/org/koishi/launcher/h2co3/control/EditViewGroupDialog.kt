package org.koishi.launcher.h2co3.control

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.control.data.ControlViewGroup
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.util.StringUtils

class EditViewGroupDialog(
    context: Context,
    private val menu: GameMenu,
    private val viewGroup: ControlViewGroup,
    private val callback: Callback
) : H2ComposeDialog(context) {

    fun interface Callback {
        fun onPositive(name: String, visibility: ControlViewGroup.Visibility)
    }

    init {
        setCancelable(false)
        setDialogContent {
            var name by remember { mutableStateOf(viewGroup.name ?: "") }
            var visibility by remember {
                mutableStateOf(
                    if (viewGroup.visibility == ControlViewGroup.Visibility.VISIBLE)
                        ControlViewGroup.Visibility.VISIBLE
                    else
                        ControlViewGroup.Visibility.INVISIBLE
                )
            }
            var expanded by remember { mutableStateOf(false) }

            val visibleText = stringResource(R.string.menu_control_view_group_visible)
            val invisibleText = stringResource(R.string.menu_control_view_group_invisible)

            Column(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 420.dp)
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = stringResource(R.string.menu_control_view_group_add),
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.menu_control_view_group_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.menu_control_view_group_visibility),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(
                                text = (if (visibility == ControlViewGroup.Visibility.VISIBLE) visibleText else invisibleText) + " ▾",
                                fontSize = 12.sp
                            )
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(
                                text = { Text(visibleText, fontSize = 13.sp) },
                                onClick = {
                                    visibility = ControlViewGroup.Visibility.VISIBLE
                                    expanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(invisibleText, fontSize = 13.sp) },
                                onClick = {
                                    visibility = ControlViewGroup.Visibility.INVISIBLE
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                ) {
                    TextButton(onClick = { dismiss() },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                        Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_negative))
                    }
                    Button(
                        onClick = {
                            val duplicate = menu.controller.viewGroups().any {
                                it.name == name && viewGroup.name != name
                            }
                            when {
                                duplicate -> Toast.makeText(
                                    context,
                                    context.getString(R.string.menu_control_view_group_exist),
                                    Toast.LENGTH_SHORT
                                ).show()
                                StringUtils.isBlank(name) -> Toast.makeText(
                                    context,
                                    context.getString(R.string.menu_control_view_group_empty),
                                    Toast.LENGTH_SHORT
                                ).show()
                                else -> {
                                    val resultVisibility = visibility
                                    dismiss()
                                    callback.onPositive(name, resultVisibility)
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).padding(start = 8.dp)
                    ) {
                        Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_positive))
                    }
                }
            }
        }
    }
}