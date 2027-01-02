package org.koishi.launcher.h2co3.activity

import android.content.res.Configuration
import android.graphics.Rect
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.annotation.Keep
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import org.koishi.launcher.h2co3.compose.H2ComposeTheme
import org.koishi.launcher.h2co3.control.GameMenu
import org.koishi.launcher.h2co3.control.JarExecutorMenu
import org.koishi.launcher.h2co3.control.MenuCallback
import org.koishi.launcher.h2co3.control.MenuType
import org.koishi.launcher.h2co3launcher.sdl.SdlBridge
import org.koishi.launcher.h2co3.setting.GameOption
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge
import org.koishi.launcher.h2co3launcher.keycodes.H2CO3LauncherKeycodes
import org.koishi.launcher.h2co3launcher.keycodes.LwjglGlfwKeycode
import org.koishi.launcher.h2co3.component.BaseActivity
import org.libsdl.app.SDLActivity
import org.lwjgl.glfw.CallbackBridge
import java.util.logging.Level

class JVMActivity : BaseActivity(), TextureView.SurfaceTextureListener {
    companion object {
        private var menuType: MenuType? = null
        private var h2co3LauncherBridge: H2CO3LauncherBridge? = null

        @JvmField
        var isRunning: Boolean = false

        @JvmStatic
        fun setH2CO3LauncherBridge(bridge: H2CO3LauncherBridge, type: MenuType) {
            h2co3LauncherBridge = bridge
            menuType = type
        }
    }

    private var textureView: TextureView? = null
    private var menu: MenuCallback? = null
    private var isTranslated = false
    private var output = 0
    private var sdlWindowFocused = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showMessageListView()

        val type = menuType
        val bridge = h2co3LauncherBridge
        if (type == null || bridge == null) {
            Logging.LOG.log(Level.WARNING, "Failed to get ControllerType or H2CO3LauncherBridge, task canceled.")
            return
        }

        val currentMenu: MenuCallback = if (type == MenuType.GAME) GameMenu() else JarExecutorMenu()
        menu = currentMenu
        currentMenu.setup(this, bridge)
        val createdTextureView = TextureView(this)
        textureView = createdTextureView
        createdTextureView.surfaceTextureListener = this
        if (type == MenuType.GAME) {
            currentMenu.input.initExternalController(createdTextureView)
        }

        setContent {
            JvmComposeRoot(
                textureView = createdTextureView,
                menuLayout = currentMenu.layout
            )
        }

        window.decorView.viewTreeObserver.addOnGlobalLayoutListener {
            val activeMenu = menu
            if (menuType == MenuType.GAME && activeMenu is GameMenu && activeMenu.menuSetting.isDisableSoftKeyAdjust) {
                return@addOnGlobalLayoutListener
            }
            val screenHeight = window.decorView.height
            val rect = Rect()
            window.decorView.getWindowVisibleDisplayFrame(rect)
            val tv = textureView ?: return@addOnGlobalLayoutListener
            if (screenHeight * 2 / 3 > rect.bottom) {
                tv.translationY = (rect.bottom - screenHeight).toFloat()
                isTranslated = true
            } else if (isTranslated) {
                isTranslated = false
                tv.translationY = 0f
            }
        }
    }

    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        val bridge = h2co3LauncherBridge ?: return
        val currentMenu = menu ?: return
        val scaledWidth = if (menuType == MenuType.GAME) {
            ((width + (currentMenu as GameMenu).menuSetting.cursorOffset) * bridge.scaleFactor).toInt()
        } else {
            H2CO3LauncherBridge.DEFAULT_WIDTH
        }
        val scaledHeight = if (menuType == MenuType.GAME) {
            (height * bridge.scaleFactor).toInt()
        } else {
            H2CO3LauncherBridge.DEFAULT_HEIGHT
        }
        CallbackBridge.windowWidth = scaledWidth
        CallbackBridge.windowHeight = scaledHeight
        val surface = Surface(surfaceTexture)
        val layout = textureView?.parent as? ViewGroup
        if (isRunning) {
            bridge.surfaceTexture = surfaceTexture
            bridge.setH2CO3LauncherNativeWindow(surface)
            SdlBridge.prepareSurface(this, surface, layout)
            SdlBridge.syncResolution(scaledWidth, scaledHeight)
            currentMenu.onGraphicOutput()
            return
        }
        isRunning = true
        Logging.LOG.log(Level.INFO, "surface ready, start jvm now!")
        bridge.isSurfaceDestroyed = false
        if (menuType == MenuType.GAME) {
            textureView?.let { currentMenu.input.initExternalController(it) }
            val gameOption = GameOption(bridge.gameDir)
            gameOption.set("fullscreen", "false")
            gameOption.set("overrideWidth", scaledWidth.toString())
            gameOption.set("overrideHeight", scaledHeight.toString())
            gameOption.save()
        }
        surfaceTexture.setDefaultBufferSize(scaledWidth, scaledHeight)
        SdlBridge.prepareSurface(this, surface, layout)
        bridge.execute(surface, currentMenu.callbackBridge)
        bridge.surfaceTexture = surfaceTexture
        bridge.pushEventWindow(scaledWidth, scaledHeight)
    }

    override fun onSurfaceTextureSizeChanged(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        val bridge = h2co3LauncherBridge ?: return
        val currentMenu = menu ?: return
        val scaledWidth = if (menuType == MenuType.GAME) {
            ((width + (currentMenu as GameMenu).menuSetting.cursorOffset) * bridge.scaleFactor).toInt()
        } else {
            H2CO3LauncherBridge.DEFAULT_WIDTH
        }
        val scaledHeight = if (menuType == MenuType.GAME) {
            (height * bridge.scaleFactor).toInt()
        } else {
            H2CO3LauncherBridge.DEFAULT_HEIGHT
        }
        CallbackBridge.windowWidth = scaledWidth
        CallbackBridge.windowHeight = scaledHeight
        surfaceTexture.setDefaultBufferSize(scaledWidth, scaledHeight)
        bridge.pushEventWindow(scaledWidth, scaledHeight)
        SdlBridge.syncResolution(scaledWidth, scaledHeight)
    }

    override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
        SdlBridge.notifySurfaceDestroyed()
        h2co3LauncherBridge?.isSurfaceDestroyed = true
        return true
    }

    override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
        val currentMenu = menu ?: return
        if (output == 1) {
            currentMenu.onGraphicOutput()
            output++
        }
        if (output < 1) {
            output++
        }
    }

    override fun onPause() {
        menu?.onPause()
        setSdlWindowFocus(false)
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 0)
        super.onPause()
    }

    override fun onResume() {
        menu?.onResume()
        setSdlWindowFocus(true)
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_HOVERED, 1)
        super.onResume()
    }

    override fun onStart() {
        super.onStart()
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_VISIBLE, 1)
    }

    override fun onStop() {
        CallbackBridge.nativeSetWindowAttrib(LwjglGlfwKeycode.GLFW_VISIBLE, 0)
        super.onStop()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        var handleEvent = true
        val currentMenu = menu
        if (currentMenu != null && menuType == MenuType.GAME) {
            handleEvent = currentMenu.input.handleKeyEvent(event)
            if (!handleEvent) {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && !(currentMenu as GameMenu).touchCharInput.isEnabled) {
                    if (event.action != KeyEvent.ACTION_UP) {
                        return true
                    }
                    currentMenu.input.sendKeyEvent(H2CO3LauncherKeycodes.KEY_ESC, true)
                    currentMenu.input.sendKeyEvent(H2CO3LauncherKeycodes.KEY_ESC, false)
                    return true
                }
            }
        }
        return handleEvent
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        var handleEvent = true
        val currentMenu = menu
        if (currentMenu != null && menuType == MenuType.GAME) {
            handleEvent = currentMenu.input.handleGenericMotionEvent(event)
        }
        return handleEvent
    }

    override fun onPostResume() {
        super.onPostResume()
        textureView?.let { tv ->
            tv.surfaceTexture?.let { st ->
                tv.post { onSurfaceTextureSizeChanged(st, tv.width, tv.height) }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        textureView?.let { tv ->
            tv.surfaceTexture?.let { st ->
                tv.post { onSurfaceTextureSizeChanged(st, tv.width, tv.height) }
            }
        }
    }

    private fun setSdlWindowFocus(focused: Boolean) {
        if (sdlWindowFocused == focused) {
            return
        }
        sdlWindowFocused = focused
        if (!SdlBridge.getSdlEnabled()) {
            return
        }
        try {
            SDLActivity.nativeFocusChanged(focused)
        } catch (throwable: Throwable) {
            Logging.LOG.log(Level.WARNING, "Failed to forward window focus to SDL", throwable)
        }
    }

    override fun setRequestedOrientation(requestedOrientation: Int) {
        super.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
    }

    @Keep
    fun messageboxShowMessageBox(
        flags: Int,
        title: String?,
        message: String?,
        buttonFlags: IntArray?,
        buttonIds: IntArray?,
        buttonTexts: Array<String>?,
        colors: IntArray?
    ): Int {
        return SDLActivity.messageboxShowMessageBox(
            this, flags, title, message,
            buttonFlags, buttonIds, buttonTexts, colors
        )
    }

    override fun onDestroy() {
        SdlBridge.reset()
        super.onDestroy()
    }
}

@Composable
private fun JvmComposeRoot(textureView: TextureView, menuLayout: android.view.View) {
    H2ComposeTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { textureView },
                modifier = Modifier.fillMaxSize()
            )
            AndroidView(
                factory = {
                    (menuLayout.parent as? ViewGroup)?.removeView(menuLayout)
                    menuLayout.apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}