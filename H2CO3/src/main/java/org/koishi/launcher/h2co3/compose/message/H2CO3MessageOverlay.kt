package org.koishi.launcher.h2co3.compose.message

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.util.concurrent.atomic.AtomicLong
import org.koishi.launcher.h2co3.compose.H2CO3ComposeTheme
import org.koishi.launcher.h2co3.R as UiKitR
import org.koishi.launcher.h2co3core.message.H2CO3MessageManager
import org.koishi.launcher.h2co3core.message.MessageManagerHolder

/**
 * Pure Compose notification manager replacing RecyclerView-based
 * H2CO3MessageManagerImpl. Keeps the 3.7s auto-dismiss contract and click-to-view
 * full message detail behavior.
 */
class H2CO3ComposeMessageManager : H2CO3MessageManager {

    data class Entry(val id: Long, val type: H2CO3MessageManager.NotificationItem.Type, val message: String)

    private val handler = Handler(Looper.getMainLooper())
    private val nextId = AtomicLong(1)
    val entries = mutableStateListOf<Entry>()

    override fun addNotification(type: H2CO3MessageManager.NotificationItem.Type, message: String) {
        val entry = Entry(nextId.getAndIncrement(), type, message)
        handler.post {
            entries.add(entry)
            handler.postDelayed({
                entries.removeAll { it.id == entry.id }
            }, 3700L)
        }
    }

    override fun getNotifications(): List<H2CO3MessageManager.NotificationItem> =
        entries.map { H2CO3MessageManager.NotificationItem(it.type, it.message) }
}

object H2CO3MessageOverlayInstaller {
    private const val TAG_KEY = "h2_message_overlay"
    private const val TAG_HASH_KEY = 0x7F0B2026

    @JvmStatic
    fun install(activity: ComponentActivity): H2CO3ComposeMessageManager {
        val decorView = activity.window.decorView as ViewGroup
        val existingIndex = (0 until decorView.childCount).firstOrNull { idx ->
            (decorView.getChildAt(idx).getTag(TAG_HASH_KEY) as? String) == TAG_KEY
        }
        if (existingIndex != null) {
            return MessageManagerHolder.get() as? H2CO3ComposeMessageManager ?: createAndAttach(activity, decorView)
        }
        return createAndAttach(activity, decorView)
    }

    private fun createAndAttach(activity: ComponentActivity, decorView: ViewGroup): H2CO3ComposeMessageManager {
        val manager = H2CO3ComposeMessageManager()
        val composeView = ComposeView(activity)
        composeView.setTag(TAG_HASH_KEY, TAG_KEY)
        composeView.setViewTreeLifecycleOwner(activity)
        composeView.setViewTreeSavedStateRegistryOwner(activity)
        composeView.setViewTreeViewModelStoreOwner(activity)
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        composeView.setContent {
            H2CO3ComposeTheme {
                H2CO3MessageOverlayContent(manager)
            }
        }
        
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        )
        decorView.addView(composeView, params)
        MessageManagerHolder.set(manager)
        return manager
    }
}

@Composable
fun H2CO3MessageOverlayContent(manager: H2CO3ComposeMessageManager) {
    var detail by remember { mutableStateOf<H2CO3ComposeMessageManager.Entry?>(null) }
    val configuration = LocalConfiguration.current
    val maxWindowWidth = configuration.screenWidthDp.coerceAtLeast(160).dp
    val maxWindowHeight = configuration.screenHeightDp.coerceAtLeast(200).dp
    val toastWidth = org.koishi.launcher.h2co3.compose.H2CO3ResponsivePolicy
        .toastWidthDp(configuration.screenWidthDp.toFloat()).dp

    Column(
        modifier = Modifier
            .width(toastWidth)
            .padding(12.dp)
            .heightIn(max = maxWindowHeight * 0.55f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        manager.entries.takeLast(3).forEach { entry ->
            androidx.compose.runtime.key(entry.id) {
                val (bg, fg) = when (entry.type) {
                    H2CO3MessageManager.NotificationItem.Type.ERROR ->
                        MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
                    H2CO3MessageManager.NotificationItem.Type.WARNING ->
                        MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.onTertiary
                    H2CO3MessageManager.NotificationItem.Type.INFO ->
                        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
                    H2CO3MessageManager.NotificationItem.Type.DEBUG ->
                        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { detail = entry },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = bg.copy(alpha = 0.96f), contentColor = fg),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = UiKitR.drawable.ic_outline_info_24),
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.type.name,
                                color = fg,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = entry.message,
                                color = fg,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    val currentDetail = detail
    if (currentDetail != null) {
        AlertDialog(
            onDismissRequest = { detail = null },
            modifier = Modifier.widthIn(min = 280.dp, max = 520.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            confirmButton = {
                TextButton(onClick = { detail = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(UiKitR.string.dialog_positive))
                }
            },
            title = { Text("Message Type: ${currentDetail.type.name}") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = currentDetail.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        )
    }
}