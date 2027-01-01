package org.koishi.launcher.h2co3.control

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.function.Consumer
import kotlin.math.roundToInt
import org.koishi.launcher.h2co3.compose.control.StyleNumericInputParser
import org.koishi.launcher.h2co3.control.data.BaseInfoData
import org.koishi.launcher.h2co3.control.data.ControlButtonStyle
import org.koishi.launcher.h2co3.control.data.ControlDirectionStyle
import org.koishi.launcher.h2co3.control.view.ControlDirection
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.ui.manage.EditDialog
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.beans.Observable
import org.koishi.launcher.h2co3core.fakefx.beans.property.IntegerProperty
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherColorPickerDialog

@Composable
internal fun rememberStyleTick(vararg observables: Observable): Int {
    var tick by remember { mutableStateOf(0) }
    DisposableEffect(Unit) {
        val listener = InvalidationListener { tick++ }
        observables.forEach { it.addListener(listener) }
        onDispose { observables.forEach { it.removeListener(listener) } }
    }
    return tick
}

internal fun hexColorString(color: Int): String = "#" + String.format("%08X", color)

internal fun openStyleColorPicker(context: Context, initialColor: Int, onResult: (Int) -> Unit) {
    H2CO3LauncherColorPickerDialog(context, initialColor, object : H2CO3LauncherColorPickerDialog.Listener {
        override fun onColorChanged(color: Int) {
        }

        override fun onPositive(destColor: Int) {
            onResult(destColor)
        }

        override fun onNegative(initColor: Int) {
        }
    }).show()
}

internal fun openStyleNumericInput(context: Context, property: IntegerProperty, isPercentage: Boolean) {
    val dialog = EditDialog(context, Consumer<String> { s ->
        val parsed = StyleNumericInputParser.parse(s, isPercentage)
        if (parsed != null) {
            property.set(parsed)
        }
    })
    dialog.show()
}

@Composable
internal fun StyleButtonPreview(
    style: ControlButtonStyle,
    modifier: Modifier = Modifier,
    tick: Int = 0
) {
    var pressed by remember { mutableStateOf(false) }
    val radius = ((if (pressed) style.getCornerRadiusPressed() else style.getCornerRadius()) / 10f).dp
    val strokeWidth = ((if (pressed) style.getStrokeWidthPressed() else style.getStrokeWidth()) / 10f).dp
    val strokeColor = Color(if (pressed) style.getStrokeColorPressed() else style.getStrokeColor())
    val fillColor = Color(if (pressed) style.getFillColorPressed() else style.getFillColor())
    val textColor = Color(if (pressed) style.getTextColorPressed() else style.getTextColor())
    val textSize = (if (pressed) style.getTextSizePressed() else style.getTextSize()).sp

    Box(
        modifier = modifier
            .background(fillColor, RoundedCornerShape(radius))
            .border(BorderStroke(strokeWidth, strokeColor), RoundedCornerShape(radius))
            .pointerInput(style, tick) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try {
                            tryAwaitRelease()
                        } finally {
                            pressed = false
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text = "S", color = textColor, fontSize = textSize)
    }
}

@Composable
internal fun DirectionStylePreview(
    style: ControlDirectionStyle,
    modifier: Modifier = Modifier,
    tick: Int = 0
) {
    AndroidView(
        factory = { ctx -> ControlDirection(ctx, null, true, null) },
        modifier = modifier,
        update = { view ->
            view.getData().setStyle(style.clone())
            view.getData().getBaseInfo().setSizeType(BaseInfoData.SizeType.ABSOLUTE)
            view.getData().getBaseInfo().setAbsoluteWidth(60)
            view.getData().getBaseInfo().setAbsoluteHeight(60)
        }
    )
}

@Composable
internal fun StyleSeekBarRow(
    labelRes: Int,
    valueText: String,
    min: Int,
    max: Int,
    property: IntegerProperty,
    onOpenExactInput: () -> Unit
) {
    val current = property.get()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(min = 64.dp, max = 96.dp)
        )
        IconButton(onClick = { property.set((current - 1).coerceIn(min, max)) }, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(org.koishi.launcher.h2co3.ui.R.drawable.ic_baseline_remove_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Slider(
            value = current.coerceIn(min, max).toFloat(),
            onValueChange = { property.set(it.roundToInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp)
        )
        IconButton(onClick = { property.set((current + 1).coerceIn(min, max)) }, modifier = Modifier.size(48.dp)) {
            Icon(
                painter = painterResource(org.koishi.launcher.h2co3.ui.R.drawable.ic_baseline_add_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Box(
            modifier = Modifier
                .widthIn(min = 56.dp)
                .heightIn(min = 48.dp)
                .clickable { onOpenExactInput() }
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = valueText,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2
            )
        }
    }
}

@Composable
internal fun StyleColorRow(
    labelRes: Int,
    colorValue: Int,
    onSetClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 3.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.widthIn(min = 56.dp)
        )
        Spacer(Modifier.size(8.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(Color(colorValue), RoundedCornerShape(4.dp))
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(4.dp))
        )
        Text(
            text = hexColorString(colorValue),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        OutlinedButton(onClick = onSetClick, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(text = stringResource(R.string.menu_control_set), fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}