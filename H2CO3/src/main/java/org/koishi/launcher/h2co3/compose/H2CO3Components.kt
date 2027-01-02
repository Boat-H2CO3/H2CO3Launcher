package org.koishi.launcher.h2co3.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val H2CO3MinTouchTarget = 48.dp
private val H2CO3MinRowHeight = 56.dp

@Composable
fun H2CO3SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = H2CO3MinRowHeight)
            .then(clickableModifier)
            .padding(horizontal = H2CO3Spacing.lg, vertical = H2CO3Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
                    .let { if (enabled) it else it.copy(alpha = 0.38f) }
            )
            if (!summary.isNullOrEmpty()) {
                Spacer(Modifier.height(H2CO3Spacing.xs))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                        .let { if (enabled) it else it.copy(alpha = 0.38f) }
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(H2CO3Spacing.md))
            Box(
                modifier = Modifier.heightIn(min = H2CO3MinTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                trailing()
            }
        }
    }
}

@Composable
fun H2CO3SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true
) {
    H2CO3SettingRow(
        title = title,
        summary = summary,
        enabled = enabled,
        modifier = modifier,
        onClick = { if (enabled) onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled
            )
        }
    )
}

@Composable
fun <T> H2CO3DropdownRow(
    title: String,
    options: List<T>,
    selected: T?,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    label: (T) -> String = { it.toString() }
) {
    var expanded by remember { mutableStateOf(false) }
    H2CO3SettingRow(
        title = title,
        summary = summary,
        enabled = enabled,
        modifier = modifier,
        trailing = {
            Box {
                TextButton(
                    onClick = { expanded = true },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = H2CO3MinTouchTarget)
                ) {
                    Text(
                        text = selected?.let(label).orEmpty(),
                        maxLines = 2,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(max = 240.dp)
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.widthIn(min = 200.dp, max = 360.dp)
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            onClick = {
                                expanded = false
                                onSelected(option)
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun H2CO3Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false
) {
    val colors = if (danger) {
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    } else {
        ButtonDefaults.buttonColors()
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = H2CO3MinTouchTarget),
        enabled = enabled,
        colors = colors,
        contentPadding = PaddingValues(horizontal = H2CO3Spacing.lg, vertical = H2CO3Spacing.sm)
    ) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
fun H2CO3OutlinedDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = H2CO3MinTouchTarget),
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        contentPadding = PaddingValues(horizontal = H2CO3Spacing.lg, vertical = H2CO3Spacing.sm)
    ) {
        Text(text = text, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
fun H2CO3Card(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun H2CO3Progress(
    progress: Float?,
    modifier: Modifier = Modifier
) {
    if (progress == null) {
        LinearProgressIndicator(modifier = modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = modifier.fillMaxWidth()
        )
    }
}

@Composable
fun H2CO3LoadingIndicator(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
fun H2CO3ListItem(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 12.dp
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = H2CO3MinRowHeight)
            .then(clickableModifier)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(H2CO3Spacing.md))
        }
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
                    .let { if (enabled) it else it.copy(alpha = 0.38f) }
            )
            if (!summary.isNullOrEmpty()) {
                Spacer(Modifier.height(H2CO3Spacing.xs))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                        .let { if (enabled) it else it.copy(alpha = 0.38f) }
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(H2CO3Spacing.md))
            Box(
                modifier = Modifier.heightIn(min = H2CO3MinTouchTarget),
                contentAlignment = Alignment.Center
            ) {
                trailing()
            }
        }
    }
}