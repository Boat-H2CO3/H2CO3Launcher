package org.koishi.launcher.h2co3.ui

import android.content.Context
import android.content.ContextWrapper
import android.view.View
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
     * Resolves the Activity-backed owner hidden behind ContextThemeWrapper chains
     * (legacy dialogs wrap their Activity context in a theme wrapper).
     */
    private fun resolveOwnerContext(context: Context): Context {
        var current = context
        while (true) {
            if (current is LifecycleOwner &&
                current is SavedStateRegistryOwner &&
                current is ViewModelStoreOwner
            ) {
                return current
            }
            val base = (current as? ContextWrapper)?.baseContext ?: return current
            if (base === current) return current
            current = base
        }
    }

    private fun attachViewTreeOwners(view: View, owner: Context) {
        (owner as? LifecycleOwner)?.let { view.setViewTreeLifecycleOwner(it) }
        (owner as? SavedStateRegistryOwner)?.let { view.setViewTreeSavedStateRegistryOwner(it) }
        (owner as? ViewModelStoreOwner)?.let { view.setViewTreeViewModelStoreOwner(it) }
    }

    /**
     * Creates a [ComposeView] synchronously, applies [H2ComposeTheme], attaches
     * the view-tree owners directly to the view and sets the composable content.
     */
    @JvmStatic
    fun createView(context: Context, content: @Composable () -> Unit): ComposeView {
        val composeView = ComposeView(context)
        attachViewTreeOwners(composeView, resolveOwnerContext(context))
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
     * attached to both that decor and the [ComposeView].
     */
    @JvmStatic
    fun createDialogView(dialog: H2CO3LauncherDialog, content: @Composable () -> Unit): ComposeView {
        val context = dialog.context
        val owner = resolveOwnerContext(context)
        dialog.window?.decorView?.let { decor -> attachViewTreeOwners(decor, owner) }
        return createView(context, content)
    }
}
