package org.koishi.launcher.h2co3.ui.account

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.activity.H2CO3MainActivity
import org.koishi.launcher.h2co3.setting.Accounts
import org.koishi.launcher.h2co3.navigation.LauncherNavigator
import org.koishi.launcher.h2co3.util.AndroidUtils
import org.koishi.launcher.h2co3core.auth.Account
import org.koishi.launcher.h2co3core.auth.AuthInfo
import org.koishi.launcher.h2co3core.auth.AuthenticationException
import org.koishi.launcher.h2co3core.auth.ClassicAccount
import org.koishi.launcher.h2co3core.auth.CredentialExpiredException
import org.koishi.launcher.h2co3core.auth.OAuthAccount
import org.koishi.launcher.h2co3core.auth.microsoft.MicrosoftAccount
import org.koishi.launcher.h2co3core.auth.offline.OfflineAccount
import org.koishi.launcher.h2co3core.auth.yggdrasil.YggdrasilAccount
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging.LOG
import org.koishi.launcher.h2co3core.util.skin.InvalidSkinException
import org.koishi.launcher.h2co3core.util.skin.NormalizedSkin
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import java.util.function.Consumer
import java.util.logging.Level

/**
 * App-side orchestration for account actions that still need legacy UI pieces
 * (the 3D offline skin dialog and the system file browser).
 */
object AccountActions {

    @JvmStatic
    fun refreshAvatar(account: Account) {
        LauncherNavigator.Default.homeActions?.refreshAvatar(account)
    }

    private fun logIn(context: Context, account: Account): AuthInfo {
        if (account is ClassicAccount) {
            val latch = CountDownLatch(1)
            val res = AtomicReference<AuthInfo?>(null)
            Schedulers.androidUIThread().execute {
                val dialog = ClassicAccountLoginDialog(
                    context,
                    account,
                    Consumer<AuthInfo> { authInfo ->
                        res.set(authInfo)
                        latch.countDown()
                    },
                    Runnable { latch.countDown() }
                )
                dialog.show()
            }
            latch.await()
            return res.get() ?: throw CancellationException()
        } else if (account is OAuthAccount) {
            val latch = CountDownLatch(1)
            val res = AtomicReference<AuthInfo?>(null)
            Schedulers.androidUIThread().execute {
                val dialog = OAuthAccountLoginDialog(
                    context,
                    account,
                    Consumer<AuthInfo> { authInfo ->
                        res.set(authInfo)
                        latch.countDown()
                    },
                    Runnable { latch.countDown() }
                )
                dialog.show()
            }
            latch.await()
            return res.get() ?: throw CancellationException()
        }
        return account.logIn()
    }

    @JvmStatic
    fun refreshAsync(context: Context, account: Account): Task<Void> {
        return Task.runAsync {
            account.clearCache()
            try {
                account.logIn()
            } catch (e: CredentialExpiredException) {
                try {
                    logIn(context, account)
                } catch (e1: CancellationException) {
                    // ignore cancellation
                } catch (e1: Exception) {
                    LOG.log(Level.WARNING, "Failed to refresh $account with password", e1)
                    throw e1
                }
            } catch (e: AuthenticationException) {
                LOG.log(Level.WARNING, "Failed to refresh $account with token", e)
                throw e
            }
        }
    }

    @JvmStatic
    fun uploadSkin(context: Context, account: Account): CompletableFuture<Task<*>?> {
        val completableFuture = CompletableFuture<Task<*>?>()
        if (account is OfflineAccount) {
            OfflineAccountSkinDialog(context, account).show()
            completableFuture.complete(null)
            return completableFuture
        }
        if (account is MicrosoftAccount) {
            AndroidUtils.openLink(context, "https://www.minecraft.net/msaprofile/mygames/editskin")
            completableFuture.complete(null)
            return completableFuture
        }
        if (account !is YggdrasilAccount) {
            completableFuture.complete(null)
            return completableFuture
        }
        val yggdrasilAccount = account
        val builder = FileBrowser.Builder(context)
        builder.setTitle(context.getString(R.string.account_skin_upload))
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.setSuffix(ArrayList(listOf(".png")))
        val latch = CountDownLatch(1)
        Schedulers.androidUIThread().execute {
            builder.setExternalFileImport(false)
            builder.create().browse(
                H2CO3MainActivity.getInstance(),
                { paths ->
                            val selectedFile = paths[0]
                            if (selectedFile.isEmpty()) {
                                completableFuture.complete(null)
                            } else {
                                val uploadTask = refreshAsync(context, yggdrasilAccount)
                                    .thenRunAsync<Exception> {
                                        val skinImg = try {
                                            BitmapFactory.decodeFile(selectedFile)
                                        } catch (e: Exception) {
                                            throw InvalidSkinException("Failed to read skin image", e)
                                        }
                                        if (skinImg == null) {
                                            throw InvalidSkinException("Failed to read skin image")
                                        }
                                        val skin = NormalizedSkin(skinImg)
                                        val model = if (skin.isSlim) "slim" else ""
                                        LOG.info("Uploading skin [$selectedFile], model [$model]")
                                        yggdrasilAccount.uploadSkin(model, File(selectedFile).toPath())
                                    }
                                    .thenComposeAsync(refreshAsync(context, yggdrasilAccount))
                                    .whenComplete(
                                        Schedulers.androidUIThread(),
                                        Task.FinalizedCallback { e ->
                                            if (e != null) {
                                                ComposeAlertDialog.show(
                                                    context = context,
                                                    message = Accounts.localizeErrorMessage(context, e),
                                                    positiveText = context.getString(UiKitR.string.dialog_positive)
                                                )
                                            }
                                        }
                                    )
                                completableFuture.complete(uploadTask)
                            }
                            latch.countDown()
                },
                {
                    completableFuture.complete(null)
                    latch.countDown()
                }
            )
        }
        try {
            latch.await()
        } catch (e: InterruptedException) {
            throw RuntimeException(e)
        }
        return completableFuture
    }
}
