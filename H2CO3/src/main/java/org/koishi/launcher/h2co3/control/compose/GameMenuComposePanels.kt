package org.koishi.launcher.h2co3.control.compose

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import kotlin.math.roundToInt
import org.koishi.launcher.h2co3.compose.H2CO3ComposeTheme
import org.koishi.launcher.h2co3.control.data.ControlViewGroup
import org.koishi.launcher.h2co3.control.GameMenu
import org.koishi.launcher.h2co3.control.GestureMode
import org.koishi.launcher.h2co3.control.JarExecutorMenu
import org.koishi.launcher.h2co3.control.keyboard.TouchCharInput
import org.koishi.launcher.h2co3.control.MouseMoveMode
import org.koishi.launcher.h2co3.control.view.GameItemBar
import org.koishi.launcher.h2co3.control.view.LogWindow
import org.koishi.launcher.h2co3.control.view.TouchPad
import org.koishi.launcher.h2co3.game.sdl.GamepadInputMode
import org.koishi.launcher.h2co3.game.sdl.SdlSettings
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.setting.Controller
import org.koishi.launcher.h2co3.setting.Controllers
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.beans.property.BooleanProperty
import org.koishi.launcher.h2co3core.fakefx.beans.property.IntegerProperty
import org.koishi.launcher.h2co3core.fakefx.beans.value.ObservableValue
import org.koishi.launcher.h2co3.component.BaseActivity
import org.koishi.launcher.h2co3.component.view.H2CO3LauncherImageView
import org.koishi.launcher.h2co3.component.view.H2CO3LauncherProgressBar
import org.koishi.launcher.h2co3.component.view.H2CO3LauncherTextView
import org.koishi.launcher.h2co3.util.ConvertUtils

private fun dp(context: Context, value: Int): Int = ConvertUtils.dip2px(context, value.toFloat())

private fun drawerWidthPx(context: Context): Int {
    val screenPx = context.resources.displayMetrics.widthPixels
    val preferred = dp(context, 270)
    val maxAllowed = screenPx - dp(context, 56)
    return preferred.coerceAtMost(maxAllowed.coerceAtLeast(dp(context, 200)))
}

@Composable
private fun observeBoolProperty(prop: BooleanProperty): State<Boolean> {
    val state = remember(prop) { mutableStateOf(prop.get()) }
    DisposableEffect(prop) {
        val listener = InvalidationListener { state.value = prop.get() }
        prop.addListener(listener)
        state.value = prop.get()
        onDispose { prop.removeListener(listener) }
    }
    return state
}

@Composable
private fun observeIntProperty(prop: IntegerProperty): State<Int> {
    val state = remember(prop) { mutableStateOf(prop.get()) }
    DisposableEffect(prop) {
        val listener = InvalidationListener { state.value = prop.get() }
        prop.addListener(listener)
        state.value = prop.get()
        onDispose { prop.removeListener(listener) }
    }
    return state
}

@Composable
private fun observeNumberProperty(prop: ObservableValue<out Number>): State<Number> {
    val state = remember(prop) { mutableStateOf(prop.value) }
    DisposableEffect(prop) {
        val listener = InvalidationListener { state.value = prop.value }
        prop.addListener(listener)
        state.value = prop.value
        onDispose { prop.removeListener(listener) }
    }
    return state
}

@Composable
private fun <T> observeValueProperty(prop: ObservableValue<T>): State<T> {
    val state = remember(prop) { mutableStateOf(prop.value) }
    DisposableEffect(prop) {
        val listener = InvalidationListener { state.value = prop.value }
        prop.addListener(listener)
        state.value = prop.value
        onDispose { prop.removeListener(listener) }
    }
    return state
}

private fun createTouchCharInput(context: Context): TouchCharInput {
    return TouchCharInput(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        setEms(10)
        imeOptions = EditorInfo.IME_ACTION_DONE or
            EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            0x2000000
        inputType = InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE or
            InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or
            InputType.TYPE_TEXT_VARIATION_FILTER
    }
}

object GameMenuRootFactory {

    @JvmStatic
    fun create(menu: GameMenu): DrawerLayout {
        val context = menu.activity
        val drawer = DrawerLayout(context)
        drawer.keepScreenOn = true
        drawer.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED)

        val baseLayout = RelativeLayout(context)
        baseLayout.id = R.id.base_layout
        val baseLp = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        drawer.addView(baseLayout, baseLp)

        val touchPad = TouchPad(context)
        touchPad.id = R.id.touch_pad
        baseLayout.addView(
            touchPad,
            RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val logWindow = LogWindow(context)
        logWindow.id = R.id.log_window
        logWindow.setBackgroundColor(context.getColor(org.koishi.launcher.h2co3.R.color.ui_bg_color))
        logWindow.isClickable = false
        logWindow.isFocusable = false
        logWindow.visibility = View.GONE
        baseLayout.addView(
            logWindow,
            RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val fpsText = H2CO3LauncherTextView(context)
        fpsText.id = R.id.fps
        fpsText.setUseThemeColor(true)
        fpsText.setTypeface(null, Typeface.BOLD)
        val fpsLp = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        fpsLp.addRule(RelativeLayout.CENTER_HORIZONTAL)
        baseLayout.addView(fpsText, fpsLp)

        val cursor = H2CO3LauncherImageView(context)
        cursor.id = R.id.cursor
        cursor.setImageResource(R.drawable.img_cursor)
        baseLayout.addView(
            cursor,
            RelativeLayout.LayoutParams(dp(context, 15), dp(context, 15))
        )

        val launchProgress = H2CO3LauncherProgressBar(context)
        launchProgress.id = R.id.launch_progress
        launchProgress.visibility = View.GONE
        val progressLp = RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        progressLp.addRule(RelativeLayout.CENTER_IN_PARENT)
        baseLayout.addView(launchProgress, progressLp)

        val scanner = createTouchCharInput(context)
        scanner.id = R.id.input_scanner
        baseLayout.addView(scanner, RelativeLayout.LayoutParams(1, 1))

        val gameItemBar = GameItemBar(context)
        gameItemBar.id = R.id.game_item_bar
        gameItemBar.visibility = View.GONE
        val barLp = RelativeLayout.LayoutParams(dp(context, 270), dp(context, 30))
        barLp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
        barLp.addRule(RelativeLayout.CENTER_HORIZONTAL)
        baseLayout.addView(gameItemBar, barLp)

        val leftDrawer = ComposeView(context).apply {
            setBackgroundResource(R.drawable.bg_game_menu)
            isClickable = true
            isFocusable = true
            setContent {
                H2CO3ComposeTheme {
                    GameLeftMenuPanel(menu)
                }
            }
        }
        drawer.addView(
            leftDrawer,
            DrawerLayout.LayoutParams(drawerWidthPx(context), ViewGroup.LayoutParams.MATCH_PARENT, GravityCompat.START)
        )

        val rightDrawer = ComposeView(context).apply {
            setBackgroundResource(R.drawable.bg_game_menu)
            isClickable = true
            isFocusable = true
            setContent {
                H2CO3ComposeTheme {
                    GameRightMenuPanel(menu)
                }
            }
        }
        drawer.addView(
            rightDrawer,
            DrawerLayout.LayoutParams(drawerWidthPx(context), ViewGroup.LayoutParams.MATCH_PARENT, GravityCompat.END)
        )

        return drawer
    }
}

object JarExecutorLayoutFactory {

    @JvmStatic
    fun create(menu: JarExecutorMenu, activity: BaseActivity): View {
        val root = FrameLayout(activity)
        root.keepScreenOn = true

        val touchPad = View(activity)
        touchPad.id = R.id.touch_pad
        touchPad.setOnTouchListener(menu)
        root.addView(touchPad, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val logWindow = LogWindow(activity)
        logWindow.id = R.id.log_window
        logWindow.setBackgroundColor(activity.getColor(org.koishi.launcher.h2co3.R.color.ui_bg_color))
        logWindow.isClickable = false
        logWindow.isFocusable = false
        root.addView(logWindow, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        val cursor = H2CO3LauncherImageView(activity)
        cursor.id = R.id.cursor
        cursor.setImageResource(R.drawable.img_cursor)
        val cursorLp = FrameLayout.LayoutParams(dp(activity, 15), dp(activity, 15), Gravity.TOP or Gravity.START)
        root.addView(cursor, cursorLp)

        val scanner = createTouchCharInput(activity)
        scanner.id = R.id.input_scanner
        root.addView(scanner, FrameLayout.LayoutParams(1, 1, Gravity.TOP or Gravity.START))

        fun addCornerOverlay(gravity: Int, content: @Composable () -> Unit) {
            val composeView = ComposeView(activity).apply {
                setContent {
                    H2CO3ComposeTheme {
                        content()
                    }
                }
            }
            root.addView(
                composeView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    gravity
                )
            )
        }

        addCornerOverlay(Gravity.TOP or Gravity.START) {
            Column(modifier = Modifier.widthIn(min = 104.dp, max = 144.dp)) {
                JarOverlayButton(stringResource(R.string.edit_button_event_input)) { menu.onMenuAction("input") }
                JarOverlayButton(stringResource(R.string.button_copy)) { menu.onMenuAction("copy") }
                JarOverlayButton(stringResource(R.string.button_paste)) { menu.onMenuAction("paste") }
            }
        }
        addCornerOverlay(Gravity.TOP or Gravity.END) {
            Column(modifier = Modifier.widthIn(min = 104.dp, max = 144.dp)) {
                JarOverlayButton(stringResource(R.string.menu_settings_force_exit)) { menu.onMenuAction("force_exit") }
                JarOverlayButton(stringResource(R.string.menu_settings_show_log)) { menu.onMenuAction("show_log") }
                JarOverlayButton(stringResource(R.string.menu_settings_mouse_mode)) { menu.onMenuAction("mouse_mode") }
            }
        }
        addCornerOverlay(Gravity.BOTTOM or Gravity.START) {
            Column(modifier = Modifier.widthIn(min = 104.dp, max = 144.dp)) {
                JarOverlayButton(stringResource(R.string.button_mouse_left)) { menu.onMenuAction("mouse_left") }
                JarOverlayButton(stringResource(R.string.button_mouse_right)) { menu.onMenuAction("mouse_right") }
            }
        }
        addCornerOverlay(Gravity.BOTTOM or Gravity.END) {
            Column(modifier = Modifier.widthIn(min = 120.dp, max = 156.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        JarOverlayButton(stringResource(R.string.button_up)) { menu.onMenuAction("move_up") }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        JarOverlayButton(stringResource(R.string.button_left)) { menu.onMenuAction("move_left") }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        JarOverlayButton(stringResource(R.string.button_down)) { menu.onMenuAction("move_down") }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        JarOverlayButton(stringResource(R.string.button_right)) { menu.onMenuAction("move_right") }
                    }
                }
            }
        }

        return root
    }
}

@Composable
private fun JarOverlayButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 2.dp, vertical = 1.dp)
    ) {
        Text(text = text, fontSize = 11.sp, maxLines = 2, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SwitchRow(label: String, prop: BooleanProperty) {
    val value by observeBoolProperty(prop)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = value, onCheckedChange = { prop.set(it) })
    }
}

@Composable
private fun CustomSwitchRow(label: String, value: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = value, onCheckedChange = onChanged)
    }
}

@Composable
private fun IntSliderRow(
    label: String,
    prop: IntegerProperty,
    min: Int,
    max: Int,
    suffix: String = "",
    onWrite: ((Int) -> Unit)? = null
) {
    val value by observeIntProperty(prop)
    SliderRowContent(
        label = label,
        displayValue = value.toString() + suffix,
        value = value.coerceIn(min, max).toFloat(),
        min = min.toFloat(),
        max = max.toFloat(),
        onValueChange = { newVal ->
            val intVal = newVal.roundToInt().coerceIn(min, max)
            if (onWrite != null) onWrite(intVal) else prop.set(intVal)
        }
    )
}

@Composable
private fun SliderRowContent(
    label: String,
    displayValue: String,
    value: Float,
    min: Float,
    max: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = displayValue,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        val steps = (max - min).roundToInt() - 1
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onValueChange,
            valueRange = min..max,
            steps = if (steps > 0) steps else 0,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ActionRow(label: String, buttonText: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier
                .widthIn(max = 124.dp)
                .heightIn(min = 48.dp)
        ) {
            Text(text = buttonText, fontSize = 12.sp, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DropdownRow(
    label: String,
    selectedLabel: String,
    options: List<Pair<String, () -> Unit>>
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 5.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(text = selectedLabel + " ▾", fontSize = 12.sp, maxLines = 2)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (text, onSelect) ->
                    DropdownMenuItem(
                        text = { Text(text = text, fontSize = 12.sp) },
                        onClick = {
                            expanded = false
                            onSelect()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun GameLeftMenuPanel(menu: GameMenu) {
    val menuSetting = menu.menuSetting
    val editMode by observeBoolProperty(menu.editModeProperty())
    val controllerState = observeValueProperty(menu.controllerProperty())
    val viewGroupState = observeValueProperty(menu.viewGroupProperty())

    val currentController = controllerState.value
    var controllerRevision by remember { mutableStateOf(0) }

    DisposableEffect(currentController) {
        val c = currentController
        if (c == null) {
            onDispose { }
        } else {
            val listener = InvalidationListener {
                menu.refreshViewGroupSelection()
                controllerRevision++
            }
            c.addListener(listener)
            onDispose { c.removeListener(listener) }
        }
    }

    val controllerItems = remember(controllerRevision) { Controllers.getControllers().toList() }
    val groupItems: List<ControlViewGroup> = remember(currentController, controllerRevision) {
        currentController?.viewGroups()?.toList() ?: emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.menu_controls),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            item {
                SectionHeader(stringResource(R.string.menu_controls_current))
                DropdownRow(
                    label = stringResource(R.string.menu_controls_current),
                    selectedLabel = currentController?.name ?: "",
                    options = controllerItems.map { c: Controller ->
                        (c.name ?: "") to { menu.controller = c }
                    }
                )
            }
            item {
                SwitchRow(stringResource(R.string.menu_controls_edit_mode), menu.editModeProperty())
            }
            item {
                SwitchRow(stringResource(R.string.menu_controls_show_boundary), menu.showViewBoundariesProperty())
            }
            item {
                SwitchRow(stringResource(R.string.menu_controls_hide_all), menu.hideAllViewsProperty())
            }
            item {
                SwitchRow(stringResource(R.string.menu_controls_auto_fit), menuSetting.autoFitProperty)
            }
            item {
                IntSliderRow(
                    label = stringResource(R.string.menu_controls_auto_fit_dist),
                    prop = menuSetting.autoFitDistProperty,
                    min = 0,
                    max = 10,
                    suffix = " dp"
                )
            }
            if (editMode) {
                item {
                    SectionHeader(stringResource(R.string.menu_controls_groups))
                    DropdownRow(
                        label = stringResource(R.string.menu_controls_current_view_group),
                        selectedLabel = viewGroupState.value?.name ?: (groupItems.firstOrNull()?.name ?: ""),
                        options = groupItems.map { g ->
                            (g.name ?: "") to { menu.viewGroup = g }
                        }
                    )
                    ActionRow(
                        label = stringResource(R.string.menu_controls_groups),
                        buttonText = stringResource(R.string.menu_controls_manage)
                    ) { menu.openManageViewGroups() }
                    ActionRow(
                        label = stringResource(R.string.menu_controls_add_button),
                        buttonText = stringResource(R.string.menu_controls_add_view_button)
                    ) { menu.addControlButton() }
                    ActionRow(
                        label = stringResource(R.string.menu_controls_add_direction),
                        buttonText = stringResource(R.string.menu_controls_add_view_button)
                    ) { menu.addControlDirection() }
                }
                item {
                    SectionHeader(stringResource(R.string.menu_controls_style))
                    ActionRow(
                        label = stringResource(R.string.menu_controls_button_style),
                        buttonText = stringResource(R.string.menu_controls_manage)
                    ) { menu.openButtonStyleManager() }
                    ActionRow(
                        label = stringResource(R.string.menu_controls_direction_style),
                        buttonText = stringResource(R.string.menu_controls_manage)
                    ) { menu.openDirectionStyleManager() }
                }
            }
        }
    }
}

@Composable
fun GameRightMenuPanel(menu: GameMenu) {
    val ms = menu.menuSetting

    val windowScaleState by observeNumberProperty(ms.windowScaleProperty)
    val windowScale = windowScaleState.toDouble()
    val cursorOffsetState by observeNumberProperty(ms.cursorOffsetProperty)
    val cursorOffset = cursorOffsetState.toDouble()
    val mouseSensitivityState by observeNumberProperty(ms.mouseSensitivityProperty)
    val mouseSensitivity = mouseSensitivityState.toDouble()
    val gamepadDeadzoneState by observeNumberProperty(ms.gamepadDeadzoneProperty)
    val gamepadDeadzone = gamepadDeadzoneState.toDouble()
    val gamepadAimZoneState by observeNumberProperty(ms.gamepadAimAssistZoneProperty)
    val gamepadAimZone = gamepadAimZoneState.toDouble()

    var showFps by remember { mutableStateOf(false) }
    var performanceMode by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.menu_settings),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            item {
                SectionHeader(stringResource(R.string.menu_settings_function))
                SwitchRow(stringResource(R.string.menu_settings_lock_view), ms.lockMenuViewProperty)
                SwitchRow(stringResource(R.string.menu_settings_hide_view), ms.hideMenuViewViewProperty)
                CustomSwitchRow(stringResource(R.string.menu_settings_show_fps), showFps) { checked ->
                    showFps = checked
                    menu.setFpsOverlayVisible(checked)
                }
                ActionRow(
                    label = stringResource(R.string.menu_settings_quick_input),
                    buttonText = stringResource(R.string.menu_settings_quick_input_button)
                ) { menu.openQuickInput() }
                ActionRow(
                    label = stringResource(R.string.menu_settings_send_key),
                    buttonText = stringResource(R.string.menu_settings_send_key_button)
                ) { menu.openSendKeycodeDialog() }
                SwitchRow(stringResource(R.string.menu_settings_soft_keyboard_adjust), ms.disableSoftKeyAdjustProperty)
            }
            item {
                IntSliderRow(
                    label = stringResource(R.string.menu_settings_item_bar_scale),
                    prop = ms.itemBarScaleProperty,
                    min = -2,
                    max = 2
                ) { menu.applyItemBarScale(it) }
                SliderRowContent(
                    label = stringResource(R.string.settings_game_dimension),
                    displayValue = ((windowScale * 100).roundToInt()).toString() + " %",
                    value = (windowScale * 100).roundToInt().toFloat(),
                    min = 1f,
                    max = 300f
                ) { v -> menu.applyWindowScale(v.roundToInt()) }
                SliderRowContent(
                    label = stringResource(R.string.settings_game_cursor_offset),
                    displayValue = cursorOffset.roundToInt().toString(),
                    value = cursorOffset.roundToInt().toFloat(),
                    min = -150f,
                    max = 150f
                ) { v -> menu.applyCursorOffset(v.roundToInt()) }
            }
            item {
                SectionHeader(stringResource(R.string.menu_settings_gesture))
                SwitchRow(stringResource(R.string.menu_settings_disable_gesture), ms.disableGestureProperty)
                SwitchRow(stringResource(R.string.menu_settings_disable_be_gesture), ms.disableBEGestureProperty)
                val gestureMode by observeValueProperty(ms.gestureModeProperty)
                val buildText = stringResource(R.string.menu_settings_gesture_mode_build)
                val fightText = stringResource(R.string.menu_settings_gesture_mode_fight)
                DropdownRow(
                    label = stringResource(R.string.menu_settings_gesture_mode),
                    selectedLabel = if (gestureMode == GestureMode.FIGHT) fightText else buildText,
                    options = listOf(
                        buildText to { ms.gestureMode = GestureMode.BUILD },
                        fightText to { ms.gestureMode = GestureMode.FIGHT }
                    )
                )
            }
            item {
                SectionHeader(stringResource(R.string.menu_settings_mouse))
                val mouseMode by observeValueProperty(ms.mouseMoveModeProperty)
                val clickText = stringResource(R.string.menu_settings_mouse_mode_click)
                val slideText = stringResource(R.string.menu_settings_mouse_mode_slide)
                DropdownRow(
                    label = stringResource(R.string.menu_settings_mouse_mode),
                    selectedLabel = if (mouseMode == MouseMoveMode.SLIDE) slideText else clickText,
                    options = listOf(
                        clickText to { ms.mouseMoveMode = MouseMoveMode.CLICK },
                        slideText to { ms.mouseMoveMode = MouseMoveMode.SLIDE }
                    )
                )
                SliderRowContent(
                    label = stringResource(R.string.menu_settings_mouse_sensitivity),
                    displayValue = (mouseSensitivity * 100).roundToInt().toString() + " %",
                    value = (mouseSensitivity * 100).roundToInt().toFloat(),
                    min = 100f,
                    max = 1000f
                ) { v -> ms.mouseSensitivity = v.roundToInt() / 100.0 }
                IntSliderRow(
                    label = stringResource(R.string.menu_settings_mouse_size),
                    prop = ms.mouseSizeProperty,
                    min = 0,
                    max = 30,
                    suffix = " dp"
                )
            }
            item {
                SectionHeader(stringResource(R.string.menu_settings_gamepad))
                val gamepadInputMode by SdlSettings.gamepadInputMode.collectAsState()
                val mappedLabel = "映射控制布局（MAPPED）"
                val directLabel = "直通游戏（SDL_DIRECT）"
                DropdownRow(
                    label = "手柄输入模式",
                    selectedLabel = if (gamepadInputMode == GamepadInputMode.SDL_DIRECT) directLabel else mappedLabel,
                    options = listOf(
                        mappedLabel to { SdlSettings.setGamepadInputMode(GamepadInputMode.MAPPED) },
                        directLabel to { SdlSettings.setGamepadInputMode(GamepadInputMode.SDL_DIRECT) }
                    )
                )
                ActionRow(
                    label = stringResource(R.string.menu_settings_gamepad_reset_mapper),
                    buttonText = stringResource(R.string.menu_settings_gamepad_reset)
                ) { menu.resetGamepadMapper() }
                ActionRow(
                    label = stringResource(R.string.menu_settings_gamepad_button_binding),
                    buttonText = stringResource(R.string.menu_settings_gamepad_open_button)
                ) { menu.openGamepadButtonBinding() }
                SliderRowContent(
                    label = stringResource(R.string.menu_settings_gamepad_deadzone),
                    displayValue = (gamepadDeadzone * 100).roundToInt().toString() + " %",
                    value = (gamepadDeadzone * 100).roundToInt().toFloat(),
                    min = 0f,
                    max = 100f
                ) { v -> ms.gamepadDeadzone = v.roundToInt() / 100.0 }
                SliderRowContent(
                    label = stringResource(R.string.menu_settings_gamepad_aimzone),
                    displayValue = (gamepadAimZone * 100).roundToInt().toString() + " %",
                    value = (gamepadAimZone * 100).roundToInt().toFloat(),
                    min = 0f,
                    max = 150f
                ) { v -> ms.gamepadAimAssistZone = v.roundToInt() / 100.0 }
            }
            item {
                SectionHeader(stringResource(R.string.menu_settings_gyro))
                SwitchRow(stringResource(R.string.menu_settings_gyro), ms.enableGyroscopeProperty)
                IntSliderRow(
                    label = stringResource(R.string.menu_settings_gyro_sensitivity),
                    prop = ms.gyroscopeSensitivityProperty,
                    min = 0,
                    max = 30
                )
                CustomSwitchRow(stringResource(R.string.menu_settings_performance_mode), performanceMode) { checked ->
                    performanceMode = checked
                    menu.activity.window.setSustainedPerformanceMode(checked)
                }
            }
            item {
                SectionHeader(stringResource(R.string.menu_settings_debug))
                SwitchRow(stringResource(R.string.menu_settings_show_log), ms.showLogProperty)
                ActionRow(
                    label = stringResource(R.string.menu_settings_force_exit),
                    buttonText = stringResource(R.string.menu_settings_force_exit_button)
                ) { menu.confirmForceExit() }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}