package org.koishi.launcher.h2co3.welcome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mio.manager.RendererManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3core.util.java.JavaManager
import org.koishi.launcher.h2co3launcher.plugins.DriverPlugin
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools

private data class RuntimeItemUiState(
    val item: RuntimeItem,
    val latest: Boolean = false,
    val checking: Boolean = true,
    val installing: Boolean = false
)

@Composable
fun InstallScreen(onEnterMain: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var states by remember {
        mutableStateOf(RuntimeItem.entries.filter { it.isSupported() }.map { RuntimeItemUiState(item = it) })
    }
    var ready by remember { mutableStateOf(false) }
    var installingAll by remember { mutableStateOf(false) }
    var enteredMain by remember { mutableStateOf(false) }

    fun enterMainOnce() {
        if (enteredMain) return
        enteredMain = true
        RendererManager.init(context)
        RendererPlugin.init(context)
        DriverPlugin.init(context)
        JavaManager.init()
        onEnterMain()
    }

    LaunchedEffect(Unit) {
        H2CO3LauncherTools.loadPaths(context)
        val latestMap = withContext(Dispatchers.IO) {
            val checked = WelcomeRuntime.checkAll()
            WelcomeRuntime.ensureResolvConf()
            checked
        }
        states = RuntimeItem.entries.filter { it.isSupported() }.map { item ->
            RuntimeItemUiState(
                item = item,
                latest = latestMap[item] == true,
                checking = false
            )
        }
        ready = true
        if (states.all { it.latest }) {
            enterMainOnce()
        }
    }

    fun startInstall() {
        if (installingAll) return
        val pending = states.filter { !it.latest }
        if (pending.isEmpty()) {
            enterMainOnce()
            return
        }
        installingAll = true
        states = states.map { state ->
            if (state.latest) state else state.copy(installing = true, checking = false)
        }
        scope.launch {
            var remaining = pending.size
            pending.forEach { pendingState ->
                launch {
                    val item = pendingState.item
                    val ok = withContext(Dispatchers.IO) { item.install(context) }
                    states = states.map { state ->
                        if (state.item == item) {
                            state.copy(
                                latest = state.latest || ok,
                                installing = false,
                                checking = false
                            )
                        } else {
                            state
                        }
                    }
                    remaining -= 1
                    if (states.all { it.latest }) {
                        enterMainOnce()
                    } else if (remaining == 0) {
                        installingAll = false
                    }
                }
            }
        }
    }

    WelcomeScaffold(
        title = stringResource(R.string.splash_runtime_title),
        progress = 4,
        nextEnabled = ready && !installingAll && states.any { !it.latest },
        onNext = { startInstall() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            states.forEach { state ->
                RuntimeItemRow(state)
            }
        }
    }
}

@Composable
private fun RuntimeItemRow(state: RuntimeItemUiState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                if (state.checking || state.installing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp
                    )
                } else {
                    Icon(
                        painter = painterResource(
                            if (state.latest) {
                                R.drawable.feature_welcome_ic_done
                            } else {
                                R.drawable.feature_welcome_ic_update
                            }
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(Modifier.width(15.dp))
            Text(
                text = stringResource(state.item.titleRes),
                style = MaterialTheme.typography.titleMedium,
                fontSize = 16.sp
            )
        }
    }
}
