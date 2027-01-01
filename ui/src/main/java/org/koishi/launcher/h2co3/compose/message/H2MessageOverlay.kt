package org.koishi.launcher.h2co3.compose.message

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.util.concurrent.atomic.AtomicLong
import org.koishi.launcher.h2co3.compose.H2ComposeTheme
import org.koishi.launcher.h2co3core.message.H2CO3MessageManager
import org.koishi.launcher.h2co3core.message.MessageManagerHolder
import org.koishi.launcher.h2co3library.R as UiKitR

/**
 * Pure Compose notification manager replacing RecyclerView-based
 * H2CO3MessageManagerImpl. Keeps the 3.7s auto-dismiss contract and click-to-view
 * full message detail behavior.
 */
class H2ComposeMessageManager : H2CO3MessageManager {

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

object H2MessageOverlayInstaller {
    private const val TAG_KEY = "h2_message_overlay"
    private const val TAG_HASH_KEY = 0x7F0B2026

    @JvmStatic
    fun install(activity: ComponentActivity): H2ComposeMessageManager {
        val decorView = activity.window.decorView as ViewGroup
        val existingIndex = (0 until decorView.childCount).firstOrNull { idx ->
            (decorView.getChildAt(idx).getTag(TAG_HASH_KEY) as? String) == TAG_KEY
        }
        if (existingIndex != null) {
            return MessageManagerHolder.get() as? H2ComposeMessageManager ?: createAndAttach(activity, decorView)
        }
        return createAndAttach(activity, decorView)
    }

    private fun createAndAttach(activity: ComponentActivity, decorView: ViewGroup): H2ComposeMessageManager {
        val manager = H2ComposeMessageManager()
        val composeView = ComposeView(activity)
        composeView.setTag(TAG_HASH_KEY, TAG_KEY)
        composeView.setViewTreeLifecycleOwner(activity)
        composeView.setViewTreeSavedStateRegistryOwner(activity)
        composeView.setViewTreeViewModelStoreOwner(activity)
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        composeView.setContent {
            H2ComposeTheme {
                H2MessageOverlayContent(manager)
            }
        }
        val screenWidth = activity.resources.displayMetrics.widthPixels
        val params = FrameLayout.LayoutParams(
            (screenWidth / 3.3).toInt().coerceAtLeast(120),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        )
        decorView.addView(composeView, params)
        MessageManagerHolder.set(manager)
        return manager
    }
}

@Composable
fun H2MessageOverlayContent(manager: H2ComposeMessageManager) {
    var detail by remember { mutableStateOf<H2ComposeMessageManager.Entry?>(null) }

    Column(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        manager.entries.forEach { entry ->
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
                    .clickable { detail = entry },
                colors = CardDefaults.cardColors(containerColor = bg.copy(alpha = 0.95f), contentColor = fg),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(id = UiKitR.drawable.ic_outline_info_24),
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = entry.type.name,
                            color = fg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = entry.message,
                            color = fg,
                            fontSize = 14.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    val currentDetail = detail
    if (currentDetail != null) {
        AlertDialog(
            onDismissRequest = { detail = null },
            confirmButton = {
                TextButton(onClick = { detail = null }) {
                    Text("OK")
                }
            },
            title = { Text("Message Type: ${currentDetail.type.name}") },
            text = {
                Text(
                    text = currentDetail.message,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            modifier = Modifier.widthIn(min = 280.dp)
        )
    }
}
