package org.lwjgl.glfw;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.FloatBuffer;
import java.util.function.Consumer;

import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.keycodes.EfficientAndroidLWJGLKeycode;
import org.koishi.launcher.h2co3launcher.keycodes.LwjglGlfwKeycode;
import org.koishi.launcher.h2co3launcher.keycodes.LwjglKeycodeMap;
import org.koishi.launcher.h2co3launcher.sdl.SdlBridge;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;
import org.libsdl.app.SDLActivity;

import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.view.Choreographer;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import androidx.annotation.Nullable;
import dalvik.annotation.optimization.CriticalNative;

public class CallbackBridge {
    public static final Choreographer sChoreographer = Choreographer.getInstance();
    private static H2CO3LauncherBridge h2co3LauncherBridge = null;
    private static volatile boolean isGrabbing = false;
    private static final Consumer<Boolean> grabListener = grabbing -> {
        H2CO3LauncherBridge bridge = CallbackBridge.h2co3LauncherBridge;
        if (bridge != null) {
            bridge.setCursorMode(grabbing ? H2CO3LauncherBridge.CursorDisabled : H2CO3LauncherBridge.CursorEnabled);
        }
    };
    private static volatile boolean cleanroomActive = false;

    public static void setCleanroomActive(boolean active) {
        cleanroomActive = active;
    }

    public static boolean isCleanroomActive() {
        return cleanroomActive;
    }

    public static final int CLIPBOARD_COPY = 2000;
    public static final int CLIPBOARD_PASTE = 2001;
    public static final int CLIPBOARD_OPEN = 2002;

    public static final int NOTIF_TYPE_SDL = 0;
    public static final int ACTION_INIT_LAUNCHER_INTEGRATION = 0;
    public static final int ACTION_SEND_TEXTBOX_RECT = 1;

    @SuppressWarnings("unused")
    public static boolean notifyLauncher(int type, int... action) {
        if (action == null || action.length == 0) {
            return false;
        }
        if (type == NOTIF_TYPE_SDL && action[0] == ACTION_INIT_LAUNCHER_INTEGRATION) {
            return SdlBridge.onSdlInit();
        }
        return false;
    }

    public static void clearSdlBridgeState() {
        sGamepadDirectInput = false;
        sMouseButtonState = 0;
        deltaX = 0f;
        deltaY = 0f;
    }

    /**
     * 游戏请求 GLFW direct gamepad 输入时启用：向 native 确认能力后允许 DirectGamepad 直写共享缓冲。
     * @return 直通通道是否可用
     */
    public static boolean enableGamepadDirectInput() {
        if (!sGamepadDirectInput) {
            sGamepadDirectInput = nativeEnableGamepadDirectInput();
        }
        return sGamepadDirectInput;
    }

    /** Called from native sdl_hook when the game starts SDL text input. */
    public static void startSdlIme() {
        SDLActivity.startSdlImeFromGame();
    }

    /** Called from native sdl_hook when the game stops SDL text input. */
    public static void stopSdlIme() {
        SDLActivity.stopSdlImeFromGame();
    }

    public static void injectSdlText(String text) {
        if (text != null && !text.isEmpty()) {
            nativeInjectSdlText(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static native void nativeInjectSdlText(byte[] utf8);

    public static volatile int windowWidth, windowHeight;
    public static volatile int physicalWidth, physicalHeight;
    public static float mouseX, mouseY, deltaX, deltaY;
    private static int sMouseButtonState = 0;
    private static final int[] SDL_MOUSE_BUTTONS = {
            MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_TERTIARY,
            MotionEvent.BUTTON_BACK, MotionEvent.BUTTON_FORWARD
    };
    private static final android.view.KeyCharacterMap sKeyCharacterMap =
            android.view.KeyCharacterMap.load(android.view.KeyCharacterMap.VIRTUAL_KEYBOARD);
    public volatile static boolean holdingAlt, holdingCapslock, holdingCtrl,
            holdingNumlock, holdingShift;

    // GLFW direct gamepad 共享缓冲：native 侧 h2co3_gamepad_buttons[15] 与 h2co3_gamepad_axes[6] 的直写视图
    public static final ByteBuffer sGamepadButtonBuffer;
    public static final FloatBuffer sGamepadAxisBuffer;
    public static boolean sGamepadDirectInput = false;

    public static void putMouseEventWithCoords(int button, float x, float y) {
        putMouseEventWithCoords(button, true, x, y);
        sChoreographer.postFrameCallbackDelayed(l -> putMouseEventWithCoords(button, false, x, y), 33);
    }

    public static void putMouseEventWithCoords(int button, boolean isDown, float x, float y /* , int dz, long nanos */) {
        sendCursorPos(x, y);
        sendMouseKeycode(button, CallbackBridge.getCurrentMods(), isDown);
    }

    public static void sendCursorPos(float x, float y) {
        float dx = x - mouseX;
        float dy = y - mouseY;
        mouseX = x;
        mouseY = y;
        deltaX = dx;
        deltaY = dy;
        nativeSendCursorPos(mouseX, mouseY);
        if (!SdlBridge.getSdlEnabled()) return;
        if (isGrabbing()) {
            SDLActivity.onNativeMouse(0, MotionEvent.ACTION_MOVE, dx, dy, true);
        } else {
            SDLActivity.onNativeMouse(0, MotionEvent.ACTION_MOVE, sdlCursorX(), sdlCursorY(), false);
        }
    }

    private static float sdlCursorX() {
        int width = windowWidth;
        return width > 0 ? Math.max(0f, Math.min(width - 1f, mouseX)) : mouseX;
    }

    private static float sdlCursorY() {
        int height = windowHeight;
        return height > 0 ? Math.max(0f, Math.min(height - 1f, mouseY)) : mouseY;
    }

    public static void sendCursorDelta(float x, float y) {
        deltaX = x;
        deltaY = y;
        mouseX += x;
        mouseY += y;
        nativeSendCursorPos(mouseX, mouseY);
        if (!SdlBridge.getSdlEnabled()) return;
        SDLActivity.onNativeMouse(0, MotionEvent.ACTION_MOVE, x, y, true);
    }

    public static void sendKeycode(int keycode, char keychar, int scancode, int modifiers, boolean isDown) {
        // TODO CHECK: This may cause input issue, not receive input!
        if (keycode != 0) {
            int code = LwjglKeycodeMap.convertKeycode(keycode);
            if (code <= 0) {
                return;
            }
            nativeSendKey(code, scancode, isDown ? 1 : 0, modifiers);
            // Cleanroom's lwjglx LWJGL2 layer expects keydown and character events in pairs.
            // Synthesize the character for keys that carry none, only for Cleanroom instances.
            char charToSend = keychar;
            if (isDown && charToSend == '\u0000' && cleanroomActive
                    && code > LwjglGlfwKeycode.KEY_SPACE && code <= LwjglGlfwKeycode.KEY_GRAVE_ACCENT) {
                charToSend = getUnicodeChar(EfficientAndroidLWJGLKeycode.getAndroidKeycode(code), modifiers);
            }
            if (isDown && !Character.isISOControl(charToSend)) {
                nativeSendCharMods(charToSend, modifiers);
                nativeSendChar(charToSend);
            }
            if (SdlBridge.getSdlEnabled()) {
                int androidKeycode = EfficientAndroidLWJGLKeycode.getSdlAndroidKeycode(code);
                if (androidKeycode != KeyEvent.KEYCODE_UNKNOWN) {
                    try {
                        if (isDown) {
                            SDLActivity.onNativeKeyDown(androidKeycode);
                        } else {
                            SDLActivity.onNativeKeyUp(androidKeycode);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } else if (isDown && keychar != '\u0000') {
            nativeSendCharMods(keychar, modifiers);
            nativeSendChar(keychar);
        }
    }

    private static char getUnicodeChar(int androidKeycode, int glfwMods) {
        int meta = 0;
        if ((glfwMods & LwjglGlfwKeycode.GLFW_MOD_SHIFT) != 0) meta |= KeyEvent.META_SHIFT_ON;
        if ((glfwMods & LwjglGlfwKeycode.GLFW_MOD_ALT) != 0) meta |= KeyEvent.META_ALT_ON;
        if ((glfwMods & LwjglGlfwKeycode.GLFW_MOD_CONTROL) != 0) meta |= KeyEvent.META_CTRL_ON;
        int unicode = sKeyCharacterMap.get(androidKeycode, meta);
        return unicode > 0 && unicode < 0x10000 ? (char) unicode : '\u0000';
    }

    public static void sendChar(char keychar, int modifiers) {
        nativeSendCharMods(keychar, modifiers);
        nativeSendChar(keychar);
        if (!SdlBridge.getSdlEnabled()) return;
        try {
            int androidKeycode = EfficientAndroidLWJGLKeycode.getAndroidKeycode(keychar);
            SDLActivity.onNativeKeyDown(androidKeycode);
            SDLActivity.onNativeKeyUp(androidKeycode);
        } catch (Throwable ignored) {
        }
    }

    public static void sendKeyPress(int keyCode, int modifiers, boolean status) {
        sendKeyPress(keyCode, 0, modifiers, status);
    }

    public static void sendKeyPress(int keyCode, int scancode, int modifiers, boolean status) {
        sendKeyPress(keyCode, '\u0000', scancode, modifiers, status);
    }

    public static void sendKeyPress(int keyCode, char keyChar, int scancode, int modifiers, boolean status) {
        CallbackBridge.sendKeycode(keyCode, keyChar, scancode, modifiers, status);
    }

    public static void sendKeyPress(int keyCode) {
        sendKeyPress(keyCode, CallbackBridge.getCurrentMods(), true);
        sendKeyPress(keyCode, CallbackBridge.getCurrentMods(), false);
    }

    public static void sendMouseButton(int button, boolean status) {
        CallbackBridge.sendMouseKeycode(button, CallbackBridge.getCurrentMods(), status);
    }

    public static void sendMouseKeycode(int button, int modifiers, boolean isDown) {
        // if (isGrabbing()) DEBUG_STRING.append("MouseGrabStrace: " + android.util.Log.getStackTraceString(new Throwable()) + "\n");
        nativeSendMouseButton(button, isDown ? 1 : 0, modifiers);
        if (!SdlBridge.getSdlEnabled()) return;
        int aKey = -1;
        switch (button) {
            case LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_LEFT:
                aKey = MotionEvent.BUTTON_PRIMARY;
                break;
            case LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_RIGHT:
                aKey = MotionEvent.BUTTON_SECONDARY;
                break;
            case LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_MIDDLE:
                aKey = MotionEvent.BUTTON_TERTIARY;
                break;
            case LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_5:
                aKey = MotionEvent.BUTTON_BACK;
                break;
            case LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_4:
                aKey = MotionEvent.BUTTON_FORWARD;
                break;
        }
        if (aKey != -1) {
            if (isDown) {
                sMouseButtonState |= aKey;
            } else {
                sMouseButtonState &= ~aKey;
            }
            SDLActivity.onNativeMouse(sMouseButtonState, isDown ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP, sdlCursorX(), sdlCursorY(), false);
        }
    }

    public static void sendMouseKeycode(int keycode) {
        sendMouseKeycode(keycode, CallbackBridge.getCurrentMods(), true);
        sendMouseKeycode(keycode, CallbackBridge.getCurrentMods(), false);
    }

    public static void sendScroll(double xoffset, double yoffset) {
        nativeSendScroll(xoffset, yoffset);
        if (!SdlBridge.getSdlEnabled()) return;
        SDLActivity.onNativeMouse(0, MotionEvent.ACTION_SCROLL, (float) xoffset, (float) yoffset, false);
    }

    public static void sendUpdateWindowSize(int w, int h) {
        windowWidth = w;
        windowHeight = h;
        nativeSendScreenSize(w, h);
    }

    private static void releaseSdlMouseButtons() {
        if (!SdlBridge.getSdlEnabled()) return;
        int state = sMouseButtonState;
        for (int button : SDL_MOUSE_BUTTONS) {
            if ((state & button) == 0) continue;
            state &= ~button;
            SDLActivity.onNativeMouse(state, MotionEvent.ACTION_UP, sdlCursorX(), sdlCursorY(), false);
        }
        sMouseButtonState = 0;
    }

    public static boolean isGrabbing() {
        // Avoid going through the JNI each time.
        return isGrabbing;
    }

    // Called from JRE side
    @SuppressWarnings("unused")
    public static @Nullable String accessAndroidClipboard(int type, String copy) {
        ClipboardManager clipboard = (ClipboardManager) H2CO3LauncherTools.CONTEXT.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return type == CLIPBOARD_PASTE ? "" : null;
        }
        switch (type) {
            case CLIPBOARD_COPY:
                ClipData clip = ClipData.newPlainText("H2CO3Launcher Clipboard", copy != null ? copy : "");
                clipboard.setPrimaryClip(clip);
                return null;

            case CLIPBOARD_PASTE:
                try {
                    ClipData pasted = clipboard.getPrimaryClip();
                    if (pasted == null || pasted.getItemCount() == 0) {
                        return "";
                    }
                    ClipData.Item item = pasted.getItemAt(0);
                    CharSequence text = item != null ? item.getText() : null;
                    return text != null ? text.toString() : "";
                } catch (RuntimeException e) {
                    return "";
                }

            case CLIPBOARD_OPEN:
                H2CO3LauncherBridge.openLink(copy);
                return null;
            default:
                return null;
        }
    }

    public static int getCurrentMods() {
        int currMods = 0;
        if (holdingAlt) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_ALT;
        }
        if (holdingCapslock) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_CAPS_LOCK;
        }
        if (holdingCtrl) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_CONTROL;
        }
        if (holdingNumlock) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_NUM_LOCK;
        }
        if (holdingShift) {
            currMods |= LwjglGlfwKeycode.GLFW_MOD_SHIFT;
        }
        return currMods;
    }

    public static void setModifiers(int keyCode, boolean isDown) {
        switch (keyCode) {
            case LwjglGlfwKeycode.KEY_LEFT_SHIFT:
                CallbackBridge.holdingShift = isDown;
                break;

            case LwjglGlfwKeycode.KEY_LEFT_CONTROL:
                CallbackBridge.holdingCtrl = isDown;
                break;

            case LwjglGlfwKeycode.KEY_LEFT_ALT:
                CallbackBridge.holdingAlt = isDown;
                break;

            case LwjglGlfwKeycode.KEY_CAPS_LOCK:
                CallbackBridge.holdingCapslock = isDown;
                break;

            case LwjglGlfwKeycode.KEY_NUM_LOCK:
                CallbackBridge.holdingNumlock = isDown;
                break;
        }
    }

    public static void setH2CO3LauncherBridge(H2CO3LauncherBridge h2co3LauncherBridge) {
        CallbackBridge.h2co3LauncherBridge = h2co3LauncherBridge;
    }

    //Called from JRE side
    @SuppressWarnings("unused")
    private static void onGrabStateChanged(final boolean grabbing) {
        isGrabbing = grabbing;
        sChoreographer.postFrameCallbackDelayed((time) -> {
            // If the grab re-changed, skip notify process
            if (isGrabbing != grabbing) {
                return;
            }
            synchronized (grabListener) {
                grabListener.accept(isGrabbing);
            }
        }, 16);

    }

    @CriticalNative
    public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);

    @CriticalNative
    private static native boolean nativeSendChar(char codepoint);

    // GLFW: GLFWCharModsCallback deprecated, but is Minecraft still use?
    @CriticalNative
    private static native boolean nativeSendCharMods(char codepoint, int mods);

    @CriticalNative
    private static native void nativeSendKey(int key, int scancode, int action, int mods);

    // private static native void nativeSendCursorEnter(int entered);
    @CriticalNative
    private static native void nativeSendCursorPos(float x, float y);

    @CriticalNative
    private static native void nativeSendMouseButton(int button, int action, int mods);

    @CriticalNative
    private static native void nativeSendScroll(double xoffset, double yoffset);

    @CriticalNative
    private static native void nativeSendScreenSize(int width, int height);

    public static native void nativeSetWindowAttrib(int attrib, int value);
    public static native void setupBridgeWindow(Object surface);

    public static native int getFps();

    public static native boolean nativeEnableGamepadDirectInput();

    private static native ByteBuffer nativeCreateGamepadButtonBuffer();

    private static native ByteBuffer nativeCreateGamepadAxisBuffer();

    static {
        System.loadLibrary("h2co3");
        sGamepadButtonBuffer = nativeCreateGamepadButtonBuffer();
        sGamepadAxisBuffer = nativeCreateGamepadAxisBuffer().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    }
}
