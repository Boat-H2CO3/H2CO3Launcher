package org.koishi.launcher.h2co3.ui.account

import org.koishi.launcher.h2co3.compose.dialog.H2CO3ComposeDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import org.koishi.launcher.h2co3.account.CharacterSelectorController
import org.koishi.launcher.h2co3.account.CharacterSelectorScreen
import org.koishi.launcher.h2co3core.auth.CharacterSelector
import org.koishi.launcher.h2co3core.auth.NoSelectedCharacterException
import org.koishi.launcher.h2co3core.auth.yggdrasil.GameProfile
import org.koishi.launcher.h2co3core.auth.yggdrasil.YggdrasilService
import java.util.concurrent.CountDownLatch

/**
 * Compose character selection dialog used while a multi-character account is
 * being created. The login worker blocks on the latch; the dialog is shown on
 * the main thread and releases the latch after a selection or cancellation.
 */
class CharacterSelectorDialog(
    context: Context
) : H2CO3ComposeDialog(context), CharacterSelector {

    private val handler = Handler(Looper.getMainLooper())
    private val latch = CountDownLatch(1)

    @Volatile
    private var selectedProfile: GameProfile? = null

    @Volatile
    private var cancelled = false

    private lateinit var controller: CharacterSelectorController

    override fun select(service: YggdrasilService, profiles: List<GameProfile>): GameProfile {
        handler.post {
            if (cancelled) {
                latch.countDown()
                return@post
            }
            controller = CharacterSelectorController(
                service = service,
                profiles = profiles,
                onSelect = {
                    selectedProfile = it
                    latch.countDown()
                    dismiss()
                },
                onCancel = {
                    latch.countDown()
                    dismiss()
                }
            )
            setCancelable(false)
            setDialogContent {
                    CharacterSelectorScreen(controller = controller)
            }
            setOnDismissListener { latch.countDown() }
            show()
        }
        try {
            latch.await()
        } catch (e: InterruptedException) {
            cancelled = true
            Thread.currentThread().interrupt()
            throw NoSelectedCharacterException()
        }
        return selectedProfile ?: throw NoSelectedCharacterException()
    }
}
