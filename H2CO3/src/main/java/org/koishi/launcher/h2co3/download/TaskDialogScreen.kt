package org.koishi.launcher.h2co3.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.compose.H2CO3Progress
import org.koishi.launcher.h2co3.compose.observeAsStateWithLifecycle
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun TaskDialogScreen(
    controller: TaskMonitorController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = controller.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = controller.speedText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val stacked = maxWidth < 480.dp
            val stageList: @Composable (Modifier) -> Unit = { m ->
                LazyColumn(
                    modifier = m,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(controller.stages, key = { it.stage }) { stage ->
                        TaskStageRow(stage)
                    }
                }
            }
            val taskList: @Composable (Modifier) -> Unit = { m ->
                LazyColumn(
                    modifier = m,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(controller.activeTasks, key = { it.id }) { task ->
                        TaskProgressRow(task)
                    }
                }
            }
            if (stacked) {
                Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    stageList(Modifier.fillMaxWidth().weight(0.38f))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    taskList(Modifier.fillMaxWidth().weight(0.62f))
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    stageList(Modifier.weight(0.45f).fillMaxHeight())
                    Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                    taskList(Modifier.weight(0.55f).fillMaxHeight())
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = { controller.cancel() },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(AppEnv.getString("button_cancel"))
            }
        }
    }
}

@Composable
private fun TaskStageRow(stage: TaskStageItem) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(stageIconRes(stage.status)),
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stage.displayText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun stageIconRes(status: TaskStageStatus): Int {
    return when (status) {
        TaskStageStatus.PENDING -> R.drawable.feature_download_ic_stage_pending
        TaskStageStatus.RUNNING -> R.drawable.feature_download_ic_stage_running
        TaskStageStatus.SUCCEEDED -> R.drawable.feature_download_ic_stage_done
        TaskStageStatus.FAILED -> R.drawable.feature_download_ic_close
    }
}

@Composable
private fun TaskProgressRow(item: ActiveTaskItem) {
    val task = item.task
    val progressState = task.progressProperty().observeAsStateWithLifecycle()
    val messageState = task.messageProperty().observeAsStateWithLifecycle()
    val progress = progressState.value?.toDouble() ?: 0.0
    val message = messageState.value
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = item.name ?: task.name.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))
        H2CO3Progress(
            progress = if (progress < 0.0) null else progress.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
        if (!message.isNullOrEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
