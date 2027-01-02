package org.koishi.launcher.h2co3.compose.dialog

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.lang.ref.WeakReference
import org.koishi.launcher.h2co3.compose.H2CO3ComposeTheme

/**
 * Functional dismiss callback compatible with both Kotlin `setOnDismissListener { ... }`
 * and Java `dialog.setOnDismissListener(d -> ...)` lambdas.
 */
@FunctionalInterface
fun interface H2CO3DialogOnDismissListener {
    fun onDismiss(dialog: H2CO3ComposeDialog)
}

/**
 * Lightweight dismiss handle returned to callers that only need to close a
 * dialog programmatically (e.g. ComposeAlertDialog callers).
 */
open class H2CO3DialogHandle(private val onDismissAction: () -> Unit) {
    open fun dismiss() = onDismissAction.invoke()

    open fun dismissDialog() = dismiss()
}

/**
 * Replacement base class for dialogs that previously extended Rikka
 * legacy MaterialDialog. Content is rendered by Compose's own
 * `androidx.compose.ui.window.Dialog` inside the host overlay's composition tree,
 * driven by [H2CO3DialogCenter], with no manual MaterialDialog window management.
 */
open class H2CO3ComposeDialog(
    open val context: Context
) {
    internal val cancelableState = mutableStateOf(true)
    internal val touchOutsideState = mutableStateOf(true)
    internal val fillWidthState = mutableStateOf(false)
    internal val fillHeightState = mutableStateOf(false)
    internal val preferredMaxWidthState = mutableStateOf(
        org.koishi.launcher.h2co3.compose.H2CO3ResponsivePolicy.DEFAULT_DIALOG_MAX_WIDTH_DP
    )
    internal val preferredMaxHeightState = mutableStateOf(
        org.koishi.launcher.h2co3.compose.H2CO3ResponsivePolicy.DEFAULT_DIALOG_MAX_HEIGHT_DP
    )
    internal val titleState = mutableStateOf<CharSequence?>(null)
    internal val contentState = mutableStateOf<(@Composable () -> Unit)?>(null)

    private var dismissListener: H2CO3DialogOnDismissListener? = null
    private var dismissNotified = false

    var isShowing: Boolean = false
        internal set

    internal var hostActivity: Activity? = null

    val ownerActivity: Activity? by lazy { resolveActivity(context) }

    val window: H2CO3DialogWindow = H2CO3DialogWindow(this)

    inner class H2CO3DialogWindow internal constructor(private val owner: H2CO3ComposeDialog) {
        fun setLayout(width: Int, height: Int) {
            owner.fillWidthState.value = width == WindowManager.LayoutParams.MATCH_PARENT
            owner.fillHeightState.value = height == WindowManager.LayoutParams.MATCH_PARENT
        }
    }

    open fun setDialogContent(content: @Composable () -> Unit) {
        contentState.value = content
    }

    open fun show() {
        H2CO3DialogCenter.show(this)
    }

    open fun dismiss() {
        H2CO3DialogCenter.dismiss(this)
    }

    open fun dismissDialog() {
        dismiss()
    }

    open fun setCancelable(cancelable: Boolean) {
        cancelableState.value = cancelable
    }

    open fun setCanceledOnTouchOutside(cancel: Boolean) {
        touchOutsideState.value = cancel
    }

    /**
     * Preferred maximum width in dp for standard (non fill-width) dialogs; the host still clamps
     * this to the live window size so split-screen and freeform windows never overflow.
     */
    open fun setPreferredMaxWidth(widthDp: Float) {
        preferredMaxWidthState.value = widthDp
    }

    open fun setPreferredMaxHeight(heightDp: Float) {
        preferredMaxHeightState.value = heightDp
    }

    open fun setTitle(title: CharSequence?) {
        titleState.value = title
    }

    open fun setTitle(titleId: Int) {
        setTitle(context.getString(titleId))
    }

    fun setOnDismissListener(listener: H2CO3DialogOnDismissListener?) {
        dismissListener = listener
    }

    fun getString(resId: Int): String = context.getString(resId)

    fun getString(resId: Int, vararg formatArgs: Any): String = context.getString(resId, *formatArgs)

    internal fun markShown() {
        isShowing = true
        dismissNotified = false
    }

    internal fun markDismissedAndNotify() {
        isShowing = false
        if (!dismissNotified) {
            dismissNotified = true
            dismissListener?.onDismiss(this)
        }
    }

    companion object {
        internal fun resolveActivity(ctx: Context?): Activity? {
            var current = ctx
            while (current != null) {
                if (current is Activity) return current
                val next = (current as? ContextWrapper)?.baseContext ?: return null
                if (next === current) return null
                current = next
            }
            return null
        }
    }
}

/**
 * Global event queue bridging legacy `dialog.show()` calls (Java/Kotlin hosts,
 * background callbacks) into compose-tree `Dialog` hosts.
 */
object H2CO3DialogCenter {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val queue = DialogRequestQueue<H2CO3ComposeDialog>()
    private val overlays = java.util.WeakHashMap<Activity, ComposeView>()
    private var lastResumedActivity = WeakReference<Activity>(null)

    internal val items: List<H2CO3ComposeDialog>
        get() = queue.items

    fun registerActivityLifecycleTracking(app: android.app.Application) {
        app.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                lastResumedActivity = WeakReference(activity)
            }

            override fun onActivityDestroyed(activity: Activity) {
                overlays.remove(activity)
                mainHandler.post {
                    val toClose = queue.items.filter { it.ownerActivity === activity }
                    toClose.forEach { dismiss(it) }
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
        })
    }

    fun show(dialog: H2CO3ComposeDialog) {
        runOnMain {
            if (dialog.isShowing || queue.contains(dialog)) return@runOnMain
            val activity = dialog.ownerActivity ?: lastResumedActivity.get()
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                // Never drop callbacks silently: run dismiss listeners so waiting
                // latches/futures are released even if the owner is gone.
                dialog.markDismissedAndNotify()
                return@runOnMain
            }
            if (activity.isFinishing || activity.isDestroyed) return@runOnMain
            dialog.hostActivity = activity
            ensureOverlayInstalled(activity)
            if (queue.addUnique(dialog)) {
                dialog.markShown()
            }
        }
    }

    fun dismiss(dialog: H2CO3ComposeDialog) {
        runOnMain {
            val removed = queue.remove(dialog)
            if (removed || dialog.isShowing) {
                dialog.markDismissedAndNotify()
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }

    private fun ensureOverlayInstalled(activity: Activity) {
        val existing = overlays[activity]
        if (existing != null && existing.isAttachedToWindow) return

        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val view = ComposeView(activity)
        view.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnDetachedFromWindow
        )
        (activity as? LifecycleOwner)?.let { view.setViewTreeLifecycleOwner(it) }
        (activity as? SavedStateRegistryOwner)?.let { view.setViewTreeSavedStateRegistryOwner(it) }
        (activity as? ViewModelStoreOwner)?.let { view.setViewTreeViewModelStoreOwner(it) }
        view.setOnTouchListener { _, _ -> false }
        view.isClickable = false
        view.isFocusable = false
        view.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        view.setContent {
            H2CO3ComposeTheme {
                H2CO3DialogHost(activity)
            }
        }
        content.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlays[activity] = view
    }
}



@Composable
fun H2CO3DialogHost(activity: Activity) {
    val visibleDialogs = H2CO3DialogCenter.items.filter { (it.hostActivity ?: it.ownerActivity) === activity }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val windowWidthDp = maxWidth.value
        val windowHeightDp = maxHeight.value

        visibleDialogs.forEach { dialog ->
            key(dialog) {
                val cancelable by dialog.cancelableState
                val touchOutside by dialog.touchOutsideState
                val fillW by dialog.fillWidthState
                val fillH by dialog.fillHeightState
                val preferredMaxW by dialog.preferredMaxWidthState
                val preferredMaxH by dialog.preferredMaxHeightState
                val content by dialog.contentState

                val widthCapDp = org.koishi.launcher.h2co3.compose.H2CO3ResponsivePolicy.dialogMaxWidth(
                    windowWidthDp = windowWidthDp,
                    preferredMaxWidthDp = preferredMaxW,
                    fillWidth = fillW
                )
                val minWidthDp = org.koishi.launcher.h2co3.compose.H2CO3ResponsivePolicy.dialogMinWidth(
                    windowWidthDp = windowWidthDp,
                    maxWidthDp = widthCapDp
                )
                val heightCapDp = org.koishi.launcher.h2co3.compose.H2CO3ResponsivePolicy.dialogMaxHeight(
                    windowHeightDp = windowHeightDp,
                    preferredMaxHeightDp = preferredMaxH,
                    fillHeight = fillH
                )

                Dialog(
                    onDismissRequest = { dialog.dismiss() },
                    properties = DialogProperties(
                        dismissOnBackPress = cancelable,
                        dismissOnClickOutside = cancelable && touchOutside,
                        usePlatformDefaultWidth = false
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val surfaceModifier = Modifier
                            .then(
                                if (fillW) {
                                    Modifier.widthIn(max = widthCapDp.dp).fillMaxWidth()
                                } else {
                                    Modifier.widthIn(min = minWidthDp.dp, max = widthCapDp.dp)
                                }
                            )
                            .then(if (fillH) Modifier.fillMaxHeight() else Modifier)
                            .heightIn(max = heightCapDp.dp)
                        Surface(
                            modifier = surfaceModifier,
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 6.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .then(if (fillW) Modifier.fillMaxWidth() else Modifier)
                                    .then(if (fillH) Modifier.fillMaxHeight() else Modifier),
                                contentAlignment = Alignment.Center
                            ) {
                                content?.invoke()
                            }
                        }
                    }
                }
            }
        }
    }
}