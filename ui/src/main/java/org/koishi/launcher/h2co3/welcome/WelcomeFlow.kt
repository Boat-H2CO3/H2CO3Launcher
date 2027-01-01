package org.koishi.launcher.h2co3.welcome

import android.app.Activity
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.hjq.permissions.Permission
import com.hjq.permissions.XXPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hosts the whole first-launch flow (Welcome -> EULA -> storage permission ->
 * runtime install) as a Compose state machine backed by [WelcomeStep].
 *
 * Permission and runtime checks reuse XXPermissions / RuntimeUtils; the host
 * (SplashActivity) only provides the activity and the "enter main" callback.
 */
@Composable
fun WelcomeFlow(
    activity: Activity,
    onEnterMain: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val prefs = remember(activity) {
        activity.getSharedPreferences("h2co3_setting", Context.MODE_PRIVATE)
    }
    var step by remember { mutableStateOf<WelcomeStep?>(null) }
    var resolving by remember { mutableStateOf(false) }
    var enteredMain by remember { mutableStateOf(false) }

    fun enterMainOnce() {
        if (enteredMain) return
        enteredMain = true
        onEnterMain()
    }

    fun checkRuntimeThenResolve() {
        if (resolving) return
        resolving = true
        scope.launch {
            val allLatest = withContext(Dispatchers.IO) {
                WelcomeRuntime.checkAll().values.all { it }
            }
            resolving = false
            if (allLatest) {
                enterMainOnce()
            } else {
                step = WelcomeStep.Install
            }
        }
    }

    fun checkPermissionAndRuntime() {
        if (XXPermissions.isGranted(activity, Permission.MANAGE_EXTERNAL_STORAGE)) {
            checkRuntimeThenResolve()
        } else {
            step = WelcomeStep.Permission
        }
    }

    LaunchedEffect(Unit) {
        if (prefs.getBoolean("isFirstLaunch", true)) {
            step = WelcomeStep.Welcome
        } else {
            checkPermissionAndRuntime()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        val currentStep = step
        if (currentStep == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "WelcomeStep"
            ) { target ->
                when (target) {
                    WelcomeStep.Welcome -> WelcomeScreen(
                        onNext = { step = WelcomeStep.Eula }
                    )
                    WelcomeStep.Eula -> EulaScreen(
                        busy = resolving,
                        onAgree = {
                            prefs.edit().putBoolean("isFirstLaunch", false).apply()
                            checkPermissionAndRuntime()
                        }
                    )
                    WelcomeStep.Permission -> PermissionScreen(
                        activity = activity,
                        busy = resolving,
                        onGrantedProceed = { checkRuntimeThenResolve() }
                    )
                    WelcomeStep.Install -> InstallScreen(
                        onEnterMain = { enterMainOnce() }
                    )
                }
            }
        }
    }
}
