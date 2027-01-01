package org.koishi.launcher.h2co3.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import org.koishi.launcher.h2co3.compose.H2ComposeTheme
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherDialog

/**
 * Helpers for hosting Compose content inside activities and legacy dialogs.
 */
object ComposePage {

    /**
     * Creates a [ComposeView] synchronously, applies [H2ComposeTheme] and sets
     * the given composable content.
     */
    @JvmStatic
    fun createView(context: Context, content: @Composable () -> Unit): ComposeView {
        val composeView = ComposeView(context)
        composeView.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool
        )
        composeView.setContent {
            H2ComposeTheme {
                content()
            }
        }
        return composeView
    }

    /**
     * Creates Compose content for a legacy dialog. Dialog windows have their own
     * decor view, so the activity's lifecycle/saved-state/view-model owners are
     * attached to that decor before the [ComposeView] is created.
     */
    @JvmStatic
    fun createDialogView(dialog: H2CO3LauncherDialog, content: @Composable () -> Unit): ComposeView {
        val context = dialog.context
        val decor = dialog.window?.decorView
        if (decor != null) {
            (context as? LifecycleOwner)?.let { decor.setViewTreeLifecycleOwner(it) }
            (context as? SavedStateRegistryOwner)?.let { decor.setViewTreeSavedStateRegistryOwner(it) }
            (context as? ViewModelStoreOwner)?.let { decor.setViewTreeViewModelStoreOwner(it) }
        }
        return createView(context, content)
    }
}
