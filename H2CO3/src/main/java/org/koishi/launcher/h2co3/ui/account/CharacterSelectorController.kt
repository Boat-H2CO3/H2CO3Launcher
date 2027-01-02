package org.koishi.launcher.h2co3.ui.account

import org.koishi.launcher.h2co3core.auth.yggdrasil.GameProfile
import org.koishi.launcher.h2co3core.auth.yggdrasil.YggdrasilService

class CharacterSelectorController(
    val service: YggdrasilService,
    val profiles: List<GameProfile>,
    private val onSelect: (GameProfile) -> Unit,
    private val onCancel: () -> Unit
) {
    fun select(profile: GameProfile) = onSelect(profile)

    fun cancel() = onCancel()
}
