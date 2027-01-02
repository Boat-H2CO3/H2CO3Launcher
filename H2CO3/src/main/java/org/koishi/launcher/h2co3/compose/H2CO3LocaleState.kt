package org.koishi.launcher.h2co3.compose

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import org.koishi.launcher.h2co3core.util.LocaleUtils
import java.util.Locale

/**
 * Observable locale revision for Compose roots. Applying a language updates the
 * persisted setting, refreshes the underlying Resources caches and bumps the
 * Compose revision so stringResource consumers recompose immediately even when
 * Activity configChanges prevents an Activity recreate.
 */
object H2CO3LocaleState {

    private val revisionState = mutableIntStateOf(0)
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    val revision: State<Int> = revisionState

    @JvmStatic
    fun currentRevision(): Int = revisionState.intValue

    @JvmStatic
    fun applyLanguage(context: Context, langIndex: Int) {
        LocaleUtils.changeLanguage(context.applicationContext ?: context, langIndex)
        LocaleUtils.applyLocaleToResources(context, langIndex)
        LocaleUtils.applyLocaleToResources(context.applicationContext, langIndex)
        val bump = {
            revisionState.intValue = revisionState.intValue + 1
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            bump()
        } else {
            mainHandler.post(bump)
        }
    }

    /**
     * Resolves the effective locale for an explicit language index; index 0 uses
     * the locale currently supplied by LocalConfiguration (system default).
     */
    @JvmStatic
    fun resolveLocale(langIndex: Int, systemLocale: Locale): Locale {
        return if (langIndex == 0) systemLocale else LocaleUtils.getLocale(langIndex)
    }
}
