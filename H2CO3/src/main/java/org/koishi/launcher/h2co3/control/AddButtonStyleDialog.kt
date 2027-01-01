package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.control.data.ButtonStyles
import org.koishi.launcher.h2co3.control.data.ControlButtonStyle
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.fakefx.beans.Observable
import org.koishi.launcher.h2co3core.util.StringUtils

class AddButtonStyleDialog(
    context: Context,
    beforeStyle: ControlButtonStyle?,
    private val isEdit: Boolean,
    private val callback: Callback
) : H2ComposeDialog(context) {

    fun interface Callback {
        fun onStyleAdd(style: ControlButtonStyle)
    }

    private val style: ControlButtonStyle = beforeStyle?.clone() ?: ControlButtonStyle("")

    init {
        setCancelable(false)
        setPreferredMaxWidth(480f)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        setDialogContent {
            AddButtonStyleContent()
        }
    }

    @Composable
    private fun AddButtonStyleContent() {
        val observables = remember {
            arrayOf<Observable>(
                style,
                style.nameProperty(),
                style.textSizeProperty(), style.strokeWidthProperty(), style.cornerRadiusProperty(),
                style.textColorProperty(), style.strokeColorProperty(), style.fillColorProperty(),
                style.textSizePressedProperty(), style.strokeWidthPressedProperty(), style.cornerRadiusPressedProperty(),
                style.textColorPressedProperty(), style.strokeColorPressedProperty(), style.fillColorPressedProperty()
            )
        }
        val tick = rememberStyleTick(*observables)
        var nameText by remember { mutableStateOf(style.name ?: "") }
        var tabIndex by remember { mutableIntStateOf(0) }

        Column(
            modifier = Modifier
                .widthIn(min = 280.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.menu_control_style_add),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = nameText,
                onValueChange = {
                    nameText = it
                    style.setName(it)
                },
                label = { Text(stringResource(R.string.style_name)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                StyleButtonPreview(style = style, modifier = Modifier.size(80.dp), tick = tick)
            }
            TabRow(selectedTabIndex = tabIndex) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text(stringResource(R.string.style_button_normal), fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center) }
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text(stringResource(R.string.style_button_pressed), fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center) }
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 6.dp)
            ) {
                val pressed = tabIndex == 1
                val sizeProp = if (pressed) style.textSizePressedProperty() else style.textSizeProperty()
                val strokeProp = if (pressed) style.strokeWidthPressedProperty() else style.strokeWidthProperty()
                val cornerProp = if (pressed) style.cornerRadiusPressedProperty() else style.cornerRadiusProperty()

                StyleSeekBarRow(
                    labelRes = R.string.style_button_text_size,
                    valueText = "${sizeProp.get()} sp",
                    min = 2,
                    max = 30,
                    property = sizeProp,
                    onOpenExactInput = { openStyleNumericInput(context, sizeProp, false) }
                )
                StyleSeekBarRow(
                    labelRes = R.string.style_button_stroke_width,
                    valueText = "${strokeProp.get() / 10f} dp",
                    min = 0,
                    max = 100,
                    property = strokeProp,
                    onOpenExactInput = { openStyleNumericInput(context, strokeProp, true) }
                )
                StyleSeekBarRow(
                    labelRes = R.string.style_button_corner_radius,
                    valueText = "${cornerProp.get() / 10f} dp",
                    min = 0,
                    max = 500,
                    property = cornerProp,
                    onOpenExactInput = { openStyleNumericInput(context, cornerProp, true) }
                )

                val textColor = if (pressed) style.getTextColorPressed() else style.getTextColor()
                val strokeColor = if (pressed) style.getStrokeColorPressed() else style.getStrokeColor()
                val fillColor = if (pressed) style.getFillColorPressed() else style.getFillColor()

                StyleColorRow(R.string.style_button_text_color, textColor) {
                    openStyleColorPicker(context, textColor) {
                        if (pressed) style.setTextColorPressed(it) else style.setTextColor(it)
                    }
                }
                StyleColorRow(R.string.style_button_stroke_color, strokeColor) {
                    openStyleColorPicker(context, strokeColor) {
                        if (pressed) style.setStrokeColorPressed(it) else style.setStrokeColor(it)
                    }
                }
                StyleColorRow(R.string.style_button_fill_color, fillColor) {
                    openStyleColorPicker(context, fillColor) {
                        if (pressed) style.setFillColorPressed(it) else style.setFillColor(it)
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                TextButton(onClick = { dismiss() },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_negative))
                }
                Button(
                    onClick = {
                        val name = style.name
                        if (!isEdit && ButtonStyles.getStyles().any { it.name == name }) {
                            Toast.makeText(context, context.getString(R.string.style_warning_exist), Toast.LENGTH_SHORT).show()
                        } else if (StringUtils.isBlank(name)) {
                            Toast.makeText(context, context.getString(R.string.style_warning_name), Toast.LENGTH_SHORT).show()
                        } else {
                            dismiss()
                            callback.onStyleAdd(style)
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