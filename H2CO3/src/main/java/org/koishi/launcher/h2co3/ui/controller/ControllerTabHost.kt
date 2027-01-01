package org.koishi.launcher.h2co3.ui.controller

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import org.koishi.launcher.h2co3.controller.ControllerDownloadController
import org.koishi.launcher.h2co3.controller.ControllerDownloadScreen
import org.koishi.launcher.h2co3.controller.ControllerManageScreen
import org.koishi.launcher.h2co3.controller.ControllerRepoController
import org.koishi.launcher.h2co3.controller.ControllerRepoScreen
import org.koishi.launcher.h2co3.controller.ControllerShellScreen
import org.koishi.launcher.h2co3.controller.ControllerUploadController
import org.koishi.launcher.h2co3.controller.ControllerUploadScreen
import org.koishi.launcher.h2co3.navigation.RoutePayloadRegistry
import org.koishi.launcher.h2co3.navigation.rememberRoutePayload
import org.koishi.launcher.h2co3.setting.Controller

@Serializable
sealed interface ControllerTabRoute {
    @Serializable
    data object Manage : ControllerTabRoute

    @Serializable
    data object Repo : ControllerTabRoute

    @Serializable
    data class Download(val payloadKey: String) : ControllerTabRoute

    @Serializable
    data class Upload(val payloadKey: String) : ControllerTabRoute
}

/**
 * Compose controller tab backed by a nested Navigation Compose NavHost:
 * manage root plus repository, download and upload destinations.
 */
class ControllerTabHost(
    private val context: Context
) {
    private val payloadRegistry = RoutePayloadRegistry()
    private var navController: NavHostController? = null
    private var repoController: ControllerRepoController? = null

    private val manageController by lazy {
        createControllerManageController(
            context = context as Activity,
            openRepository = { openRepository() },
            uploadController = { controller -> openUpload(controller) }
        ).also { it.loadIfNeeded() }
    }

    private fun ensureRepoController(): ControllerRepoController {
        return repoController ?: createControllerRepoController(
            context = context,
            manageController = { manageController },
            openDetail = { detailController -> openDownload(detailController) }
        ).also {
            it.search()
            it.observeControllers()
            repoController = it
        }
    }

    private fun openRepository() {
        val nav = navController ?: return
        val currentRoute = nav.currentBackStackEntry?.destination?.route
        if (currentRoute == ControllerTabRoute.Repo::class.qualifiedName) return
        ensureRepoController()
        nav.navigate(ControllerTabRoute.Repo)
    }

    private fun openDownload(detailController: ControllerDownloadController) {
        val key = payloadRegistry.put(detailController)
        navController?.navigate(ControllerTabRoute.Download(key))
    }

    private fun openUpload(controller: Controller) {
        val upload = createControllerUploadController(context, controller)
        val key = payloadRegistry.put(upload)
        navController?.navigate(ControllerTabRoute.Upload(key))
    }

    fun onBackPressed(): Boolean = navController?.popBackStack() ?: false

    fun onDestroy() {
        payloadRegistry.clear()
        navController = null
    }

    @Composable
    fun Content() {
        val nav = rememberNavController()
        DisposableEffect(nav) {
            navController = nav
            onDispose {
                if (navController === nav) {
                    navController = null
                }
            }
        }
        ControllerShellScreen {
            NavHost(
                navController = nav,
                startDestination = ControllerTabRoute.Manage
            ) {
                composable<ControllerTabRoute.Manage> {
                    ControllerManageScreen(controller = manageController)
                }
                composable<ControllerTabRoute.Repo> {
                    ControllerRepoScreen(controller = ensureRepoController())
                }
                composable<ControllerTabRoute.Download> { entry ->
                    val route = entry.toRoute<ControllerTabRoute.Download>()
                    val controller = rememberRoutePayload(
                        payloadRegistry,
                        route.payloadKey,
                        ControllerDownloadController::class.java
                    )
                    if (controller != null) {
                        ControllerDownloadScreen(controller = controller)
                    } else {
                        LaunchedEffect(route.payloadKey) { nav.popBackStack() }
                    }
                }
                composable<ControllerTabRoute.Upload> { entry ->
                    val route = entry.toRoute<ControllerTabRoute.Upload>()
                    val controller = rememberRoutePayload(
                        payloadRegistry,
                        route.payloadKey,
                        ControllerUploadController::class.java
                    )
                    if (controller != null) {
                        ControllerUploadScreen(controller = controller)
                    } else {
                        LaunchedEffect(route.payloadKey) { nav.popBackStack() }
                    }
                }
            }
        }
    }
}