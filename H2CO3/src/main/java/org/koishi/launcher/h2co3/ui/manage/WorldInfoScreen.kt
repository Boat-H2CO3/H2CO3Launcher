package org.koishi.launcher.h2co3.ui.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun WorldInfoScreen(
    controller: WorldInfoController,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column {
                    InfoRow(AppEnv.getString("world_name"), controller.name)
                    RowDivider()
                    InfoRow(AppEnv.getString("world_info_game_version"), controller.gameVersion)
                    RowDivider()
                    InfoRow(AppEnv.getString("world_info_random_seed"), controller.seed)
                    RowDivider()
                    InfoRow(AppEnv.getString("world_info_last_played"), controller.lastPlayed)
                    RowDivider()
                    InfoRow(AppEnv.getString("world_info_time"), controller.time)
                    RowDivider()
                    SwitchRow(
                        label = AppEnv.getString("world_info_allow_cheats"),
                        checked = controller.allowCheat,
                        enabled = controller.allowCheatEditable,
                        onCheckedChange = controller::onAllowCheatChanged
                    )
                    RowDivider()
                    SwitchRow(
                        label = AppEnv.getString("world_info_generate_features"),
                        checked = controller.generateStructure,
                        enabled = controller.generateStructureEditable,
                        onCheckedChange = controller::onGenerateStructureChanged
                    )
                    RowDivider()
                    DropdownRow(
                        label = AppEnv.getString("world_info_difficulty"),
                        options = controller.difficultyOptions,
                        selectedIndex = controller.difficultyIndex,
                        enabled = controller.difficultyEditable,
                        onSelect = controller::onDifficultySelected
                    )
                }
            }

            if (controller.playerInfoVisible) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column {
                        InfoRow(AppEnv.getString("world_info_player_location"), controller.location)
                        RowDivider()
                        InfoRow(AppEnv.getString("world_info_player_last_death_location"), controller.lastDeath)
                        RowDivider()
                        InfoRow(AppEnv.getString("world_info_player_spawn"), controller.spawn)
                        RowDivider()
                        DropdownRow(
                            label = AppEnv.getString("world_info_player_game_type"),
                            options = controller.gameTypeOptions,
                            selectedIndex = controller.gameTypeIndex,
                            enabled = controller.gameTypeEditable,
                            onSelect = controller::onGameTypeSelected
                        )
                        RowDivider()
                        EditableRow(
                            label = AppEnv.getString("world_info_player_health"),
                            value = controller.health,
                            enabled = controller.healthEditable,
                            onValueChange = controller::onHealthChanged
                        )
                        RowDivider()
                        EditableRow(
                            label = AppEnv.getString("world_info_player_food_level"),
                            value = controller.foodLevel,
                            enabled = controller.foodEditable,
                            onValueChange = controller::onFoodLevelChanged
                        )
                        RowDivider()
                        EditableRow(
                            label = AppEnv.getString("world_info_player_xp_level"),
                            value = controller.xpLevel,
                            enabled = controller.xpEditable,
                            onValueChange = controller::onXpLevelChanged
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@Composable
private fun DropdownRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        val selectedText = options.getOrNull(selectedIndex) ?: ""
        if (enabled) {
            Box {
                TextButton(
                    onClick = { expanded = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = selectedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        textAlign = TextAlign.End
                    )
                    Icon(
                        painter = painterResource(R.drawable.feature_manage_ic_arrow_forward),
                        contentDescription = null,
                        tint = LocalContentColor.current,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(90f)
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    options.forEachIndexed { index, option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                expanded = false
                                onSelect(index)
                            }
                        )
                    }
                }
            }
        } else {
            Text(
                text = selectedText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun EditableRow(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.End
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .width(88.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        )
    }
}
