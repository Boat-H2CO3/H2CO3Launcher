package org.koishi.launcher.h2co3.control

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.ArrayList
import org.koishi.launcher.h2co3.compose.control.ControlDimensionLogic
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.control.data.BaseInfoData
import org.koishi.launcher.h2co3.control.data.ButtonEventData
import org.koishi.launcher.h2co3.control.data.ControlButtonData
import org.koishi.launcher.h2co3.control.data.ControlDirectionData
import org.koishi.launcher.h2co3.control.data.ControlViewGroup
import org.koishi.launcher.h2co3.control.data.CustomControl
import org.koishi.launcher.h2co3.control.data.DirectionEventData
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.ui.manage.EditDialog
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.beans.Observable
import org.koishi.launcher.h2co3core.fakefx.beans.property.BooleanProperty
import org.koishi.launcher.h2co3core.fakefx.collections.FXCollections
import org.koishi.launcher.h2co3core.fakefx.collections.ObservableList
import org.koishi.launcher.h2co3library.util.ConvertUtils

class EditViewDialog(
    context: Context,
    private val customControl: CustomControl,
    private val menu: GameMenu,
    private val callback: Callback,
    private val cloneable: Boolean
) : H2ComposeDialog(context) {

    interface Callback {
        fun onPositive(view: CustomControl)
        fun onClone(view: CustomControl)
        fun onDelete() {}
    }

    private val buttonData: ControlButtonData? = customControl as? ControlButtonData
    private val directionData: ControlDirectionData? = customControl as? ControlDirectionData

    init {
        setCancelable(false)
        setPreferredMaxWidth(540f)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        setDialogContent {
            EditViewDialogContent()
        }
    }

    private fun currentClone(): CustomControl {
        return when {
            buttonData != null -> buttonData.clone()
            directionData != null -> directionData.clone()
            else -> customControl.cloneView()
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun EditViewDialogContent() {
        var page by remember { mutableIntStateOf(0) }

        Column(
            modifier = Modifier
                .widthIn(min = 280.dp).fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        if (customControl.getType() == CustomControl.ViewType.CONTROL_BUTTON)
                            R.string.edit_button_title
                        else
                            R.string.edit_direction_title
                    ),
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { page = 0 }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_settings_24),
                        contentDescription = null,
                        tint = if (page == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { page = 1 }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_baseline_keyboard_24),
                        contentDescription = null,
                        tint = if (page == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                val bData = buttonData
                val dData = directionData
                if (bData != null) {
                    if (page == 0) ButtonInfoForm(bData) else ButtonEventForm(bData)
                } else if (dData != null) {
                    if (page == 0) DirectionInfoForm(dData) else DirectionEventForm(dData)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                if (cloneable) {
                    TextButton(
                        onClick = {
                            callback.onClone(customControl.cloneView())
                            dismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                        Text(stringResource(R.string.edit_view_clone), fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
                TextButton(
                    onClick = {
                        callback.onDelete()
                        dismiss()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(R.string.edit_view_delete), fontSize = 12.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                }
                TextButton(
                    onClick = { dismiss() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_negative), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
                Button(
                    onClick = {
                        callback.onPositive(currentClone())
                        dismiss()
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ,
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_positive), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }

    @Composable
    private fun SectionLabel(labelRes: Int) {
        Text(
            text = stringResource(labelRes),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
        )
    }

    @Composable
    private fun PropSwitchRow(labelRes: Int, property: BooleanProperty) {
        val tick = rememberStyleTick(property)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Text(
                text = stringResource(labelRes),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = property.get(),
                onCheckedChange = { property.set(it) }
            )
        }
    }

    @Composable
    private fun SimpleDropdownRow(
        labelRes: Int,
        selectedLabel: String,
        options: List<Pair<String, () -> Unit>>
    ) {
        var expanded by remember { mutableStateOf(false) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = stringResource(labelRes),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Box {
                OutlinedButton(onClick = { expanded = true },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(text = "$selectedLabel ▾", fontSize = 12.sp, maxLines = 2, )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEach { (label, action) ->
                        DropdownMenuItem(
                            text = { Text(label, fontSize = 13.sp) },
                            onClick = {
                                action()
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun VisibilityDropdown(baseInfo: BaseInfoData) {
        val tick = rememberStyleTick(baseInfo.visibilityTypeProperty())
        val current = baseInfo.getVisibilityType()
        val alwaysLabel = stringResource(R.string.view_info_visibility_always)
        val gameLabel = stringResource(R.string.view_info_visibility_game)
        val menuLabel = stringResource(R.string.view_info_visibility_menu)
        val selectedLabel = when (current) {
            BaseInfoData.VisibilityType.ALWAYS -> alwaysLabel
            BaseInfoData.VisibilityType.IN_GAME -> gameLabel
            else -> menuLabel
        }
        SimpleDropdownRow(
            labelRes = R.string.view_info_visibility,
            selectedLabel = selectedLabel,
            options = listOf(
                alwaysLabel to { baseInfo.visibilityTypeProperty().set(BaseInfoData.VisibilityType.ALWAYS) },
                gameLabel to { baseInfo.visibilityTypeProperty().set(BaseInfoData.VisibilityType.IN_GAME) },
                menuLabel to { baseInfo.visibilityTypeProperty().set(BaseInfoData.VisibilityType.MENU) }
            )
        )
    }

    @Composable
    private fun SizeTypeDropdown(baseInfo: BaseInfoData) {
        val tick = rememberStyleTick(baseInfo.sizeTypeProperty())
        val current = baseInfo.getSizeType()
        val percentLabel = stringResource(R.string.view_info_size_type_percentage)
        val absLabel = stringResource(R.string.view_info_size_type_absolute)
        SimpleDropdownRow(
            labelRes = R.string.view_info_size_type,
            selectedLabel = if (current == BaseInfoData.SizeType.PERCENTAGE) percentLabel else absLabel,
            options = listOf(
                percentLabel to { baseInfo.sizeTypeProperty().set(BaseInfoData.SizeType.PERCENTAGE) },
                absLabel to { baseInfo.sizeTypeProperty().set(BaseInfoData.SizeType.ABSOLUTE) }
            )
        )
    }

    @Composable
    private fun ReferenceDropdown(labelRes: Int, percentageSize: BaseInfoData.PercentageSize) {
        val tick = rememberStyleTick(percentageSize.referenceProperty())
        val current = percentageSize.getReference()
        val wLabel = stringResource(R.string.view_info_reference_width)
        val hLabel = stringResource(R.string.view_info_reference_height)
        SimpleDropdownRow(
            labelRes = labelRes,
            selectedLabel = if (current == BaseInfoData.PercentageSize.Reference.SCREEN_WIDTH) wLabel else hLabel,
            options = listOf(
                wLabel to { percentageSize.referenceProperty().set(BaseInfoData.PercentageSize.Reference.SCREEN_WIDTH) },
                hLabel to { percentageSize.referenceProperty().set(BaseInfoData.PercentageSize.Reference.SCREEN_HEIGHT) }
            )
        )
    }

    @Composable
    private fun ButtonInfoForm(data: ControlButtonData) {
        val baseInfo = data.getBaseInfo()
        val tick = rememberStyleTick(
            data.textProperty(), data.styleProperty(),
            baseInfo.visibilityTypeProperty(), baseInfo.sizeTypeProperty(),
            baseInfo.xPositionProperty(), baseInfo.yPositionProperty(),
            baseInfo.absoluteWidthProperty(), baseInfo.absoluteHeightProperty(),
            baseInfo.getPercentageWidth().sizeProperty(), baseInfo.getPercentageHeight().sizeProperty()
        )

        SectionLabel(R.string.edit_view_info)
        var textValue by remember { mutableStateOf(data.getText() ?: "") }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = stringResource(R.string.edit_button_text),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 72.dp)
            )
            OutlinedTextField(
                value = textValue,
                onValueChange = {
                    textValue = it
                    data.textProperty().set(it)
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            )
        }

        VisibilityDropdown(baseInfo)

        StyleSeekBarRow(
            labelRes = R.string.view_info_x,
            valueText = "${baseInfo.getXPosition() / 10f} %",
            min = 0, max = 1000,
            property = baseInfo.xPositionProperty(),
            onOpenExactInput = { openStyleNumericInput(context, baseInfo.xPositionProperty(), true) }
        )
        StyleSeekBarRow(
            labelRes = R.string.view_info_y,
            valueText = "${baseInfo.getYPosition() / 10f} %",
            min = 0, max = 1000,
            property = baseInfo.yPositionProperty(),
            onOpenExactInput = { openStyleNumericInput(context, baseInfo.yPositionProperty(), true) }
        )

        SizeTypeDropdown(baseInfo)
        val isPercent = baseInfo.getSizeType() == BaseInfoData.SizeType.PERCENTAGE
        if (isPercent) {
            ReferenceDropdown(R.string.view_info_width_reference, baseInfo.getPercentageWidth())
        }
        val widthProp = if (isPercent) baseInfo.getPercentageWidth().sizeProperty() else baseInfo.absoluteWidthProperty()
        val widthMax = ControlDimensionLogic.maxDimensionInDp(isPercent, ConvertUtils.px2dip(context, AndroidUtils.getScreenWidth(menu.getActivity()).toFloat()))
        StyleSeekBarRow(
            labelRes = R.string.view_info_width,
            valueText = ControlDimensionLogic.formatDimensionLabel(isPercent, baseInfo.getPercentageWidth().getSize(), baseInfo.getAbsoluteWidth()),
            min = 1, max = widthMax,
            property = widthProp,
            onOpenExactInput = { openStyleNumericInput(context, widthProp, isPercent) }
        )

        if (isPercent) {
            ReferenceDropdown(R.string.view_info_height_reference, baseInfo.getPercentageHeight())
        }
        val heightProp = if (isPercent) baseInfo.getPercentageHeight().sizeProperty() else baseInfo.absoluteHeightProperty()
        val heightMax = ControlDimensionLogic.maxDimensionInDp(isPercent, ConvertUtils.px2dip(context, AndroidUtils.getScreenHeight(menu.getActivity()).toFloat()))
        StyleSeekBarRow(
            labelRes = R.string.view_info_height,
            valueText = ControlDimensionLogic.formatDimensionLabel(isPercent, baseInfo.getPercentageHeight().getSize(), baseInfo.getAbsoluteHeight()),
            min = 1, max = heightMax,
            property = heightProp,
            onOpenExactInput = { openStyleNumericInput(context, heightProp, isPercent) }
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.edit_view_style),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 72.dp)
            )
            Text(
                text = data.getStyle().getName() ?: "",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            OutlinedButton(onClick = {
                ButtonStyleDialog(context, true, data.getStyle(), object : ButtonStyleDialog.Callback {
                    override fun onStyleSelect(style: org.koishi.launcher.h2co3.control.data.ControlButtonStyle?) {
                        if (style != null) data.setStyle(style)
                    }
                }).show()
            },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                Text(stringResource(R.string.menu_control_set), fontSize = 12.sp)
            }
        }
    }

    @Composable
    private fun ButtonEventForm(data: ControlButtonData) {
        SectionLabel(R.string.edit_view_event)
        val eventData = data.getEvent()
        PropSwitchRow(R.string.edit_button_event_follow, eventData.pointerFollowProperty())
        PropSwitchRow(R.string.edit_button_event_movable, eventData.movableProperty())

        var eventTab by remember { mutableIntStateOf(0) }
        val tabLabels = listOf(
            stringResource(R.string.edit_button_event_press),
            stringResource(R.string.edit_button_event_long_press),
            stringResource(R.string.edit_button_event_click),
            stringResource(R.string.edit_button_event_double_click)
        )
        TabRow(selectedTabIndex = eventTab, modifier = Modifier.padding(top = 4.dp)) {
            tabLabels.forEachIndexed { index, label ->
                Tab(
                    selected = eventTab == index,
                    onClick = { eventTab = index },
                    text = { Text(label, fontSize = 11.sp, maxLines = 1) }
                )
            }
        }
        val e: ButtonEventData.Event = when (eventTab) {
            1 -> eventData.getLongPressEvent()
            2 -> eventData.getClickEvent()
            3 -> eventData.getDoubleClickEvent()
            else -> eventData.getPressEvent()
        }
        EventChildForm(e)
    }

    @Composable
    private fun EventChildForm(e: ButtonEventData.Event) {
        val tick = rememberStyleTick(
            e.autoKeepProperty(), e.autoClickProperty(), e.openMenuProperty(),
            e.switchTouchModeProperty(), e.switchMouseModeProperty(),
            e.inputProperty(), e.quickInputProperty(), e.outputTextProperty()
        )
        Column(modifier = Modifier.padding(top = 6.dp)) {
            PropSwitchRow(R.string.edit_button_event_auto_keep, e.autoKeepProperty())
            PropSwitchRow(R.string.edit_button_event_auto_click, e.autoClickProperty())
            PropSwitchRow(R.string.edit_button_event_open_menu, e.openMenuProperty())
            PropSwitchRow(R.string.edit_button_event_touch_mode, e.switchTouchModeProperty())
            PropSwitchRow(R.string.edit_button_event_mouse_mode, e.switchMouseModeProperty())
            PropSwitchRow(R.string.edit_button_event_input, e.inputProperty())
            PropSwitchRow(R.string.edit_button_event_quick_input, e.quickInputProperty())

            var outText by remember(e) { mutableStateOf(e.getOutputText() ?: "") }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.edit_button_event_output_text),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.widthIn(min = 84.dp)
                )
                OutlinedTextField(
                    value = outText,
                    onValueChange = {
                        outText = it
                        e.outputTextProperty().set(it)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(R.string.edit_button_event_keycodes),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    SelectKeycodeDialog(context, e.outputKeycodesList(), false, true).show()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(R.string.menu_control_set), fontSize = 12.sp)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(R.string.edit_button_event_bind_group),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    val selectedViewGroups: ObservableList<ControlViewGroup> = FXCollections.observableList(ArrayList())
                    for (vg in menu.controller.viewGroups()) {
                        if (e.bindViewGroupList().contains(vg.id)) {
                            selectedViewGroups.add(vg)
                        }
                    }
                    ViewGroupDialog(
                        context, menu, true, selectedViewGroups,
                        ViewGroupDialog.Callback { viewGroups ->
                            val ids = ArrayList<String>()
                            viewGroups.forEach { ids.add(it.id) }
                            e.setBindViewGroup(FXCollections.observableList(ids))
                        }
                    ).show()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(R.string.menu_control_set), fontSize = 12.sp)
                }
            }
        }
    }

    @Composable
    private fun DirectionInfoForm(data: ControlDirectionData) {
        val baseInfo = data.getBaseInfo()
        val tick = rememberStyleTick(
            data.styleProperty(),
            baseInfo.visibilityTypeProperty(), baseInfo.sizeTypeProperty(),
            baseInfo.xPositionProperty(), baseInfo.yPositionProperty(),
            baseInfo.absoluteWidthProperty(),
            baseInfo.getPercentageWidth().sizeProperty(),
            baseInfo.percentageWidthProperty()
        )
        DisposableEffect(baseInfo) {
            val syncListener = InvalidationListener {
                baseInfo.setAbsoluteHeight(baseInfo.getAbsoluteWidth())
                baseInfo.setPercentageHeight(baseInfo.getPercentageWidth().clone())
            }
            baseInfo.absoluteWidthProperty().addListener(syncListener)
            baseInfo.getPercentageWidth().addListener(syncListener)
            baseInfo.percentageWidthProperty().addListener(syncListener)
            onDispose {
                baseInfo.absoluteWidthProperty().removeListener(syncListener)
                baseInfo.getPercentageWidth().removeListener(syncListener)
                baseInfo.percentageWidthProperty().removeListener(syncListener)
            }
        }

        SectionLabel(R.string.edit_view_info)
        VisibilityDropdown(baseInfo)
        StyleSeekBarRow(
            labelRes = R.string.view_info_x,
            valueText = "${baseInfo.getXPosition() / 10f} %",
            min = 0, max = 1000,
            property = baseInfo.xPositionProperty(),
            onOpenExactInput = { openStyleNumericInput(context, baseInfo.xPositionProperty(), true) }
        )
        StyleSeekBarRow(
            labelRes = R.string.view_info_y,
            valueText = "${baseInfo.getYPosition() / 10f} %",
            min = 0, max = 1000,
            property = baseInfo.yPositionProperty(),
            onOpenExactInput = { openStyleNumericInput(context, baseInfo.yPositionProperty(), true) }
        )
        SizeTypeDropdown(baseInfo)
        val isPercent = baseInfo.getSizeType() == BaseInfoData.SizeType.PERCENTAGE
        if (isPercent) {
            ReferenceDropdown(R.string.view_info_reference, baseInfo.getPercentageWidth())
        }
        val sizeProp = if (isPercent) baseInfo.getPercentageWidth().sizeProperty() else baseInfo.absoluteWidthProperty()
        val sizeMax = ControlDimensionLogic.maxDimensionInDp(isPercent, ConvertUtils.px2dip(context, AndroidUtils.getScreenHeight(menu.getActivity()).toFloat()))
        StyleSeekBarRow(
            labelRes = R.string.view_info_size,
            valueText = ControlDimensionLogic.formatDimensionLabel(isPercent, baseInfo.getPercentageWidth().getSize(), baseInfo.getAbsoluteWidth()),
            min = 1, max = sizeMax,
            property = sizeProp,
            onOpenExactInput = { openStyleNumericInput(context, sizeProp, isPercent) }
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Text(
                text = stringResource(R.string.edit_view_style),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 72.dp)
            )
            Text(
                text = data.getStyle().getName() ?: "",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
            )
            OutlinedButton(onClick = {
                DirectionStyleDialog(context, true, data.getStyle(), object : DirectionStyleDialog.Callback {
                    override fun onStyleSelect(style: org.koishi.launcher.h2co3.control.data.ControlDirectionStyle?) {
                        if (style != null) data.setStyle(style)
                    }
                }).show()
            },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                Text(stringResource(R.string.menu_control_set), fontSize = 12.sp)
            }
        }
    }

    @Composable
    private fun DirectionEventForm(data: ControlDirectionData) {
        val tick = rememberStyleTick(
            data.getEvent().upKeycodeProperty(), data.getEvent().downKeycodeProperty(),
            data.getEvent().leftKeycodeProperty(), data.getEvent().rightKeycodeProperty(),
            data.getEvent().sneakKeycodeProperty(), data.getEvent().sneakProperty(),
            data.getEvent().followOptionProperty()
        )
        SectionLabel(R.string.edit_view_event)
        KeycodeBindRow(R.string.edit_direction_event_up, data.getEvent().getUpKeycode()) {
            data.getEvent().upKeycodeProperty()
        }
        KeycodeBindRow(R.string.edit_direction_event_down, data.getEvent().getDownKeycode()) {
            data.getEvent().downKeycodeProperty()
        }
        KeycodeBindRow(R.string.edit_direction_event_left, data.getEvent().getLeftKeycode()) {
            data.getEvent().leftKeycodeProperty()
        }
        KeycodeBindRow(R.string.edit_direction_event_right, data.getEvent().getRightKeycode()) {
            data.getEvent().rightKeycodeProperty()
        }
        PropSwitchRow(R.string.edit_direction_event_sneak, data.getEvent().sneakProperty())
        KeycodeBindRow(R.string.edit_direction_event_sneak_code, data.getEvent().getSneakKeycode()) {
            data.getEvent().sneakKeycodeProperty()
        }

        val currentFollow = data.getEvent().getFollowOption()
        val fixLabel = stringResource(R.string.edit_direction_event_follow_fix)
        val centerLabel = stringResource(R.string.edit_direction_event_follow_center)
        val alwaysLabel = stringResource(R.string.edit_direction_event_follow_always)
        val selectedLabel = when (currentFollow) {
            DirectionEventData.FollowOption.FIXED -> fixLabel
            DirectionEventData.FollowOption.CENTER_FOLLOW -> centerLabel
            else -> alwaysLabel
        }
        SimpleDropdownRow(
            labelRes = R.string.edit_direction_event_follow,
            selectedLabel = selectedLabel,
            options = listOf(
                fixLabel to { data.getEvent().followOptionProperty().set(DirectionEventData.FollowOption.FIXED) },
                centerLabel to { data.getEvent().followOptionProperty().set(DirectionEventData.FollowOption.CENTER_FOLLOW) },
                alwaysLabel to { data.getEvent().followOptionProperty().set(DirectionEventData.FollowOption.FOLLOW) }
            )
        )
    }

    @Composable
    private fun KeycodeBindRow(labelRes: Int, currentKey: Int, propProvider: () -> org.koishi.launcher.h2co3core.fakefx.beans.property.IntegerProperty) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
        ) {
            Text(
                text = stringResource(labelRes),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = currentKey.toString(),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
            OutlinedButton(onClick = {
                val list: ObservableList<Int> = FXCollections.observableList(ArrayList(listOf(currentKey)))
                val dialog = SelectKeycodeDialog(context, list, true, false)
                propProvider().bind(dialog.selectionProperty())
                dialog.show()
            },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                Text(stringResource(R.string.menu_control_set), fontSize = 12.sp)
            }
        }
    }
}