package org.koishi.launcher.h2co3.activity

import android.content.res.Configuration
import android.graphics.Rect
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.view.InputDevice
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import org.koishi.launcher.h2co3.browser.LocalFileBrowser
import org.koishi.launcher.h2co3.compose.H2CO3ComposeTheme
import org.koishi.launcher.h2co3.control.GameMenu
import org.koishi.launcher.h2co3.control.JarExecutorMenu
import org.koishi.launcher.h2co3.control.MenuCallback
import org.koishi.launcher.h2co3.control.MenuType
import org.koishi.launcher.h2co3.game.sdl.GamepadInputMode
import org.koishi.launcher.h2co3.game.sdl.GamepadModePromptDialog
import org.koishi.launcher.h2co3.game.sdl.SdlSettings
import org.koishi.launcher.h2co3.game.sdl.handleGamepadKeyEvent
import org.koishi.launcher.h2co3.game.sdl.handleGamepadMotionEvent
import org.koishi.launcher.h2co3.game.sdl.isDirectGamepadButton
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
    private var letterbox by mutableStateOf<Letterbox?>(null)
    private var lastLetterboxWidth = 0
    private var lastLetterboxHeight = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 游戏请求唤起输入法时是否自动弹出，跟随启动器设置 sdl_auto_show_ime
        SdlBridge.setSdlImeAutoShowProvider { SdlSettings.sdlAutoShowIme.value }
        showMessageListView()
        LocalFileBrowser.register()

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
                menuLayout = currentMenu.layout,
                letterbox = letterbox
            )
        }
        if (H2CO3LauncherBridge.FORCE_RESOLUTION) {
            applyForceResolutionLayout()
        }
        window.decorView.viewTreeObserver.addOnGlobalLayoutListener {
            if (!H2CO3LauncherBridge.FORCE_RESOLUTION) {
                return@addOnGlobalLayoutListener
            }
            val tv = textureView ?: return@addOnGlobalLayoutListener
            val container = tv.parent as? ViewGroup ?: return@addOnGlobalLayoutListener
            val width = container.width
            val height = container.height
            if (width == 0 || (width == lastLetterboxWidth && height == lastLetterboxHeight)) {
                return@addOnGlobalLayoutListener
            }
            applyForceResolutionLayout()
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

    fun applyForceResolutionLayout() {
        val tv = textureView ?: return
        val container = tv.parent as? ViewGroup
        val decorView = window.decorView
        val screenWidth: Int
        val screenHeight: Int
        if (container != null && container.width > 0 && container.height > 0) {
            screenWidth = container.width
            screenHeight = container.height
        } else if (decorView.width > 0 && decorView.height > 0) {
            screenWidth = decorView.width
            screenHeight = decorView.height
        } else {
            screenWidth = org.koishi.launcher.h2co3.util.AppEnv.getScreenWidth()
            screenHeight = org.koishi.launcher.h2co3.util.AppEnv.getScreenHeight()
        }
        lastLetterboxWidth = screenWidth
        lastLetterboxHeight = screenHeight
        if (H2CO3LauncherBridge.FORCE_RESOLUTION) {
            H2CO3LauncherBridge.FORCE_RESOLUTION_SCALE = screenHeight.toFloat() / H2CO3LauncherBridge.FORCE_RESOLUTION_HEIGHT
            val w = (H2CO3LauncherBridge.FORCE_RESOLUTION_WIDTH * H2CO3LauncherBridge.FORCE_RESOLUTION_SCALE).toInt()
            val h = (H2CO3LauncherBridge.FORCE_RESOLUTION_HEIGHT * H2CO3LauncherBridge.FORCE_RESOLUTION_SCALE).toInt()
            H2CO3LauncherBridge.FORCE_RESOLUTION_START_SIZE = (screenWidth - w) / 2
            letterbox = Letterbox(w, h, H2CO3LauncherBridge.FORCE_RESOLUTION_START_SIZE)
        } else {
            H2CO3LauncherBridge.FORCE_RESOLUTION_SCALE = -1f
            H2CO3LauncherBridge.FORCE_RESOLUTION_START_SIZE = -1
            letterbox = null
        }
    }

    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
        val bridge = h2co3LauncherBridge ?: return
        val currentMenu = menu ?: return
        val scaledWidth = if (menuType == MenuType.GAME) {
            if (H2CO3LauncherBridge.FORCE_RESOLUTION) H2CO3LauncherBridge.FORCE_RESOLUTION_WIDTH
            else ((width + (currentMenu as GameMenu).menuSetting.cursorOffset) * bridge.scaleFactor).toInt()
        } else {
            H2CO3LauncherBridge.DEFAULT_WIDTH
        }
        val scaledHeight = if (menuType == MenuType.GAME) {
            if (H2CO3LauncherBridge.FORCE_RESOLUTION) H2CO3LauncherBridge.FORCE_RESOLUTION_HEIGHT
            else (height * bridge.scaleFactor).toInt()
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
            if (H2CO3LauncherBridge.FORCE_RESOLUTION) H2CO3LauncherBridge.FORCE_RESOLUTION_WIDTH
            else ((width + (currentMenu as GameMenu).menuSetting.cursorOffset) * bridge.scaleFactor).toInt()
        } else {
            H2CO3LauncherBridge.DEFAULT_WIDTH
        }
        val scaledHeight = if (menuType == MenuType.GAME) {
            if (H2CO3LauncherBridge.FORCE_RESOLUTION) H2CO3LauncherBridge.FORCE_RESOLUTION_HEIGHT
            else (height * bridge.scaleFactor).toInt()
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

    private fun isGamepadKeyEvent(event: KeyEvent): Boolean =
        event.isFromSource(InputDevice.SOURCE_GAMEPAD) || event.isFromSource(InputDevice.SOURCE_JOYSTICK)

    private fun isGamepadMotionEvent(event: MotionEvent): Boolean =
        event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.isFromSource(InputDevice.SOURCE_GAMEPAD)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val currentMenu = menu
        if (currentMenu != null && menuType == MenuType.GAME && isGamepadKeyEvent(event)) {
            // 首次手柄输入先弹窗选择输入模式（确认前吞掉手柄输入）
            if (GamepadModePromptDialog.checkAndShow(this)) {
                return true
            }
            if (SdlSettings.gamepadInputMode.value == GamepadInputMode.SDL_DIRECT
                && isDirectGamepadButton(event.keyCode)
                && CallbackBridge.enableGamepadDirectInput()
            ) {
                handleGamepadKeyEvent(event)
                return true
            }
        }
        var handleEvent = true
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
        val currentMenu = menu
        if (currentMenu != null && menuType == MenuType.GAME && isGamepadMotionEvent(event)) {
            // 首次手柄输入先弹窗选择输入模式（确认前吞掉手柄输入）
            if (GamepadModePromptDialog.checkAndShow(this)) {
                return true
            }
            if (SdlSettings.gamepadInputMode.value == GamepadInputMode.SDL_DIRECT
                && CallbackBridge.enableGamepadDirectInput()
            ) {
                handleGamepadMotionEvent(event)
                return true
            }
        }
        var handleEvent = true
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

private data class Letterbox(val width: Int, val height: Int, val startX: Int)

@Composable
private fun JvmComposeRoot(textureView: TextureView, menuLayout: android.view.View, letterbox: Letterbox?) {
    H2CO3ComposeTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { textureView },
                modifier = if (letterbox != null) {
                    Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(Constraints.fixed(letterbox.width, letterbox.height))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.placeRelative(letterbox.startX, 0)
                        }
                    }
                } else {
                    Modifier.fillMaxSize()
                }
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