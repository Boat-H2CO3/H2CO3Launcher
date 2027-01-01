package org.koishi.launcher.h2co3.account

class TipReLoginController(
    private val onSkip: () -> Unit,
    private val onOk: () -> Unit
) {
    fun skip() = onSkip()

    fun ok() = onOk()
}
