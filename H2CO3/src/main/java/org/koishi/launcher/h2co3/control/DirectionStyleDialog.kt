package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.control.data.ControlDirectionStyle
import org.koishi.launcher.h2co3.control.data.DirectionStyles
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog

class DirectionStyleDialog(
    context: Context,
    private val select: Boolean,
    private val initStyle: ControlDirectionStyle?,
    private val callback: Callback?
) : H2ComposeDialog(context) {

    fun interface Callback {
        fun onStyleSelect(style: ControlDirectionStyle?)
    }

    private var refreshTick by mutableStateOf(0)
    private val selectedStyleState = mutableStateOf<ControlDirectionStyle?>(null)

    init {
        setCancelable(false)
        setPreferredMaxWidth(680f)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        selectedStyleState.value = initialSelection()
        setDialogContent {
            StyleDialogContent()
        }
    }

    private fun initialSelection(): ControlDirectionStyle? {
        val list = DirectionStyles.getStyles()
        for (it in list) {
            if (it === initStyle) return initStyle
        }
        return if (!list.isEmpty()) list.get(0) else null
    }

    fun refreshList() {
        refreshTick++
    }

    fun getSelectedStyle(): ControlDirectionStyle? = selectedStyleState.value

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun StyleDialogContent() {
        val tick = rememberStyleTick(DirectionStyles.getStyles(), selectedStyleState.value ?: DirectionStyles.getStyles())
        val list = androidx.compose.runtime.remember(tick) { DirectionStyles.getStyles().toList() }
        val selected = selectedStyleState.value

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.menu_controls_direction_style),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                OutlinedButton(onClick = {
                    AddDirectionStyleDialog(context, null, false, object : AddDirectionStyleDialog.Callback {
                        override fun onStyleAdd(style: ControlDirectionStyle) {
                            DirectionStyles.addStyle(style)
                            refreshList()
                        }
                    }).show()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(R.string.menu_control_style_add), fontSize = 13.sp)
                }
                if (select) {
                    OutlinedButton(
                        enabled = selected != null,
                        onClick = {
                            val current = selected ?: return@OutlinedButton
                            AddDirectionStyleDialog(context, current, true, object : AddDirectionStyleDialog.Callback {
                                override fun onStyleAdd(style: ControlDirectionStyle) {
                                    DirectionStyles.removeStyles(current)
                                    DirectionStyles.addStyle(style)
                                    refreshList()
                                }
                            }).show()
                        }
                    ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                        Text(stringResource(R.string.menu_control_style_edit), fontSize = 13.sp)
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .heightIn(min = 204.dp)
            ) {
                items(list, key = { System.identityHashCode(it) }) { style ->
                    val itemTick = rememberStyleTick(style)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .width(156.dp)
                            .heightIn(min = 196.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (select) selectedStyleState.value = style
                                }
                                .padding(8.dp)
                        ) {
                            DirectionStylePreview(
                                style = style,
                                modifier = Modifier.size(60.dp),
                                tick = itemTick
                            )
                            Text(
                                text = style.name ?: "",
                                fontSize = 12.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (select) {
                                RadioButton(
                                    selected = selected === style,
                                    onClick = null,
                                    modifier = Modifier.size(48.dp)
                                )
                            } else {
                                IconButton(
                                    onClick = {
                                        val builder = H2CO3LauncherAlertDialog.Builder(context)
                                        builder.setCancelable(false)
                                        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO)
                                        builder.setMessage(context.getString(R.string.style_warning_delete))
                                        builder.setPositiveButton {
                                            DirectionStyles.removeStyles(style)
                                            DirectionStyles.checkStyles()
                                            if (selectedStyleState.value === style) {
                                                selectedStyleState.value = initialSelection()
                                            }
                                            refreshList()
                                        }
                                        builder.setNegativeButton(null)
                                        builder.create().show()
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_baseline_delete_24),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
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
                Button(onClick = {
                    val sel = selectedStyleState.value
                    dismiss()
                    if (callback != null && select) {
                        callback.onStyleSelect(sel)
                    }
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_positive))
                }
            }
        }
    }
}