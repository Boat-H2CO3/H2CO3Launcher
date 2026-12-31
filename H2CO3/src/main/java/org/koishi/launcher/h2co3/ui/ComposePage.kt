package org.koishi.launcher.h2co3.ui

import android.content.Context
import android.view.ViewGroup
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
 * Bridge between the legacy page framework and Compose.
 *
 * Pages built with Compose must create their [ComposeView] synchronously
 * (never through the legacy AsyncLayoutInflater path) so the composition is
 * attached to a real window immediately. BaseActivity inherits MaterialActivity
 * (AppCompatActivity), which already provides ViewTreeLifecycleOwner and
 * SavedStateRegistryOwner required by ComposeView.
 */
object ComposePage {

    /**
     * Creates a [ComposeView] synchronously, applies [H2ComposeTheme] and sets
     * the given composable content. Callers are responsible for adding the
     * returned view to their page container (see [attach]).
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

    /**
     * Creates the [ComposeView] and adds it to [parent] with match_parent
     * layout params.
     */
    @JvmStatic
    fun attach(parent: ViewGroup, context: Context, content: @Composable () -> Unit): ComposeView {
        val composeView = createView(context, content)
        parent.addView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        return composeView
    }

    /**
     * Explicitly disposes the composition, e.g. when a legacy page is torn
     * down without being detached from its parent.
     */
    @JvmStatic
    fun dispose(view: ComposeView?) {
        view?.disposeComposition()
    }
}
