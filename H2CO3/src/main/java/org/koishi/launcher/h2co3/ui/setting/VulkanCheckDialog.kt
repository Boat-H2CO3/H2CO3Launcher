package org.koishi.launcher.h2co3.ui.setting


import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mio.device.VulkanCapabilities
import com.mio.device.VulkanCheckManager
import com.mio.device.VulkanDependency
import com.mio.device.VulkanRequirements
import com.mio.device.profileSupport
import com.mio.device.supports
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog

class VulkanCheckDialog(context: Context) : H2CO3ComposeDialog(context) {
    init {
        setDialogContent {
            VulkanCheckScreen(onDismiss = { dismiss() })
        }
    }
}

@Composable
fun VulkanCheckScreen(onDismiss: () -> Unit = {}) {
    var capabilities by remember { mutableStateOf<VulkanCapabilities?>(null) }
    var running by remember { mutableStateOf(true) }
    var checkKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(checkKey) {
        running = true
        capabilities = VulkanCheckManager.check(useCustomDriver = false, driver = null)
        running = false
    }

    Column(
        modifier = Modifier
            .widthIn(min = 280.dp, max = 480.dp)
            .fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.vulkan_check_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 400.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            if (running) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.vulkan_check_running),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val caps = capabilities
                if (caps == null) {
                    Text(
                        text = stringResource(R.string.vulkan_check_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    VulkanCheckContent(caps)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { checkKey++ },
                enabled = !running,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.vulkan_check_start))
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.dialog_positive))
            }
        }
    }
}

@Composable
private fun VulkanCheckContent(capabilities: VulkanCapabilities) {
    val profiles = remember(capabilities) { capabilities.profileSupport() }
    val supportedCount = profiles.count { it.supported }
    val summary = when {
        supportedCount == profiles.size && profiles.isNotEmpty() ->
            stringResource(R.string.vulkan_check_support_all, profiles.first().since)
        supportedCount == 0 -> stringResource(R.string.vulkan_check_support_none)
        else -> stringResource(R.string.vulkan_check_support_partial)
    }
    Text(
        text = summary,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    if (supportedCount == 0) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.vulkan_check_gl_alternative),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (profiles.distinctBy { it.supported }.size > 1) {
        VulkanSectionTitle(stringResource(R.string.vulkan_check_versions))
        profiles.forEach { profile ->
            Text(
                text = stringResource(R.string.vulkan_check_version_range, profile.versionRangeText) + " " +
                    stringResource(
                        if (profile.supported) {
                            R.string.vulkan_check_profile_support
                        } else {
                            R.string.vulkan_check_profile_unsupport
                        }
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = if (profile.supported) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.vulkan_check_version, capabilities.versionString),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = stringResource(
            R.string.vulkan_check_driver,
            stringResource(R.string.vulkan_check_driver_system)
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    VulkanSectionTitle(stringResource(R.string.vulkan_check_extensions))
    VulkanRequirements.EXTENSIONS.forEach { dependency ->
        VulkanDependencyRow(dependency, capabilities.supports(dependency))
    }
    VulkanSectionTitle(stringResource(R.string.vulkan_check_features))
    VulkanRequirements.FEATURES.forEach { dependency ->
        VulkanDependencyRow(dependency, capabilities.supports(dependency))
    }
}

@Composable
private fun VulkanDependencyRow(dependency: VulkanDependency, supported: Boolean) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = if (supported) {
                dependency.name
            } else {
                stringResource(R.string.vulkan_check_item_name_missing, dependency.name)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (supported) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.error
            }
        )
        if (dependency.requiredIn.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.vulkan_check_dep_required,
                    dependency.requiredIn.joinToString { it.displayText }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        if (dependency.optionalIn.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.vulkan_check_dep_optional,
                    dependency.optionalIn.joinToString { it.displayText }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun VulkanSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}
