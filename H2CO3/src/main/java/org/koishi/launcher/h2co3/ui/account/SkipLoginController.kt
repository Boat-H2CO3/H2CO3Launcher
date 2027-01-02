package org.koishi.launcher.h2co3.ui.account

class SkipLoginController(
    private val onRetry: () -> Unit,
    private val onSkip: () -> Unit,
    private val onCancel: () -> Unit
) {
    fun retry() = onRetry()

    fun skip() = onSkip()

    fun cancel() = onCancel()
}
