package org.koishi.launcher.h2co3.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.feature.manage.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ModpackFileSelectionScreen(
    controller: ModpackFileSelectionController,
    modifier: Modifier = Modifier
) {
    if (controller.loading) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val flattened = controller.flatten()
        val expanded = controller.expandedPaths
        val state = controller.versionState
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(flattened, key = { it.first.basePath }) { (node, depth) ->
                TreeRow(
                    node = node,
                    depth = depth,
                    expanded = node.basePath in expanded,
                    state = state,
                    onToggleExpand = { controller.toggleExpanded(node) },
                    onToggleCheck = { controller.toggleChecked(node) }
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
        Button(
            onClick = { controller.submit() },
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Text(AppEnv.getString("button_next"))
        }
    }
}

@Composable
private fun TreeRow(
    node: ModpackTreeNode,
    depth: Int,
    expanded: Boolean,
    state: Int,
    onToggleExpand: () -> Unit,
    onToggleCheck: () -> Unit
) {
    val checkState = when {
        node.indeterminate -> ToggleableState.Indeterminate
        node.selected -> ToggleableState.On
        else -> ToggleableState.Off
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (8 + depth * 16).dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (node.children.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.feature_manage_ic_arrow_forward),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(if (expanded) 90f else 0f)
                )
            }
        } else {
            Spacer(Modifier.width(28.dp))
        }
        TriStateCheckbox(
            state = checkState,
            onClick = onToggleCheck
        )
        Spacer(Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!node.comment.isNullOrEmpty()) {
                Text(
                    text = node.comment,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
