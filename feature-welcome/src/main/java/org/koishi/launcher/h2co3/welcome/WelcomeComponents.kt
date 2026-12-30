package org.koishi.launcher.h2co3.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.feature.welcome.R

private val BOTTOM_BAR_HEIGHT = 56.dp
private val NEXT_BUTTON_MARGIN = 15.dp

@Composable
fun WelcomeTopBar(title: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BOTTOM_BAR_HEIGHT)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun WelcomeBottomBar(
    progress: Int,
    nextEnabled: Boolean,
    onNext: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(BOTTOM_BAR_HEIGHT)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        LinearProgressIndicator(
            progress = { (progress.coerceIn(0, 4)) / 4f },
            modifier = Modifier
                .width(50.dp)
                .align(Alignment.Center)
        )
        FloatingActionButton(
            onClick = { if (nextEnabled) onNext() },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(NEXT_BUTTON_MARGIN),
            containerColor = if (nextEnabled) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            contentColor = if (nextEnabled) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.feature_welcome_ic_arrow_forward),
                contentDescription = null
            )
        }
    }
}

@Composable
fun WelcomeScaffold(
    progress: Int,
    nextEnabled: Boolean,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (title != null) {
            WelcomeTopBar(title = title)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            content = content
        )
        WelcomeBottomBar(
            progress = progress,
            nextEnabled = nextEnabled,
            onNext = onNext
        )
    }
}
