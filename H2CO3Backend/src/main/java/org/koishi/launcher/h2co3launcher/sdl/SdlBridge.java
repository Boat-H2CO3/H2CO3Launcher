package org.koishi.launcher.h2co3launcher.sdl;

import java.lang.ref.WeakReference;
import java.util.function.BooleanSupplier;

import org.libsdl.app.SDL;
import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLSurface;

import android.app.Activity;
import android.util.Log;
import android.view.Surface;
import android.view.ViewGroup;

public final class SdlBridge {

    private static final String TAG = "H2CO3-SDL";

    private static WeakReference<Activity> activityRef;
    private static Surface currentSurface;
    private static volatile boolean sdlEnabled = false;
    private static boolean sdlInitialized = false;
    private static boolean jniReady = false;
    private static volatile BooleanSupplier sdlImeAutoShowProvider;

    private SdlBridge() {
    }

    public static synchronized boolean markSdlInitialized() {
        if (sdlInitialized) {
            return false;
        }
        sdlInitialized = true;
        return true;
    }

    public static synchronized void clearSdlInitialized() {
        sdlInitialized = false;
    }

    public static boolean getSdlEnabled() {
        return sdlEnabled;
    }

    public static void setSdlEnabled(boolean enabled) {
        sdlEnabled = enabled;
    }

    public static synchronized void setupJNI() {
        if (jniReady) {
            return;
        }
        SDL.setupJNI();
        jniReady = true;
    }

    public static boolean onSdlInit() {
        if (!markSdlInitialized()) {
            return true;
        }
        try {
            Log.i(TAG, "loading SDL3 and setting up JNI");
            System.loadLibrary("SDL3");
            setupJNI();
            setSdlEnabled(true);
            SDLSurface surface = SDLActivity.getSDLSurface();
            if (surface != null) {
                surface.surfaceChanged();
                if (org.lwjgl.glfw.CallbackBridge.windowWidth > 0 && org.lwjgl.glfw.CallbackBridge.windowHeight > 0) {
                    surface.nativeResize(org.lwjgl.glfw.CallbackBridge.windowWidth, org.lwjgl.glfw.CallbackBridge.windowHeight);
                }
            }
            Log.i(TAG, "SDL support enabled");
            return true;
        } catch (Throwable t) {
            setSdlEnabled(false);
            clearSdlInitialized();
            Log.e(TAG, "SDL launcher integration is unavailable", t);
            return false;
        }
    }

    public static void prepareSurface(Activity activity, Surface surface, ViewGroup layout) {
        activityRef = new WeakReference<>(activity);
        currentSurface = surface;
        if (SDLActivity.getSDLSurface() == null) {
            SDL.initialize();
            SDL.setContext(activity);
            SDLActivity.externalInitialize(new SDLSurface(activity), layout, surface);
        } else if (surface != null && surface.isValid()) {
            SDLSurface.setNativeSurface(surface);
        }
    }

    public static void syncResolution(int width, int height) {
        if (width <= 0 || height <= 0 || !sdlEnabled) {
            return;
        }
        SDLSurface surface = SDLActivity.getSDLSurface();
        if (surface == null) {
            return;
        }
        surface.surfaceChanged();
        surface.nativeResize(width, height);
    }

    public static void notifySurfaceDestroyed() {
        if (sdlEnabled && SDLActivity.getSDLSurface() != null) {
            SDLActivity.getSDLSurface().surfaceDestroyed();
        }
    }

    public static synchronized void reset() {
        sdlEnabled = false;
        sdlInitialized = false;
        jniReady = false;
        currentSurface = null;
        activityRef = null;
        try {
            if (SDLActivity.getSDLSurface() != null) {
                SDLActivity.getSDLSurface().surfaceDestroyed();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed to tear down SDL surface", t);
        }
        SDLSurface.clearNativeSurface();
        org.lwjgl.glfw.CallbackBridge.clearSdlBridgeState();
    }

    public static boolean getSdlImeAutoShowEnabled() {
        BooleanSupplier provider = sdlImeAutoShowProvider;
        return provider == null || provider.getAsBoolean();
    }

    /** 接入启动器侧设置（SdlSettings.sdlAutoShowIme）；未接入时默认允许自动唤起 */
    public static void setSdlImeAutoShowProvider(BooleanSupplier provider) {
        sdlImeAutoShowProvider = provider;
    }

    public static native boolean setNativeTextInputActive(boolean active);

    public static native boolean isNativeTextInputActive();

    public static native boolean isSdlRenderActive();

    public static native void initializeControllerSubsystems();
}
