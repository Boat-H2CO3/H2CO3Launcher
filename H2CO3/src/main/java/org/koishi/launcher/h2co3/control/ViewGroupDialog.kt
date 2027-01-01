package org.koishi.launcher.h2co3.control

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.control.data.ControlViewGroup
import org.koishi.launcher.h2co3core.fakefx.beans.InvalidationListener
import org.koishi.launcher.h2co3core.fakefx.collections.ObservableList
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog
import java.util.Collections
import java.util.UUID

class ViewGroupDialog(
    context: Context,
    private val gameMenu: GameMenu,
    private val select: Boolean,
    private val selectedGroups: ObservableList<ControlViewGroup>,
    private val callback: Callback?
) : H2ComposeDialog(context) {

    fun interface Callback {
        fun onSelect(viewGroup: ObservableList<ControlViewGroup>)
    }

    private var refreshTick by mutableStateOf(0)

    init {
        setCancelable(false)
        setDialogContent {
            ViewGroupContent()
        }
    }

    private fun isSelected(group: ControlViewGroup): Boolean {
        val id = group.id
        for (g in selectedGroups) {
            if (g.id == id) return true
        }
        return false
    }

    @Composable
    private fun ViewGroupContent() {
        val groupsObservable = gameMenu.controller.viewGroups()
        DisposableEffect(groupsObservable) {
            val listener = InvalidationListener { refreshTick++ }
            groupsObservable.addListener(listener)
            onDispose { groupsObservable.removeListener(listener) }
        }
        DisposableEffect(selectedGroups) {
            val listener = InvalidationListener { refreshTick++ }
            selectedGroups.addListener(listener)
            onDispose { selectedGroups.removeListener(listener) }
        }
        val groups = rememberList(refreshTick, groupsObservable)

        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 480.dp)
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = stringResource(R.string.menu_controls_groups),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!select) {
                OutlinedButton(
                    onClick = {
                        val fresh = ControlViewGroup(UUID.randomUUID().toString())
                        EditViewGroupDialog(
                            context,
                            gameMenu,
                            fresh,
                            object : EditViewGroupDialog.Callback {
                                override fun onPositive(name: String, visibility: ControlViewGroup.Visibility) {
                                    val viewGroup = ControlViewGroup(UUID.randomUUID().toString())
                                    viewGroup.name = name
                                    viewGroup.visibility = visibility
                                    gameMenu.controller.addViewGroup(viewGroup)
                                    refreshTick++
                                }
                            }
                        ).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).padding(top = 10.dp)
                ) {
                    Text(stringResource(R.string.menu_control_view_group_add), fontSize = 13.sp)
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(top = 8.dp)
            ) {
                itemsIndexed(groups, key = { _, g -> g.id }) { index, group ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(vertical = 2.dp)
                    ) {
                        if (select) {
                            Checkbox(
                                checked = isSelected(group),
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        if (!isSelected(group)) selectedGroups.add(group)
                                    } else {
                                        selectedGroups.removeIf { it.id == group.id }
                                    }
                                    refreshTick++
                                }
                            )
                        }
                        Text(
                            text = group.name ?: "",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (!select) {
                            IconButton(onClick = {
                                val pos = index - 1
                                if (pos in groups.indices) {
                                    Collections.swap(groupsObservable, index, pos)
                                    gameMenu.controller.updateViewGroup(group)
                                    refreshTick++
                                }
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_arrow_upward_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                val pos = index + 1
                                if (pos < groups.size) {
                                    Collections.swap(groupsObservable, index, pos)
                                    gameMenu.controller.updateViewGroup(group)
                                    refreshTick++
                                }
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_arrow_downward_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                EditViewGroupDialog(
                                    context,
                                    gameMenu,
                                    group,
                                    object : EditViewGroupDialog.Callback {
                                        override fun onPositive(name: String, visibility: ControlViewGroup.Visibility) {
                                            group.name = name
                                            group.visibility = visibility
                                            gameMenu.controller.updateViewGroup(group)
                                            refreshTick++
                                        }
                                    }
                                ).show()
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_baseline_edit_24),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                val builder = H2CO3LauncherAlertDialog.Builder(context)
                                builder.setCancelable(false)
                                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO)
                                builder.setMessage(context.getString(R.string.menu_control_view_group_delete))
                                builder.setPositiveButton {
                                    gameMenu.controller.removeViewGroup(group)
                                    refreshTick++
                                }
                                builder.setNegativeButton(null)
                                builder.create().show()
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
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Button(onClick = {
                    if (callback != null) {
                        callback.onSelect(selectedGroups)
                    }
                    dismiss()
                },
    modifier = Modifier.heightIn(min = 48.dp)
) {
                    Text(stringResource(org.koishi.launcher.h2co3.ui.R.string.dialog_positive))
                }
            }
        }
    }

    @Composable
    private fun rememberList(tick: Int, source: List<ControlViewGroup>): List<ControlViewGroup> {
        return androidx.compose.runtime.remember(tick, source.size) { source.toList() }
    }
}