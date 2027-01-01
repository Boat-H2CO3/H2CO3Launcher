package org.koishi.launcher.h2co3library.component.dialog

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import org.koishi.launcher.h2co3.compose.color.ColorHexCodec
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.ui.R

/**
 * Pure Compose color picker replacing the legacy ColorPickerView + XML dialog.
 * Public constructor & Listener interface are unchanged so existing callers
 * (button/direction style editors) work without modification.
 */
class H2CO3LauncherColorPickerDialog(
    context: Context,
    private val initColor: Int,
    private val listener: Listener?
) : H2ComposeDialog(context) {

    private var currentColor: Int = initColor

    interface Listener {
        fun onColorChanged(color: Int)
        fun onPositive(destColor: Int)
        fun onNegative(initColor: Int)
    }

    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        setDialogContent {
            ColorPickerContent(
                initial = initColor,
                onColorChanged = { color ->
                    currentColor = color
                    listener?.onColorChanged(color)
                },
                onConfirm = {
                    listener?.onPositive(currentColor)
                    dismiss()
                },
                onCancel = {
                    listener?.onNegative(initColor)
                    dismiss()
                }
            )
        }
    }

    fun applyHexInput(raw: String): Boolean {
        return try {
            val parsed = ColorHexCodec.parseHexToArgb(raw)
            currentColor = parsed
            listener?.onColorChanged(parsed)
            true
        } catch (e: NumberFormatException) {
            false
        }
    }
}

@Composable
private fun ColorPickerContent(
    initial: Int,
    onColorChanged: (Int) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val initialHsv = remember { ColorHexCodec.rgbToHsv(initial) }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var alpha by remember { mutableIntStateOf(ColorHexCodec.alpha(initial)) }
    val initialColorCompose = remember { Color(initial) }
    val currentColor = ColorHexCodec.hsvToArgb(hue, saturation, value, alpha)

    var hexText by remember { mutableStateOf(ColorHexCodec.toHex(initial)) }

    fun syncColorFromControls(newHue: Float, newSat: Float, newVal: Float, newAlpha: Int) {
        val argb = ColorHexCodec.hsvToArgb(newHue, newSat, newVal, newAlpha)
        hexText = ColorHexCodec.toHex(argb)
        onColorChanged(argb)
    }

    fun commitHex() {
        try {
            val parsed = ColorHexCodec.parseHexToArgb(hexText)
            val hsv = ColorHexCodec.rgbToHsv(parsed)
            hue = hsv[0]
            saturation = hsv[1]
            value = hsv[2]
            alpha = ColorHexCodec.alpha(parsed)
            val argb = ColorHexCodec.hsvToArgb(hue, saturation, value, alpha)
            hexText = ColorHexCodec.toHex(argb)
            onColorChanged(argb)
        } catch (e: NumberFormatException) {
            Toast.makeText(context, R.string.color_picker_toast, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .widthIn(min = 280.dp, max = 420.dp)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.color_picker_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(0.58f)
                        .aspectRatio(1f)
                        .sizeIn(minWidth = 112.dp, minHeight = 112.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                fun update(offset: Offset) {
                                    val s = (offset.x / w).coerceIn(0f, 1f)
                                    val v = (1f - offset.y / h).coerceIn(0f, 1f)
                                    saturation = s
                                    value = v
                                    hexText = ColorHexCodec.toHex(ColorHexCodec.hsvToArgb(hue, s, v, alpha))
                                    onColorChanged(ColorHexCodec.hsvToArgb(hue, s, v, alpha))
                                }
                                update(down.position)
                                down.consume()
                                var pointer = down
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointer.id } ?: break
                                    if (!change.pressed) break
                                    if (change.position != change.previousPosition) {
                                        update(change.position)
                                        change.consume()
                                    }
                                    pointer = change
                                }
                            }
                        }
                ) {
                    val hueColor = Color(ColorHexCodec.hsvToArgb(hue, 1f, 1f, 255))
                    drawRect(color = Color.White, size = size)
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color.White, hueColor)),
                        size = size
                    )
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
                        size = size
                    )
                    val cx = (saturation * size.width).coerceIn(0f, size.width)
                    val cy = ((1f - value) * size.height).coerceIn(0f, size.height)
                    val center = Offset(cx, cy)
                    drawCircle(color = Color.Black, radius = 9.dp.toPx(), center = center, style = Stroke(width = 4.dp.toPx()))
                    drawCircle(color = Color.White, radius = 9.dp.toPx(), center = center, style = Stroke(width = 2.dp.toPx()))
                }

                Column(
                    modifier = Modifier.weight(0.42f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 32.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(initialColorCompose)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        )
                        Text(stringResource(R.string.color_picker_arrow))
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 32.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(currentColor))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                        )
                    }

                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { hexText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { commitHex() })
                    )
                    TextButton(
                        onClick = { commitHex() },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(text = stringResource(R.string.dialog_positive))
                    }
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.horizontalGradient(
                                (0..6).map { Color(ColorHexCodec.hsvToArgb(it * 60f, 1f, 1f, 255)) }
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(7.dp))
                )
                Slider(
                    value = hue / 360f,
                    onValueChange = { fraction ->
                        val newHue = fraction.coerceIn(0f, 1f) * 360f
                        hue = newHue
                        syncColorFromControls(newHue, saturation, value, alpha)
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(ColorHexCodec.hsvToArgb(hue, saturation, value, 0)),
                                    Color(ColorHexCodec.hsvToArgb(hue, saturation, value, 255))
                                )
                            )
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(7.dp))
                )
                Slider(
                    value = alpha / 255f,
                    onValueChange = { fraction ->
                        val newAlpha = (fraction.coerceIn(0f, 1f) * 255f).toInt()
                        alpha = newAlpha
                        syncColorFromControls(hue, saturation, value, newAlpha)
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dialog_negative), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Spacer(Modifier.width(10.dp))
            Button(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dialog_positive), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}