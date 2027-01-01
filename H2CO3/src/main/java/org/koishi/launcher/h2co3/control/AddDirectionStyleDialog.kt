package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.control.data.ControlButtonStyle
import org.koishi.launcher.h2co3.control.data.ControlDirectionStyle
import org.koishi.launcher.h2co3.control.data.DirectionStyles
import org.koishi.launcher.h2co3core.fakefx.beans.Observable
import org.koishi.launcher.h2co3core.util.StringUtils

class AddDirectionStyleDialog(
    context: Context,
    beforeStyle: ControlDirectionStyle?,
    private val isEdit: Boolean,
    private val callback: Callback
) : H2ComposeDialog(context) {

    fun interface Callback {
        fun onStyleAdd(style: ControlDirectionStyle)
    }

    private val style: ControlDirectionStyle = beforeStyle ?: ControlDirectionStyle("")

    private val buttonStyleSnapshot = snapshotButtonFields(style.getButtonStyle())

    private fun snapshotButtonFields(from: ControlDirectionStyle.ButtonStyle): IntArray = intArrayOf(
        from.getTextSize(), from.getTextColor(), from.getStrokeWidth(), from.getStrokeColor(),
        from.getCornerRadius(), from.getFillColor(), from.getTextSizePressed(), from.getTextColorPressed(),
        from.getStrokeWidthPressed(), from.getStrokeColorPressed(),
        from.getCornerRadiusPressed(), from.getFillColorPressed()
    )

    private fun restoreButtonSnapshot(to: ControlDirectionStyle.ButtonStyle, s: IntArray) {
        to.setTextSize(s[0]); to.setTextColor(s[1]); to.setStrokeWidth(s[2]); to.setStrokeColor(s[3])
        to.setCornerRadius(s[4]); to.setFillColor(s[5]); to.setTextSizePressed(s[6]); to.setTextColorPressed(s[7])
        to.setStrokeWidthPressed(s[8]); to.setStrokeColorPressed(s[9])
        to.setCornerRadiusPressed(s[10]); to.setFillColorPressed(s[11])
    }

    init {
        setCancelable(false)
        setPreferredMaxWidth(480f)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        setDialogContent {
            AddDirectionStyleContent()
        }
    }

    private fun copyButtonStyleFields(from: ControlButtonStyle, to: ControlDirectionStyle.ButtonStyle) {
        to.setTextSize(from.getTextSize())
        to.setTextColor(from.getTextColor())
        to.setStrokeWidth(from.getStrokeWidth())
        to.setStrokeColor(from.getStrokeColor())
        to.setCornerRadius(from.getCornerRadius())
        to.setFillColor(from.getFillColor())
        to.setTextSizePressed(from.getTextSizePressed())
        to.setTextColorPressed(from.getTextColorPressed())
        to.setStrokeWidthPressed(from.getStrokeWidthPressed())
        to.setStrokeColorPressed(from.getStrokeColorPressed())
        to.setCornerRadiusPressed(from.getCornerRadiusPressed())
        to.setFillColorPressed(from.getFillColorPressed())
    }

    @Composable
    private fun AddDirectionStyleContent() {
        val bs = style.getButtonStyle()
        val rs = style.getRockerStyle()
        val observables = remember {
            arrayOf<Observable>(
                style, style.nameProperty(), style.styleTypeProperty(),
                bs.intervalProperty(),
                bs.textSizeProperty(), bs.textColorProperty(), bs.strokeWidthProperty(), bs.strokeColorProperty(),
                bs.cornerRadiusProperty(), bs.fillColorProperty(),
                bs.textSizePressedProperty(), bs.textColorPressedProperty(),
                bs.strokeWidthPressedProperty(), bs.strokeColorPressedProperty(),
                bs.cornerRadiusPressedProperty(), bs.fillColorPressedProperty(),
                rs.rockerSizeProperty(), rs.bgStrokeWidthProperty(), rs.bgCornerRadiusProperty(),
                rs.rockerStrokeWidthProperty(), rs.rockerCornerRadiusProperty(),
                rs.bgStrokeColorProperty(), rs.bgFillColorProperty(),
                rs.rockerStrokeColorProperty(), rs.rockerFillColorProperty()
            )
        }
        val tick = rememberStyleTick(*observables)
        var nameText by remember { mutableStateOf(style.name ?: "") }
        var typeExpanded by remember { mutableStateOf(false) }

        val isButtonType = style.getStyleType() == ControlDirectionStyle.Type.BUTTON
        val buttonTypeLabel = stringResource(R.string.style_direction_button)
        val rockerTypeLabel = stringResource(R.string.style_direction_rocker)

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
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                DirectionStylePreview(style = style, modifier = Modifier.size(80.dp), tick = tick)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.style_direction),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    OutlinedButton(onClick = { typeExpanded = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(
                            text = (if (isButtonType) buttonTypeLabel else rockerTypeLabel) + " ▾",
                            fontSize = 12.sp
                        )
                    }
                    DropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(buttonTypeLabel, fontSize = 13.sp) },
                            onClick = {
                                style.styleTypeProperty().set(ControlDirectionStyle.Type.BUTTON)
                                typeExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(rockerTypeLabel, fontSize = 13.sp) },
                            onClick = {
                                style.styleTypeProperty().set(ControlDirectionStyle.Type.ROCKER)
                                typeExpanded = false
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp)
            ) {
                if (isButtonType) {
                    val intervalProp = bs.intervalProperty()
                    StyleSeekBarRow(
                        labelRes = R.string.style_button_interval,
                        valueText = "${intervalProp.get() / 10f} %",
                        min = 0,
                        max = 200,
                        property = intervalProp,
                        onOpenExactInput = { openStyleNumericInput(context, intervalProp, true) }
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.style_button),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = {
                            ButtonStyleDialog(context, true, null, object : ButtonStyleDialog.Callback {
                                override fun onStyleSelect(selected: ControlButtonStyle?) {
                                    if (selected != null) {
                                        copyButtonStyleFields(selected, style.getButtonStyle())
                                    }
                                }
                            }).show()
                        },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                            Text(stringResource(R.string.menu_control_set), fontSize = 12.sp)
                        }
                    }
                } else {
                    val rockerSize = rs.rockerSizeProperty()
                    val bgStrokeWidth = rs.bgStrokeWidthProperty()
                    val bgCornerRadius = rs.bgCornerRadiusProperty()
                    val strokeWidth = rs.rockerStrokeWidthProperty()
                    val cornerRadius = rs.rockerCornerRadiusProperty()

                    StyleSeekBarRow(R.string.style_rocker_size, "${rockerSize.get() / 10f} %", 100, 900, rockerSize) {
                        openStyleNumericInput(context, rockerSize, true)
                    }
                    StyleSeekBarRow(R.string.style_rocker_bg_stroke_width, "${bgStrokeWidth.get() / 10f} dp", 0, 50, bgStrokeWidth) {
                        openStyleNumericInput(context, bgStrokeWidth, true)
                    }
                    StyleSeekBarRow(R.string.style_rocker_bg_corner_radius, "${bgCornerRadius.get() / 10f} %", 0, 500, bgCornerRadius) {
                        openStyleNumericInput(context, bgCornerRadius, true)
                    }
                    StyleSeekBarRow(R.string.style_rocker_stroke_width, "${strokeWidth.get() / 10f} dp", 0, 50, strokeWidth) {
                        openStyleNumericInput(context, strokeWidth, true)
                    }
                    StyleSeekBarRow(R.string.style_rocker_corner_radius, "${cornerRadius.get() / 10f} %", 0, 500, cornerRadius) {
                        openStyleNumericInput(context, cornerRadius, true)
                    }

                    StyleColorRow(R.string.style_rocker_bg_stroke_color, rs.getBgStrokeColor()) {
                        openStyleColorPicker(context, rs.getBgStrokeColor()) { rs.setBgStrokeColor(it) }
                    }
                    StyleColorRow(R.string.style_rocker_bg_fill_color, rs.getBgFillColor()) {
                        openStyleColorPicker(context, rs.getBgFillColor()) { rs.setBgFillColor(it) }
                    }
                    StyleColorRow(R.string.style_rocker_stroke_color, rs.getRockerStrokeColor()) {
                        openStyleColorPicker(context, rs.getRockerStrokeColor()) { rs.setRockerStrokeColor(it) }
                    }
                    StyleColorRow(R.string.style_rocker_fill_color, rs.getRockerFillColor()) {
                        openStyleColorPicker(context, rs.getRockerFillColor()) { rs.setRockerFillColor(it) }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
            ) {
                TextButton(onClick = {
                    restoreButtonSnapshot(style.getButtonStyle(), buttonStyleSnapshot)
                    dismiss()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_negative))
                }
                Button(
                    onClick = {
                        val name = style.name
                        if (!isEdit && DirectionStyles.getStyles().any { it.name == name }) {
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