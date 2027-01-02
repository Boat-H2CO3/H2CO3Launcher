package org.koishi.launcher.h2co3launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.koishi.launcher.h2co3core.util.platform.Architecture;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.plugins.DriverPlugin;
import org.koishi.launcher.h2co3launcher.plugins.FFmpegPlugin;
import org.koishi.launcher.h2co3launcher.plugins.RendererPlugin;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;

import com.jaredrummler.android.device.DeviceName;
import com.oracle.dalvik.VMLauncher;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.system.Os;
import android.util.ArrayMap;

import static org.koishi.launcher.h2co3core.util.platform.Architecture.ARCH_X86;
import static org.koishi.launcher.h2co3core.util.platform.Architecture.is64BitsDevice;

public class H2CO3Launcher {

    private static int H2CO3_VERSION_CODE = -1;

    private static void log(H2CO3LauncherBridge bridge, String log) {
        bridge.getCallback().onLog(log + "\n");
    }

    private static void printTaskTitle(H2CO3LauncherBridge bridge, String task) {
        log(bridge, "==================== " + task + " ====================");
    }

    private static void logStartInfo(H2CO3LauncherConfig config, H2CO3LauncherBridge bridge, String task) {
        printTaskTitle(bridge, "Start " + task);
        log(bridge, "Device: " + DeviceName.getDeviceName());
        log(bridge, "Architecture: " + Architecture.archAsString(Architecture.getDeviceArchitecture()));
        log(bridge, "CPU: " + getSocName());
        log(bridge, "Android SDK: " + Build.VERSION.SDK_INT);
        log(bridge, "Language: " + Locale.getDefault());

        PackageManager pm = config.getContext().getPackageManager();
        try {
            PackageInfo packageInfo = pm.getPackageInfo(config.getContext().getPackageName(), 0);
            H2CO3_VERSION_CODE = packageInfo.versionCode;
            log(bridge, "H2CO3 Version Code: " + H2CO3_VERSION_CODE);
        } catch (PackageManager.NameNotFoundException e) {
            log(bridge, "H2CO3 Version Code: Can't get current version code, exception = " + e.getMessage());
        }
    }

    private static void logModList(H2CO3LauncherBridge bridge) {
        printTaskTitle(bridge, "Mods");
        log(bridge, bridge.getModSummary());
        bridge.setModSummary(null);
    }

    private static Map<String, String> readJREReleaseProperties(String javaPath) throws IOException {
        Map<String, String> jreReleaseMap = new ArrayMap<>();
        try (BufferedReader jreReleaseReader = new BufferedReader(new FileReader(javaPath + "/release"))) {
            String currLine;
            while ((currLine = jreReleaseReader.readLine()) != null) {
                int separator = currLine.indexOf('=');
                if (separator > 0) {
                    jreReleaseMap.put(currLine.substring(0, separator), currLine.substring(separator + 1).replace("\"", ""));
                }
            }
        }
        return jreReleaseMap;
    }

    public static String getJreLibDir(String javaPath) throws IOException {
        String jreArchitecture = readJREReleaseProperties(javaPath).get("OS_ARCH");
        if (jreArchitecture == null) {
            throw new IOException("Unsupported architecture!");
        }
        if (Architecture.archAsInt(jreArchitecture) == ARCH_X86) {
            jreArchitecture = "i386/i486/i586";
        }
        String jreLibDir = "/lib";
        for (String arch : jreArchitecture.split("/")) {
            File file = new File(javaPath, "lib/" + arch);
            if (file.exists() && file.isDirectory()) {
                jreLibDir = "/lib/" + arch;
            }
        }
        return jreLibDir;
    }

    private static String getJvmLibDir(String javaPath, String jreLibDir) {
        File jvmFile = new File(javaPath + jreLibDir + "/server/libjvm.so");
        return jvmFile.exists() ? "/server" : "/client";
    }

    private static String getCompatLwjglNativesDir(H2CO3LauncherConfig config) {
        if (!config.isCompatLwjgl()) {
            return null;
        }
        String abi = Architecture.archAsStringAndroid(Architecture.getDeviceArchitecture());
        File dir = new File(H2CO3LauncherTools.LWJGL_DIR + "-h2co3/3.4.1/natives", abi);
        return dir.isDirectory() ? dir.getAbsolutePath() : null;
    }

    private static String joinLibraryPaths(String... paths) {
        StringBuilder builder = new StringBuilder();
        for (String path : paths) {
            if (path == null || path.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(':');
            }
            builder.append(path);
        }
        return builder.toString();
    }

    private static String getLibraryPath(Context context, String javaPath, String pluginLibPath, String lwjglNativeDir) throws IOException {
        String nativeDir = context.getApplicationInfo().nativeLibraryDir;
        String libDirName = is64BitsDevice() ? "lib64" : "lib";
        String jreLibDir = getJreLibDir(javaPath);
        String jvmLibDir = getJvmLibDir(javaPath, jreLibDir);
        String javaLibraries = javaPath + jreLibDir;
        return joinLibraryPaths(
                javaLibraries,
                javaLibraries + "/jli",
                javaLibraries + jvmLibDir,
                "/system/" + libDirName,
                "/vendor/" + libDirName,
                "/vendor/" + libDirName + "/hw",
                H2CO3LauncherTools.RUNTIME_DIR + "/jna",
                pluginLibPath,
                lwjglNativeDir,
                nativeDir);
    }

    private static String getLibraryPath(Context context, String pluginLibPath, String lwjglNativeDir) {
        String nativeDir = context.getApplicationInfo().nativeLibraryDir;
        String libDirName = is64BitsDevice() ? "lib64" : "lib";
        return joinLibraryPaths(
                "/system/" + libDirName,
                "/vendor/" + libDirName,
                "/vendor/" + libDirName + "/hw",
                pluginLibPath,
                lwjglNativeDir,
                nativeDir);
    }

    private static String[] rebaseArgs(H2CO3LauncherConfig config) throws IOException {
        H2CO3LauncherConfig.RendererOverride override = config.getRendererOverride();
        String pluginLibPath = override != null
                ? (override.getPath() == null || override.getPath().isEmpty() ? null : override.getPath())
                : (config.getRenderer() == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM
                ? RendererPlugin.getSelected().getPath() : null);
        String libraryPath = getLibraryPath(config.getContext(), config.getJavaPath(), pluginLibPath, getCompatLwjglNativesDir(config));
        String glLibName = override != null ? override.getGLPath()
                : (config.getRenderer() == null ? null
                : (config.getRenderer() == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM
                ? RendererPlugin.getSelected().getPath() + "/" + RendererPlugin.getSelected().getGlName()
                : config.getRenderer().getGlLibName()));
        ArrayList<String> argList = new ArrayList<>(Arrays.asList(config.getArgs()));
        argList.add(0, config.getJavaPath() + "/bin/java");
        String[] args = new String[argList.size()];
        for (int i = 0; i < argList.size(); i++) {
            String a = argList.get(i);
            if (a.contains("-Djava.library.path")) {
                // 26.x version JSON templates append subdirectories such as ${natives_directory}/java.
                a = "-Djava.library.path=${natives_directory}";
            }
            a = a.replace("${natives_directory}", libraryPath);
            if (glLibName != null) {
                a = a.replace("${gl_lib_name}", glLibName);
            }
            args[i] = a;
        }
        return args;
    }

    private static boolean hasLwjgl3ify(File gameDir) {
        return new File(gameDir, "config/lwjgl3ify.cfg").isFile();
    }

    private static void addCommonEnv(H2CO3LauncherConfig config, HashMap<String, String> envMap) {
        if (H2CO3_VERSION_CODE != -1) {
            envMap.put("H2CO3_VERSION_CODE", H2CO3_VERSION_CODE + "");
        }
        envMap.put("HOME", config.getLogDir());
        envMap.put("JAVA_HOME", config.getJavaPath());
        envMap.put("H2CO3LAUNCHER_NATIVEDIR", config.getContext().getApplicationInfo().nativeLibraryDir);
        envMap.put("POJAV_NATIVEDIR", config.getContext().getApplicationInfo().nativeLibraryDir);
        envMap.put("DRIVER_PATH", DriverPlugin.getSelected().getPath());
        envMap.put("DRIVER_LIB", DriverPlugin.getSelected().getLib());
        envMap.put("DRIVER_GPU", DriverPlugin.getSelected().getGpu());
        envMap.put("TMPDIR", config.getContext().getCacheDir().getAbsolutePath());
        envMap.put("PATH", config.getJavaPath() + "/bin:" + Os.getenv("PATH"));
        envMap.put("LD_LIBRARY_PATH", getLibraryPath(config.getContext(), config.getRenderer() == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM ? RendererPlugin.getSelected().getPath() : null, getCompatLwjglNativesDir(config)));
        envMap.put("FORCE_VSYNC", "false");
        envMap.put("ALSOFT_DRIVERS", "opensl");
        File gameDir = new File(config.getWorkingDir());
        if (hasLwjgl3ify(gameDir)) {
            File xdgDataHome = new File(gameDir, ".local/share");
            if (!xdgDataHome.isDirectory()) {
                xdgDataHome.mkdirs();
            }
            envMap.put("XDG_DATA_HOME", xdgDataHome.getAbsolutePath());
        }
        envMap.put("MOD_ANDROID_RUNTIME", config.getContext().getDir("runtime_mod", 0).getAbsolutePath());
        FFmpegPlugin.discover(config.getContext());
        if (FFmpegPlugin.isAvailable) {
            envMap.put("PATH", FFmpegPlugin.libraryPath + ":" + envMap.get("PATH"));
            envMap.put("LD_LIBRARY_PATH", FFmpegPlugin.libraryPath + ":" + envMap.get("LD_LIBRARY_PATH"));
        }
        if (config.isUseVkDriverSystem()) {
            envMap.put("VULKAN_DRIVER_SYSTEM", "1");
        }
        if (config.isUseVulkanShim()) {
            envMap.put("VKSHIM_ENABLE", "1");
        }
        if (config.isBigCore()) {
            envMap.put("POJAV_BIG_CORE_AFFINITY", "1");
        }
        // 供 flite 等原生桥在游戏 JVM 内 attach 回安卓运行时（对应 FCL 的 DALVIK_JAVAVM / DALVIK_APPLICATION）。
        long javaVmPtr = H2CO3LauncherBridge.getJavaVMPointer();
        if (javaVmPtr != -1L) {
            envMap.put("DALVIK_JAVAVM", String.valueOf(javaVmPtr));
            String applicationPtr = H2CO3LauncherBridge.jObjectToString(config.getContext().getApplicationContext());
            if (applicationPtr != null) {
                envMap.put("DALVIK_APPLICATION", applicationPtr);
            }
        }
    }

    private static void addModLoaderEnv(H2CO3LauncherConfig config, HashMap<String, String> envMap) {
        if (config.getInstalledModLoaders() == null)
            return;

        if (config.getInstalledModLoaders().isInstallForge()) {
            envMap.put("INST_FORGE", "1");
        }
        if (config.getInstalledModLoaders().isInstallCleanroom()) {
            envMap.put("INST_CLEANROOM", "1");
        }
        if (config.getInstalledModLoaders().isInstallNeoForge()) {
            envMap.put("INST_NEOFORGE", "1");
        }
        if (config.getInstalledModLoaders().isInstallLiteLoader()) {
            envMap.put("INST_LITELOADER", "1");
        }
        if (config.getInstalledModLoaders().isInstallFabric()) {
            envMap.put("INST_FABRIC", "1");
        }
        if (config.getInstalledModLoaders().isInstallOptiFine()) {
            envMap.put("INST_OPTIFINE", "1");
        }
        if (config.getInstalledModLoaders().isInstallQuilt()) {
            envMap.put("INST_QUILT", "1");
        }
    }

    private static void addRendererEnv(H2CO3LauncherConfig config, HashMap<String, String> envMap) {
        H2CO3LauncherConfig.RendererOverride override = config.getRendererOverride();
        if (override != null) {
            addRendererEnvOverride(config, override, envMap);
            return;
        }
        H2CO3LauncherConfig.Renderer renderer = config.getRenderer() == null ? H2CO3LauncherConfig.Renderer.RENDERER_GL4ES : config.getRenderer();
        if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM) {
            String eglName = RendererPlugin.getSelected().getEglName();
            if (eglName.startsWith("/")) {
                eglName = RendererPlugin.getSelected().getPath() + "/" + eglName;
            }
            envMap.put("LIBGL_STRING", RendererPlugin.getSelected().getName());
            envMap.put("LIBGL_NAME", RendererPlugin.getSelected().getGlName());
            envMap.put("LIBEGL_NAME", eglName);
            envMap.put("POJAVEXEC_EGL", eglName);
            // Standard engine reads the H2CO3 variables, LWJGL 3.4 compatibility engine reads the compatibility ones.
            applyRendererEnvList(RendererPlugin.getSelected().getH2co3Env(), envMap);
            applyRendererEnvList(RendererPlugin.getSelected().getCompatEnv(), envMap);
            return;
        }
        envMap.put("LIBGL_STRING", renderer.toString());
        envMap.put("LIBGL_NAME", renderer.getGlLibName());
        envMap.put("LIBEGL_NAME", renderer.getEglLibName());
        envMap.put("LIBGL_BACKEND_ANGLE", "0");
        if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_GL4ES || renderer == H2CO3LauncherConfig.Renderer.RENDERER_VGPU) {
            envMap.put("LIBGL_ES", "2");
            envMap.put("LIBGL_MIPMAP", "3");
            envMap.put("LIBGL_NORMALIZE", "1");
            envMap.put("LIBGL_NOINTOVLHACK", "1");
            envMap.put("LIBGL_NOERROR", "1");
            envMap.put("POJAV_RENDERER", renderer == H2CO3LauncherConfig.Renderer.RENDERER_GL4ES ? "opengles2" : "opengles2_vgpu");
        } else if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_GL4ESPLUS) {
            envMap.put("LIBGL_ES", "3");
            envMap.put("LIBGL_MIPMAP", "3");
            envMap.put("LIBGL_NORMALIZE", "1");
            envMap.put("LIBGL_NOINTOVLHACK", "1");
            envMap.put("LIBGL_SHADERCONVERTER", "1");
            envMap.put("LIBGL_GL", "21");
            envMap.put("LIBGL_USEVBO", "1");
            envMap.put("POJAV_RENDERER", "opengles3");
            envMap.put("POJAVEXEC_EGL", renderer.getEglLibName());
        } else if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_MOBILEGLUES) {
            envMap.put("LIBGL_ES", "3");
            envMap.put("LIBGL_EGL", "libmobileglues.so");
            envMap.put("POJAV_RENDERER", "opengles3_mobileglues");
            envMap.put("POJAVEXEC_EGL", "libmobileglues.so");
            String mgLib = new File(config.getContext().getApplicationInfo().nativeLibraryDir, "libmobileglues.so").getAbsolutePath();
            envMap.put("SDL_OPENGL_LIBRARY", mgLib);
            envMap.put("SDL_EGL_LIBRARY", mgLib);
            File mgDir = new File(config.getContext().getFilesDir(), "mobileglues");
            org.koishi.launcher.h2co3launcher.utils.MobileGluesConfig.writeDefaults(mgDir);
            envMap.put("MG_DIR_PATH", mgDir.getAbsolutePath());
            envMap.put("MG_COUNT_LAUNCH", "1");
        } else {
            envMap.put("MESA_GLSL_CACHE_DIR", config.getContext().getCacheDir().getAbsolutePath());
            envMap.put("MESA_GL_VERSION_OVERRIDE", renderer == H2CO3LauncherConfig.Renderer.RENDERER_VIRGL ? "4.3" : "4.6");
            envMap.put("MESA_GLSL_VERSION_OVERRIDE", renderer == H2CO3LauncherConfig.Renderer.RENDERER_VIRGL ? "430" : "460");
            envMap.put("force_glsl_extensions_warn", "true");
            envMap.put("allow_higher_compat_version", "true");
            envMap.put("allow_glsl_extension_directive_midshader", "true");
            envMap.put("MESA_LOADER_DRIVER_OVERRIDE", "zink");
            envMap.put("VTEST_SOCKET_NAME", new File(config.getContext().getCacheDir().getAbsolutePath(), ".virgl_test").getAbsolutePath());
            if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_VIRGL) {
                envMap.put("GALLIUM_DRIVER", "virpipe");
                envMap.put("POJAV_RENDERER", "gallium_virgl");
                envMap.put("OSMESA_NO_FLUSH_FRONTBUFFER", "1");
            } else if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_ZINK) {
                envMap.put("GALLIUM_DRIVER", "zink");
                envMap.put("POJAV_RENDERER", "vulkan_zink");
            } else if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_FREEDRENO) {
                envMap.put("GALLIUM_DRIVER", "freedreno");
                envMap.put("MESA_LOADER_DRIVER_OVERRIDE", "kgsl");
                envMap.put("POJAV_RENDERER", "gallium_freedreno");
            }
        }
    }

    private static void addRendererEnvOverride(H2CO3LauncherConfig config, H2CO3LauncherConfig.RendererOverride override, HashMap<String, String> envMap) {
        String nativeDir = config.getContext().getApplicationInfo().nativeLibraryDir;
        String path = override.getPath() == null ? "" : override.getPath();
        String id = override.getId();
        String rendererLibDir = path.isEmpty() ? nativeDir : path;
        envMap.put("LIBGL_STRING", override.getName());
        envMap.put("LIBGL_NAME", override.getGlName());
        envMap.put("LIBEGL_NAME", override.getEglName());
        envMap.put("LIBGL_BACKEND_ANGLE", "0");
        if (!path.isEmpty()) {
            if (override.getPojavRendererId() != null && !override.getPojavRendererId().isEmpty()) {
                envMap.put("POJAV_RENDERER", override.getPojavRendererId());
            }
            String eglName = override.getEglName();
            if (eglName.startsWith("/")) {
                eglName = path + eglName;
            }
            envMap.put("LIBEGL_NAME", eglName);
            envMap.put("POJAVEXEC_EGL", eglName);
            applyRendererEnvList(override.getPojavEnv(), envMap, path);
            applyRendererEnvList(override.getBoatEnv(), envMap, path);
            if (!envMap.containsKey("MESA_GLSL_CACHE_DIR")) {
                envMap.put("MESA_GLSL_CACHE_DIR", config.getContext().getCacheDir().getAbsolutePath());
            }
            if ("gallium_virgl".equals(envMap.get("POJAV_RENDERER")) && !envMap.containsKey("VTEST_SOCKET_NAME")) {
                envMap.put("VTEST_SOCKET_NAME", new File(config.getContext().getCacheDir(), ".virgl_test").getAbsolutePath());
            }
            File vts = new File(rendererLibDir, "libvirgl_test_server.so");
            if (vts.isFile()) {
                envMap.put("VIRGL_TEST_SERVER", vts.getAbsolutePath());
            }
        } else if (H2CO3LauncherConfig.RENDERER_ID_GL4ES.equals(id) || H2CO3LauncherConfig.RENDERER_ID_VGPU.equals(id)) {
            envMap.put("LIBGL_ES", "2");
            envMap.put("LIBGL_MIPMAP", "3");
            envMap.put("LIBGL_NORMALIZE", "1");
            envMap.put("LIBGL_NOINTOVLHACK", "1");
            envMap.put("LIBGL_NOERROR", "1");
            envMap.put("POJAV_RENDERER", H2CO3LauncherConfig.RENDERER_ID_GL4ES.equals(id) ? "opengles2" : "opengles2_vgpu");
        } else if (H2CO3LauncherConfig.RENDERER_ID_NGGL4ES.equals(id)) {
            envMap.put("LIBGL_USE_MC_COLOR", "1");
            envMap.put("DLOPEN", "libspirv-cross-c-shared.so");
            envMap.put("LIBGL_GL", "31");
            envMap.put("LIBGL_ES", "3");
            envMap.put("LIBGL_NORMALIZE", "1");
            envMap.put("LIBGL_NOINTOVLHACK", "1");
            envMap.put("LIBGL_NOERROR", "1");
            envMap.put("POJAV_RENDERER", "opengles3");
            envMap.put("POJAVEXEC_EGL", "libEGL.so");
        } else if (H2CO3LauncherConfig.RENDERER_ID_GL4ESPLUS.equals(id)) {
            envMap.put("LIBGL_ES", "3");
            envMap.put("LIBGL_MIPMAP", "3");
            envMap.put("LIBGL_NORMALIZE", "1");
            envMap.put("LIBGL_NOINTOVLHACK", "1");
            envMap.put("LIBGL_SHADERCONVERTER", "1");
            envMap.put("LIBGL_GL", "21");
            envMap.put("LIBGL_USEVBO", "1");
            envMap.put("POJAV_RENDERER", "opengles3");
            envMap.put("POJAVEXEC_EGL", override.getEglName());
        } else if (H2CO3LauncherConfig.RENDERER_ID_ZINK.equals(id)) {
            envMap.put("MESA_GLSL_CACHE_DIR", config.getContext().getCacheDir().getAbsolutePath());
            envMap.put("MESA_GL_VERSION_OVERRIDE", "4.6");
            envMap.put("MESA_GLSL_VERSION_OVERRIDE", "460");
            envMap.put("force_glsl_extensions_warn", "true");
            envMap.put("allow_higher_compat_version", "true");
            envMap.put("allow_glsl_extension_directive_midshader", "true");
            envMap.put("POJAV_RENDERER", "opengles3_desktopgl_zink_kopper");
            envMap.put("LIBGL_ES", "3");
            envMap.put("POJAVEXEC_EGL", override.getEglName());
        } else if (H2CO3LauncherConfig.RENDERER_ID_MOBILEGLUES.equals(id)) {
            envMap.put("POJAV_RENDERER", "opengles3_mobileglues");
            envMap.put("LIBGL_ES", "3");
            envMap.put("LIBGL_EGL", "libmobileglues.so");
            envMap.put("POJAVEXEC_EGL", "libmobileglues.so");
            File mgDir = new File(config.getContext().getFilesDir(), "mobileglues");
            org.koishi.launcher.h2co3launcher.utils.MobileGluesConfig.writeDefaults(mgDir);
            envMap.put("MG_DIR_PATH", mgDir.getAbsolutePath());
            envMap.put("MG_COUNT_LAUNCH", "1");
        } else if (H2CO3LauncherConfig.RENDERER_ID_VIRGL.equals(id)) {
            envMap.put("MESA_GLSL_CACHE_DIR", config.getContext().getCacheDir().getAbsolutePath());
            envMap.put("MESA_GL_VERSION_OVERRIDE", "4.3");
            envMap.put("MESA_GLSL_VERSION_OVERRIDE", "430");
            envMap.put("force_glsl_extensions_warn", "true");
            envMap.put("allow_higher_compat_version", "true");
            envMap.put("allow_glsl_extension_directive_midshader", "true");
            envMap.put("MESA_LOADER_DRIVER_OVERRIDE", "zink");
            envMap.put("VTEST_SOCKET_NAME", new File(config.getContext().getCacheDir(), ".virgl_test").getAbsolutePath());
            envMap.put("GALLIUM_DRIVER", "virpipe");
            envMap.put("POJAV_RENDERER", "gallium_virgl");
            envMap.put("OSMESA_NO_FLUSH_FRONTBUFFER", "1");
        } else if (H2CO3LauncherConfig.RENDERER_ID_FREEDRENO.equals(id)) {
            envMap.put("MESA_GLSL_CACHE_DIR", config.getContext().getCacheDir().getAbsolutePath());
            envMap.put("MESA_GL_VERSION_OVERRIDE", "4.6");
            envMap.put("MESA_GLSL_VERSION_OVERRIDE", "460");
            envMap.put("force_glsl_extensions_warn", "true");
            envMap.put("allow_higher_compat_version", "true");
            envMap.put("allow_glsl_extension_directive_midshader", "true");
            envMap.put("MESA_LOADER_DRIVER_OVERRIDE", "kgsl");
            envMap.put("VTEST_SOCKET_NAME", new File(config.getContext().getCacheDir(), ".virgl_test").getAbsolutePath());
            envMap.put("GALLIUM_DRIVER", "freedreno");
            envMap.put("POJAV_RENDERER", "gallium_freedreno");
        } else {
            envMap.put("POJAVEXEC_EGL", override.getEglName());
            applyRendererEnvList(override.getPojavEnv(), envMap, path);
            applyRendererEnvList(override.getBoatEnv(), envMap, path);
        }
        if ("1".equals(envMap.get("SFPEW_LAYER"))) {
            String sfpewEgl = envMap.get("POJAVEXEC_EGL");
            if (sfpewEgl != null) {
                envMap.put("SFPEW_EGL", sfpewEgl);
            }
        }
        String egl = "1".equals(envMap.get("SFPEW_LAYER")) ? nativeDir + "/libSimpleFPEWrapper.so" : envMap.get("POJAVEXEC_EGL");
        if (egl != null && !egl.startsWith("/")) {
            File candidate = new File(rendererLibDir, egl);
            egl = candidate.isFile() ? candidate.getAbsolutePath() : null;
        }
        if (egl != null) {
            envMap.put("SDL_EGL_LIBRARY", egl);
        }
        String gl;
        if ("1".equals(envMap.get("SFPEW_LAYER"))) {
            gl = nativeDir + "/libSimpleFPEWrapper.so";
        } else {
            gl = override.getGlName();
            if (!gl.isEmpty()) {
                gl = gl.startsWith("/") ? (path.isEmpty() ? gl : path + gl) : rendererLibDir + "/" + gl;
            }
        }
        if (!gl.isEmpty() && new File(gl).isFile()) {
            envMap.put("SDL_OPENGL_LIBRARY", gl);
        }
    }

    private static void applyRendererEnvList(List<String> envList, HashMap<String, String> envMap) {
        applyRendererEnvList(envList, envMap, RendererPlugin.getSelected().getPath());
    }

    private static void applyRendererEnvList(List<String> envList, HashMap<String, String> envMap, String pluginPath) {
        if (envList == null) {
            return;
        }
        envList.forEach(env -> {
            String[] split = env.split("=", 2);
            if (split[0].equals("DLOPEN") || split.length < 2) {
                return;
            }
            if (split[0].equals("LIB_MESA_NAME") || split[0].equals("MESA_LIBRARY")) {
                envMap.put(split[0], pluginPath + "/" + split[1]);
            } else {
                envMap.put(split[0], split[1]);
            }
        });
    }

    private static void setEnv(H2CO3LauncherConfig config, H2CO3LauncherBridge bridge, boolean render) {
        HashMap<String, String> envMap = new HashMap<>();
        addCommonEnv(config, envMap);
        if (render) {
            addRendererEnv(config, envMap);
        }
        printTaskTitle(bridge, "Env Map");
        for (String key : envMap.keySet()) {
            log(bridge, "Env: " + key + "=" + envMap.get(key));
            bridge.setenv(key, envMap.get(key));
        }
    }

    private static void setUpJavaRuntime(H2CO3LauncherConfig config, H2CO3LauncherBridge bridge) throws IOException {
        String jreRelativeLibDir = getJreLibDir(config.getJavaPath());
        String jreLibDir = config.getJavaPath() + jreRelativeLibDir;
        String jliLibDir = new File(jreLibDir + "/jli/libjli.so").exists() ? jreLibDir + "/jli" : jreLibDir;
        String jvmLibDir = jreLibDir + getJvmLibDir(config.getJavaPath(), jreRelativeLibDir);
        // dlopen jre
        bridge.dlopen(jliLibDir + "/libjli.so");
        bridge.dlopen(jvmLibDir + "/libjvm.so");
        bridge.dlopen(jreLibDir + "/libfreetype.so");
        bridge.dlopen(jreLibDir + "/libverify.so");
        bridge.dlopen(jreLibDir + "/libjava.so");
        bridge.dlopen(jreLibDir + "/libnet.so");
        bridge.dlopen(jreLibDir + "/libnio.so");
        bridge.dlopen(jreLibDir + "/libawt.so");
        bridge.dlopen(jreLibDir + "/libawt_headless.so");
        bridge.dlopen(jreLibDir + "/libfontmanager.so");
        bridge.dlopen(jreLibDir + "/libtinyiconv.so");
        bridge.dlopen(jreLibDir + "/libinstrument.so");
        for (File file : locateLibs(new File(config.getJavaPath()))) {
            bridge.dlopen(file.getAbsolutePath());
        }
    }

    public static ArrayList<File> locateLibs(File path) {
        ArrayList<File> returnValue = new ArrayList<>();
        File[] list = path.listFiles();
        if (list != null) {
            for (File f : list) {
                if (f.isFile() && f.getName().endsWith(".so")) {
                    returnValue.add(f);
                } else if (f.isDirectory()) {
                    returnValue.addAll(locateLibs(f));
                }
            }
        }
        return returnValue;
    }

    private static void setupGraphicAndSoundEngine(H2CO3LauncherConfig config, H2CO3LauncherBridge bridge) {
        String nativeDir = config.getContext().getApplicationInfo().nativeLibraryDir;
        H2CO3LauncherConfig.Renderer renderer = config.getRenderer() == null
                ? H2CO3LauncherConfig.Renderer.RENDERER_GL4ES : config.getRenderer();

        // OSHI 7.7 FFM looks up utmp symbols that bionic does not provide; expose the stub library globally.
        bridge.dlopen(nativeDir + "/libosshim.so");
        bridge.dlopen(nativeDir + "/libopenal.so");
        H2CO3LauncherConfig.RendererOverride override = config.getRendererOverride();
        if (override != null) {
            String path = override.getPath() == null ? "" : override.getPath();
            if (!path.isEmpty()) {
                for (List<String> envList : Arrays.asList(override.getPojavEnv(), override.getBoatEnv())) {
                    if (envList == null) {
                        continue;
                    }
                    envList.forEach(env -> {
                        String[] split = env.split("=", 2);
                        if (split[0].equals("DLOPEN") && split.length > 1) {
                            for (String lib : split[1].split(",")) {
                                bridge.dlopen(path + "/" + lib);
                            }
                        }
                    });
                }
                bridge.dlopen(override.getGLPath());
            } else {
                if (H2CO3LauncherConfig.RENDERER_ID_NGGL4ES.equals(override.getId())) {
                    bridge.dlopen(nativeDir + "/libspirv-cross-c-shared.so");
                }
                bridge.dlopen(nativeDir + "/" + override.getGlName());
            }
        } else if (renderer == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM) {
            for (List<String> envList : Arrays.asList(RendererPlugin.getSelected().getH2co3Env(), RendererPlugin.getSelected().getCompatEnv())) {
                if (envList == null) {
                    continue;
                }
                envList.forEach(env -> {
                    String[] split = env.split("=", 2);
                    if (split[0].equals("DLOPEN") && split.length > 1) {
                        String[] libs = split[1].split(",");
                        for (String lib : libs) {
                            bridge.dlopen(RendererPlugin.getSelected().getPath() + "/" + lib);
                        }
                    }
                });
            }
            bridge.dlopen(RendererPlugin.getSelected().getPath() + "/" + RendererPlugin.getSelected().getGlName());
        } else {
            bridge.dlopen(nativeDir + "/" + renderer.getGlLibName());
        }
        // flite 系列 shim 把游戏 text-to-speech 桥接到安卓系统 TTS，供游戏经 JNA 按名加载。
        bridge.dlopen(nativeDir + "/libflite_cmu_us_kal16.so");
        bridge.dlopen(nativeDir + "/libflite.so");
        bridge.dlopen(nativeDir + "/libfliteWrapper.so");
    }

    private static void launch(H2CO3LauncherConfig config, H2CO3LauncherBridge bridge, String task) throws IOException {
        printTaskTitle(bridge, task + " Arguments");
        String[] args = rebaseArgs(config);
        boolean javaArgs = true;
        int mainClass = 0;
        boolean isToken = false;
        for (String arg : args) {
            if (javaArgs)
                javaArgs = !arg.equals("h2co3.Wrapper");
            String title = task.equals("Minecraft") ? javaArgs ? "Java" : task : task;
            String prefix = title + " argument: ";
            if (task.equals("Minecraft") && !javaArgs && mainClass < 2) {
                mainClass++;
                prefix = "MainClass: ";
            }
            if (isToken) {
                isToken = false;
                log(bridge, prefix + "***");
                continue;
            }
            if (arg.equals("--accessToken"))
                isToken = true;
            log(bridge, prefix + arg);
        }
        bridge.setLdLibraryPath(getLibraryPath(config.getContext(), config.getJavaPath(), config.getRenderer() == H2CO3LauncherConfig.Renderer.RENDERER_CUSTOM ? RendererPlugin.getSelected().getPath() : null, getCompatLwjglNativesDir(config)));
        bridge.setupExitTrap(bridge);
        H2CO3LauncherBridge.initializeHooks();
        log(bridge, "Hook success");
        int exitCode = VMLauncher.launchJVM(args);
        bridge.onExit(exitCode);
    }

    private static H2CO3LauncherBridge launchTask(H2CO3LauncherConfig config, String logName, String task,
                                                  boolean render, boolean includeMods, boolean maxPriority,
                                                  boolean compatLwjgl) {
        H2CO3LauncherBridge.setCompatLwjgl(compatLwjgl);
        H2CO3LauncherBridge bridge = new H2CO3LauncherBridge();
        bridge.setLogPath(config.getLogDir() + "/" + logName);
        Thread thread = new Thread(() -> {
            try {
                logStartInfo(config, bridge, task);
                if (includeMods) {
                    logModList(bridge);
                }
                setEnv(config, bridge, render);
                setUpJavaRuntime(config, bridge);
                if (render) {
                    setupGraphicAndSoundEngine(config, bridge);
                }
                log(bridge, "Working directory: " + config.getWorkingDir());
                bridge.chdir(config.getWorkingDir());
                launch(config, bridge, task);
            } catch (Throwable t) {
                bridge.receiveLog("Failed to launch " + task + ":\n"
                        + android.util.Log.getStackTraceString(t) + "\n");
                t.printStackTrace();
                bridge.onExit(-1);
            }
        });
        if (maxPriority) {
            thread.setPriority(Thread.MAX_PRIORITY);
        }
        bridge.setThread(thread);
        return bridge;
    }

    public static H2CO3LauncherBridge launchMinecraft(H2CO3LauncherConfig config) {
        H2CO3LauncherBridge bridge = launchTask(config, "latest_game.log", "Minecraft", true, true, true, config.isCompatLwjgl());
        // 标志先落在 bridge 实例上：launch 线程无 Looper，不能在此触碰 CallbackBridge（类初始化含 Choreographer）
        bridge.setCleanroomActive(config.getInstalledModLoaders() != null
                && config.getInstalledModLoaders().isInstallCleanroom());
        return bridge;
    }

    public static H2CO3LauncherBridge launchJarExecutor(H2CO3LauncherConfig config) {
        return launchTask(config, "latest_jar_executor.log", "Jar Executor", true, false, false, false);
    }

    public static H2CO3LauncherBridge launchAPIInstaller(H2CO3LauncherConfig config) {
        return launchTask(config, "latest_api_installer.log", "API Installer", false, false, false, false);
    }

    public static String getSocName() {
        String name = null;
        Process process = null;
        try {
            process = Runtime.getRuntime().exec("getprop ro.soc.model");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                name = reader.readLine();
            }
        } catch (Exception ignore) {
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
        return (name == null || name.trim().isEmpty()) ? Build.HARDWARE : name;
    }

}
