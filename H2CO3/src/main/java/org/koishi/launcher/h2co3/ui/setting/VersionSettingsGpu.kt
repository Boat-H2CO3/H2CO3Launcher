package org.koishi.launcher.h2co3.ui.setting


import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.GLES20
import org.koishi.launcher.h2co3core.util.Logging
import java.util.logging.Level

/**
 * Local copy of the legacy Adreno GPU probe used by the version settings page
 * to decide whether the "system Vulkan driver" warning should be shown.
 */
internal object VersionSettingsGpu {
    fun isAdrenoGpu(): Boolean {
        val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            Logging.LOG.log(Level.SEVERE, "CheckVendor: Failed to get EGL display")
            return false
        }
        if (!EGL14.eglInitialize(display, null, 0, null, 0)) {
            Logging.LOG.log(Level.SEVERE, "CheckVendor: Failed to initialize EGL")
            return false
        }
        val renderableAttributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE,
            EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, renderableAttributes, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] == 0
        ) {
            EGL14.eglTerminate(display)
            Logging.LOG.log(Level.SEVERE, "CheckVendor: Failed to choose an EGL config")
            return false
        }
        val contextAttributes = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION,
            2,
            EGL14.EGL_NONE
        )
        val context: EGLContext =
            EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttributes, 0)
        if (context == EGL14.EGL_NO_CONTEXT) {
            EGL14.eglTerminate(display)
            Logging.LOG.log(Level.SEVERE, "CheckVendor: Failed to create EGL context")
            return false
        }
        if (!EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)) {
            EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
            Logging.LOG.log(Level.SEVERE, "CheckVendor: Failed to make EGL context current")
            return false
        }
        val vendor = GLES20.glGetString(GLES20.GL_VENDOR)
        val renderer = GLES20.glGetString(GLES20.GL_RENDERER)
        val isAdreno = vendor != null && renderer != null &&
            vendor.equals("Qualcomm", ignoreCase = true) &&
            renderer.lowercase().contains("adreno")

        EGL14.eglMakeCurrent(
            display,
            EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_CONTEXT
        )
        EGL14.eglDestroyContext(display, context)
        EGL14.eglTerminate(display)
        Logging.LOG.log(Level.SEVERE, "CheckVendor: Running on Adreno GPU:$isAdreno")
        return isAdreno
    }
}
