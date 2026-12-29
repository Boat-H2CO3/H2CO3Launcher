#!/usr/bin/env python3
"""
On-device Android native smoke test for the 8 Zig native libraries.

Builds a small standalone debuggable test APK (pure Java + our 8 Zig .so files +
libbytehook.so + a tiny test-only JNI probe libsmokehelper.so) and runs it on an
Android device/emulator via adb. Exercises:
  - System.loadLibrary for all 8 libraries and DT_NEEDED auto-loading of
    libbytehook.so / libh2co3_launcher.so / libdriver_helper.so / libawt_headless.so.
  - H2CO3LauncherBridge JNI methods (setenv/chdir/getenv, dlopen, nativeGetFps,
    redirectStdio + pipe logger pthread + Java receiveLog callback roundtrip,
    setEventPipe + pushEvent + epoll wait + h2co3LauncherPollEvent field check,
    Dalvik-safe pojavexec_awt calls).
  - libpojavexec.so Dalvik JNI_OnLoad, CriticalNativeTest probe, RegisterNatives
    (critical vs non-critical selection), nativeSetGrabbing -> Java callback,
    GLFW callback slot & cursor position JNI roundtrips.
  - libglfw.so C exports via dlsym (glfwGetPlatform, glfwGetVersion, glfwGetTime,
    glfwGetEGL* symbols).
  - libdriver_helper.so C exports and patch_elf_soname on a real ELF file.
  - libawt_headless.so / libawt_xawt.so JNI symbols via dlsym and invocation.

Usage:
  python H2CO3Library/native/tools/run_smoke_test.py \
      --libs-dir H2CO3Library/build/zig-jniLibs/debug --abi x86_64
"""

from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile
from pathlib import Path

PKG = "org.h2co3.smoketest"
TAG = "ZigSmoke"

BRIDGE_JAVA = r"""package org.koishi.launcher.h2co3launcher.bridge;

import java.util.ArrayList;
import java.util.List;

public class H2CO3LauncherBridge {
    public static final int KeyPress = 2;
    public static final int KeyRelease = 3;
    public static final int ButtonPress = 4;
    public static final int ButtonRelease = 5;
    public static final int MotionNotify = 6;
    public static final int KeyChar = 7;
    public static final int ConfigureNotify = 22;
    public static final int H2CO3LauncherMessage = 37;

    public static final List<String> receivedLogs = new ArrayList<String>();
    public static volatile boolean stdioProbeReceived = false;
    public static volatile String lastOpenLink = null;
    public static volatile String primaryClip = null;
    public static volatile int lastExitCode = -999;

    static {
        System.loadLibrary("h2co3_launcher");
        System.loadLibrary("pojavexec_awt");
    }

    public static native void nativeClipboardReceived(String data, String mimeTypeSub);
    public static native int nativeGetFps();
    public native int[] renderAWTScreenFrame();
    public native void nativeSendData(int type, int i1, int i2, int i3, int i4);
    public native void nativeMoveWindow(int x, int y);
    public native int redirectStdio(String path);
    public native int chdir(String path);
    public native void setenv(String key, String value);
    public native long dlopen(String path);
    public native void setLdLibraryPath(String path);
    public native void setupExitTrap(H2CO3LauncherBridge bridge);
    public native void refreshHitResultType();
    public native void setH2CO3LauncherBridge(H2CO3LauncherBridge h2co3LauncherBridge);
    public native void setH2CO3LauncherNativeWindow(android.view.Surface surface);
    public native void setEventPipe();
    public native void pushEvent(long time, int type, int keycode, int keyChar);

    public static void openLink(String link) { lastOpenLink = link; }
    public static void querySystemClipboard() {}
    public static void putClipboardData(String data, String mimeType) {}

    public void setPrimaryClipString(String s) { primaryClip = s; }
    public String getPrimaryClipString() { return primaryClip == null ? "" : primaryClip; }

    public void receiveLog(String log) {
        synchronized (receivedLogs) {
            receivedLogs.add(log == null ? "" : log);
            if (log != null && log.contains("ZIG_STDIO_PIPE_PROBE_123")) {
                stdioProbeReceived = true;
            }
            receivedLogs.notifyAll();
        }
    }

    public void onExit(int code) { lastExitCode = code; }
    public void setHitResultType(int type) {}
    public void setCursorMode(int mode) {}
}
"""

CB_JAVA = r"""package org.lwjgl.glfw;

import dalvik.annotation.optimization.CriticalNative;

public class CallbackBridge {
    public static volatile boolean lastGrabState = false;
    public static volatile int lastClipboardAction = -1;
    public static volatile String lastClipboardCopy = null;

    static {
        System.loadLibrary("pojavexec");
    }

    public static String accessAndroidClipboard(int type, String copy) {
        lastClipboardAction = type;
        lastClipboardCopy = copy;
        return "";
    }

    private static void onGrabStateChanged(boolean grabbing) {
        lastGrabState = grabbing;
    }

    @CriticalNative public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);
    @CriticalNative public static native boolean nativeSendChar(char codepoint);
    @CriticalNative public static native boolean nativeSendCharMods(char codepoint, int mods);
    @CriticalNative public static native void nativeSendKey(int key, int scancode, int action, int mods);
    @CriticalNative public static native void nativeSendCursorPos(float x, float y);
    @CriticalNative public static native void nativeSendMouseButton(int button, int action, int mods);
    @CriticalNative public static native void nativeSendScroll(double xoffset, double yoffset);
    @CriticalNative public static native void nativeSendScreenSize(int width, int height);

    public static native void nativeSetWindowAttrib(int attrib, int value);
    public static native void setupBridgeWindow(Object surface);
    public static native int getFps();
    public static native boolean nativeSetInputReady(boolean ready);
    public static native void nativeSetGrabbing(boolean grab);
    public static native String nativeClipboard(int action, byte[] copySrc);
}
"""

GLFW_JAVA = r"""package org.lwjgl.glfw;

import java.nio.DoubleBuffer;

public class GLFW {
    public static native long nglfwSetKeyCallback(long window, long ptr);
    public static native void nglfwGetCursorPos(long window, DoubleBuffer xpos, DoubleBuffer ypos);
    public static native void nglfwGetCursorPosA(long window, double[] xpos, double[] ypos);
    public static native void glfwSetCursorPos(long window, double xpos, double ypos);
}
"""

CRIT_JAVA = r"""package org.koishi.launcher.h2co3launcher;

import dalvik.annotation.optimization.CriticalNative;

public class CriticalNativeTest {
    @CriticalNative
    public static native void testCriticalNative(int arg0, int arg1);
    public static void invokeTest() {
        testCriticalNative(0, 0);
    }
}
"""

NATIVEPROBE_JAVA = r"""package org.h2co3.smoketest;

public class NativeProbe {
    static {
        System.loadLibrary("smokehelper");
    }
    public static native String checkLauncherState(int mask);
    public static native String pollOneEvent(int timeoutMs);
    public static native String checkGlfw();
    public static native String checkDriverHelper(int doEglCheck);
    public static native String patchSoname(String srcPath, String dstPath, int patchId, String needle);
    public static native String checkXawt();
    public static native void writeStdoutProbe();
}
"""

ACTIVITY_JAVA = r"""package org.h2co3.smoketest;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.lwjgl.glfw.CallbackBridge;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.FileWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.util.HashMap;
import java.util.Map;

public class SmokeActivity extends Activity {
    private final StringBuilder report = new StringBuilder();
    private int passed = 0;
    private int failed = 0;

    interface TestBody {
        String run() throws Throwable;
    }

    private void record(String name, TestBody body) {
        try {
            String detail = body.run();
            passed++;
            String line = "CASE " + name + ": PASS" + (detail == null || detail.isEmpty() ? "" : " (" + detail + ")");
            report.append(line).append('\n');
            Log.i("ZigSmoke", line);
        } catch (Throwable t) {
            failed++;
            String line = "CASE " + name + ": FAIL -> " + t.toString();
            report.append(line).append('\n');
            Log.e("ZigSmoke", line, t);
        }
    }

    private static void check(boolean cond, String msg) throws Exception {
        if (!cond) throw new Exception(msg);
    }

    private static Map<String, String> kv(String s) {
        Map<String, String> m = new HashMap<String, String>();
        for (String part : s.split(";")) {
            int i = part.indexOf('=');
            if (i > 0) m.put(part.substring(0, i), part.substring(i + 1));
        }
        return m;
    }

    private static int intOf(Map<String, String> m, String k) throws Exception {
        String v = m.get(k);
        if (v == null) throw new Exception("missing key " + k);
        return Integer.parseInt(v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("H2CO3 Zig native smoke test running...");
        setContentView(tv);
        new Thread(new Runnable() {
            @Override public void run() {
                runAll();
            }
        }, "ZigSmokeRunner").start();
    }

    private void runAll() {
        final H2CO3LauncherBridge[] holder = new H2CO3LauncherBridge[1];
        final H2CO3LauncherBridge bridge = new H2CO3LauncherBridge();
        holder[0] = bridge;

        record("01_h2co3_launcher_and_pojavexec_awt_load", new TestBody() {
            @Override public String run() throws Throwable {
                Class.forName("org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge");
                String r = NativeProbe.checkLauncherState(0);
                check("PASS".equals(r), "checkLauncherState returned " + r);
                String envPtr = System.getenv("H2CO3LAUNCH_ENVIRON");
                check(envPtr != null && envPtr.length() > 0, "H2CO3LAUNCH_ENVIRON not set");
                return "h2co3_launcher + pojavexec_awt loaded, JNI_OnLoad initialized environ";
            }
        });

        record("02_setenv_chdir", new TestBody() {
            @Override public String run() throws Throwable {
                bridge.setenv("ZIG_SMOKE_ENV", "ZIG_VALUE_42");
                String got = System.getenv("ZIG_SMOKE_ENV");
                check("ZIG_VALUE_42".equals(got), "getenv mismatch: " + got);
                int okDir = bridge.chdir(getFilesDir().getAbsolutePath());
                check(okDir == 0, "chdir(filesDir) returned " + okDir);
                int badDir = bridge.chdir("/nonexistent_h2co3_zig_dir_98765");
                check(badDir == -1, "chdir(bad) expected -1 got " + badDir);
                return "setenv/getenv and chdir verified";
            }
        });

        record("03_bridge_ref_redirect_stdio_and_log_thread", new TestBody() {
            @Override public String run() throws Throwable {
                bridge.setH2CO3LauncherBridge(bridge);
                check("PASS".equals(NativeProbe.checkLauncherState(4)), "object_H2CO3LauncherBridge not stored");
                int rc = bridge.redirectStdio(new File(getFilesDir(), "native.log").getAbsolutePath());
                check(rc == 0, "redirectStdio returned " + rc);
                check("PASS".equals(NativeProbe.checkLauncherState(1)), "logFile not set");
                Thread.sleep(100);
                H2CO3LauncherBridge.stdioProbeReceived = false;
                NativeProbe.writeStdoutProbe();
                long deadline = System.currentTimeMillis() + 6000;
                while (!H2CO3LauncherBridge.stdioProbeReceived && System.currentTimeMillis() < deadline) {
                    Thread.sleep(50);
                }
                check(H2CO3LauncherBridge.stdioProbeReceived,
                        "logger pthread did not deliver stdout probe to Java receiveLog (logs=" + H2CO3LauncherBridge.receivedLogs.size() + ")");
                return "redirectStdio + native pipe + logger pthread + receiveLog callback verified";
            }
        });

        record("04_event_pipe_push_wait_poll", new TestBody() {
            @Override public String run() throws Throwable {
                bridge.setEventPipe();
                String st = NativeProbe.checkLauncherState(2);
                check("PASS".equals(st), "checkLauncherState(2)=" + st);
                bridge.pushEvent(123456789L, 2, 38, 97);
                String s1 = NativeProbe.pollOneEvent(1500);
                Map<String, String> m1 = kv(s1);
                check(intOf(m1, "ret") == 1, "poll ret != 1: " + s1);
                check(intOf(m1, "wait") == 1, "epoll wait ret != 1: " + s1);
                check(intOf(m1, "type") == 2 && intOf(m1, "keycode") == 38 && intOf(m1, "keychar") == 97,
                        "key event fields mismatch: " + s1);

                bridge.pushEvent(123456790L, 6, 640, 360);
                String s2 = NativeProbe.pollOneEvent(1500);
                Map<String, String> m2 = kv(s2);
                check(intOf(m2, "ret") == 1 && intOf(m2, "type") == 6 && intOf(m2, "x") == 640 && intOf(m2, "y") == 360,
                        "motion event fields mismatch: " + s2);
                return "pipe + epoll + EventQueue + mutex roundtrip verified";
            }
        });

        record("05_dlopen_and_fps_jni", new TestBody() {
            @Override public String run() throws Throwable {
                long h = bridge.dlopen("liblog.so");
                check(h != 0, "dlopen(liblog.so) returned 0");
                long hBad = bridge.dlopen("lib_h2co3_nonexistent_smoke_xyz.so");
                check(hBad == 0, "dlopen(nonexistent) should return 0, got " + hBad);
                int fps = H2CO3LauncherBridge.nativeGetFps();
                check(fps >= 0, "nativeGetFps negative: " + fps);
                return "dlopen valid/invalid and nativeGetFps verified";
            }
        });

        record("06_pojavexec_awt_dalvik_safe_paths", new TestBody() {
            @Override public String run() throws Throwable {
                bridge.nativeSendData(1000, 1, 2, 3, 4);
                bridge.nativeClipboardReceived("hello_zig", "plain");
                bridge.nativeMoveWindow(0, 0);
                int[] frame = bridge.renderAWTScreenFrame();
                check(frame == null, "expected null AWT frame before JRE starts, got " + (frame == null ? "null" : frame.length));
                return "nativeSendData/nativeClipboardReceived/renderAWTScreenFrame safe pre-JRE behavior";
            }
        });

        record("07_pojavexec_dalvik_jni_onload_register_natives", new TestBody() {
            @Override public String run() throws Throwable {
                Class.forName("org.lwjgl.glfw.CallbackBridge");
                CallbackBridge.nativeSetUseInputStackQueue(false);
                boolean r1 = CallbackBridge.nativeSetInputReady(true);
                check(!r1, "nativeSetInputReady expected isUseStackQueueCall=false");
                CallbackBridge.nativeSetUseInputStackQueue(true);
                boolean r2 = CallbackBridge.nativeSetInputReady(true);
                check(r2, "nativeSetInputReady expected isUseStackQueueCall=true");
                CallbackBridge.nativeSetUseInputStackQueue(false);
                CallbackBridge.nativeSetInputReady(false);

                check(!CallbackBridge.nativeSendChar('x'), "nativeSendChar should be false with no char callback");
                check(!CallbackBridge.nativeSendCharMods('x', 0), "nativeSendCharMods should be false with no callback");
                CallbackBridge.nativeSendKey(65, 30, 1, 0);
                CallbackBridge.nativeSendCursorPos(10.5f, 20.5f);
                CallbackBridge.nativeSendMouseButton(0, 1, 0);
                CallbackBridge.nativeSendScroll(0.0, 1.0);
                CallbackBridge.nativeSendScreenSize(1280, 720);

                CallbackBridge.lastGrabState = false;
                CallbackBridge.nativeSetGrabbing(true);
                check(CallbackBridge.lastGrabState, "onGrabStateChanged callback did not fire with true");
                CallbackBridge.nativeSetGrabbing(false);
                check(!CallbackBridge.lastGrabState, "onGrabStateChanged callback did not fire with false");
                CallbackBridge.nativeSetInputReady(false);
                return "JNI_OnLoad 1.4, CriticalNative probe, RegisterNatives, native->Java grab callback verified";
            }
        });

        record("08_pojavexec_glfw_jni_slots_and_cursor", new TestBody() {
            @Override public String run() throws Throwable {
                Class.forName("org.lwjgl.glfw.GLFW");
                long p0 = GLFW.nglfwSetKeyCallback(0L, 0x12345678L);
                long p1 = GLFW.nglfwSetKeyCallback(0L, 0xABCDEF00L);
                long p2 = GLFW.nglfwSetKeyCallback(0L, 0L);
                check(p0 == 0 && p1 == 0x12345678L && p2 == 0xABCDEF00L,
                        String.format("callback slot roundtrip failed: %x %x %x", p0, p1, p2));

                GLFW.glfwSetCursorPos(0L, 123.5, 456.25);
                double[] xa = new double[1];
                double[] ya = new double[1];
                GLFW.nglfwGetCursorPosA(0L, xa, ya);
                check(xa[0] == 123.5 && ya[0] == 456.25, "nglfwGetCursorPosA mismatch: " + xa[0] + "," + ya[0]);

                ByteBuffer bx = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
                ByteBuffer by = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
                DoubleBuffer xb = bx.asDoubleBuffer();
                DoubleBuffer yb = by.asDoubleBuffer();
                GLFW.nglfwGetCursorPos(0L, xb, yb);
                check(xb.get(0) == 123.5 && yb.get(0) == 456.25, "nglfwGetCursorPos DoubleBuffer mismatch");
                return "nglfwSetKeyCallback slot and cursor position JNI verified";
            }
        });

        record("09_libglfw_load_and_c_api", new TestBody() {
            @Override public String run() throws Throwable {
                System.loadLibrary("glfw");
                String r = NativeProbe.checkGlfw();
                check(r.startsWith("PASS"), "checkGlfw: " + r);
                return r;
            }
        });

        record("10_driver_helper_linkerhook_and_soname_patch", new TestBody() {
            @Override public String run() throws Throwable {
                System.loadLibrary("driver_helper");
                System.loadLibrary("linkerhook");
                String r = NativeProbe.checkDriverHelper(1);
                check(r.startsWith("PASS"), "checkDriverHelper: " + r);
                String libDir = getApplicationInfo().nativeLibraryDir;
                File patched = new File(getFilesDir(), "patched_hook.so");
                String pr = NativeProbe.patchSoname(
                        new File(libDir, "liblinkerhook.so").getAbsolutePath(),
                        patched.getAbsolutePath(), 7, "007linkerhook.so");
                check("PASS".equals(pr), "patchSoname: " + pr);
                return r + "; patch_elf_soname rewrote DT_SONAME to 007linkerhook.so";
            }
        });

        record("11_awt_headless_and_xawt_load", new TestBody() {
            @Override public String run() throws Throwable {
                System.loadLibrary("awt_headless");
                System.loadLibrary("awt_xawt");
                String r = NativeProbe.checkXawt();
                check("PASS".equals(r), "checkXawt: " + r);
                return "awt_headless + awt_xawt loaded (DT_NEEDED verified), GTK stubs return expected values";
            }
        });

        record("12_native_library_dir_files", new TestBody() {
            @Override public String run() throws Throwable {
                File dir = new File(getApplicationInfo().nativeLibraryDir);
                String[] names = dir.list();
                Map<String, Long> present = new HashMap<String, Long>();
                if (names != null) {
                    for (String n : names) {
                        present.put(n, new File(dir, n).length());
                    }
                }
                String[] required = {
                    "libh2co3_launcher.so", "libglfw.so", "libdriver_helper.so", "liblinkerhook.so",
                    "libawt_headless.so", "libawt_xawt.so", "libpojavexec_awt.so", "libpojavexec.so",
                    "libbytehook.so", "libc++_shared.so", "libsmokehelper.so"
                };
                for (String r : required) {
                    Long len = present.get(r);
                    check(len != null && len > 0, "missing or empty packaged lib: " + r);
                }
                return "all required .so files extracted in nativeLibraryDir";
            }
        });

        // Must stay last: calls setLdLibraryPath (mutates linker namespace search path).
        // Must NOT mutate getenv("LD_LIBRARY_PATH"): libjli.so's CreateExecutionEnvironment()
        // re-execs <JAVA_HOME>/bin/java if LD_LIBRARY_PATH contains a non-prefix lib/server
        // entry with libjvm.so, which fails with EACCES on Android.
        record("13_set_ld_library_path_preserves_env", new TestBody() {
            @Override public String run() throws Throwable {
                String sentinel = "/system/lib64:/vendor/lib64:/vendor/lib64/hw:" + getApplicationInfo().nativeLibraryDir;
                bridge.setenv("LD_LIBRARY_PATH", sentinel);
                String fakeJre = new File(getFilesDir(), "fake_jre_ld_test").getAbsolutePath();
                String libPath = fakeJre + "/lib:" + fakeJre + "/lib/jli:" + fakeJre + "/lib/server:" + sentinel;
                bridge.setLdLibraryPath(libPath);
                String after = System.getenv("LD_LIBRARY_PATH");
                check(sentinel.equals(after), "setLdLibraryPath mutated LD_LIBRARY_PATH env var: " + after);
                return "setLdLibraryPath updated linker search path without mutating LD_LIBRARY_PATH env";
            }
        });

        report.append("SUMMARY: passed=").append(passed).append(" failed=").append(failed).append('\n');
        report.append(failed == 0 ? "ALL_TESTS_PASSED\n" : "SOME_TESTS_FAILED\n");

        File out = new File(getFilesDir(), "smoke_result.txt");
        try {
            FileWriter w = new FileWriter(out);
            w.write(report.toString());
            w.close();
        } catch (Throwable t) {
            Log.e("ZigSmoke", "failed writing smoke_result.txt", t);
        }
        Log.i("ZigSmoke", "SMOKE_DONE failed=" + failed);
    }
}
"""

MANIFEST = r"""<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="org.h2co3.smoketest"
    android:versionCode="1"
    android:versionName="1.0">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35" />
    <application
        android:label="ZigNativeSmoke"
        android:debuggable="true"
        android:extractNativeLibs="true"
        android:hasCode="true">
        <activity android:name="org.h2co3.smoketest.SmokeActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""

def run_cmd(args, env=None, timeout=180, check=True, **kw):
    res = subprocess.run([str(a) for a in args], capture_output=True, text=True, encoding="utf-8", errors="replace", env=env, timeout=timeout, **kw)
    if check and res.returncode != 0:
        raise RuntimeError(
            f"Command failed ({res.returncode}): {' '.join(str(a) for a in args)}\n"
            f"--- stdout ---\n{res.stdout}\n--- stderr ---\n{res.stderr}"
        )
    return res


def find_sdk() -> Path:
    for cand in (os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")):
        if cand and Path(cand).is_dir():
            return Path(cand)
    default = Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk"
    if default.is_dir():
        return default
    raise RuntimeError("Android SDK not found; set ANDROID_HOME")


def find_ndk(sdk: Path) -> Path:
    for env_name in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT"):
        v = os.environ.get(env_name)
        if v and Path(v).is_dir():
            return Path(v)
    ndk_root = sdk / "ndk"
    if ndk_root.is_dir():
        dirs = sorted([p for p in ndk_root.iterdir() if p.is_dir()], key=lambda p: p.name, reverse=True)
        if dirs:
            return dirs[0]
    raise RuntimeError("Android NDK not found under SDK/ndk")


def find_jdk() -> Path:
    jhome = os.environ.get("JAVA_HOME")
    if jhome and (Path(jhome) / "bin" / "javac.exe").is_file():
        # Prefer JDK 25 when available (JDK 17+ also works for d8).
        p = Path(jhome)
        if "jdk-25" in p.name.lower() or "25" in p.name:
            return p
    adoptium = Path("C:/Program Files/Eclipse Adoptium")
    if adoptium.is_dir():
        for pattern in ("jdk-25*", "jdk-21*", "jdk-17*"):
            for p in sorted(adoptium.glob(pattern), reverse=True):
                if (p / "bin" / "javac.exe").is_file():
                    return p
    if jhome and (Path(jhome) / "bin" / "javac.exe").is_file():
        return Path(jhome)
    raise RuntimeError("JDK 25 (or JDK 17+) not found")


def write_sources(src_root: Path):
    files = {
        "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge.java": BRIDGE_JAVA,
        "org/lwjgl/glfw/CallbackBridge.java": CB_JAVA,
        "org/lwjgl/glfw/GLFW.java": GLFW_JAVA,
        "org/koishi/launcher/h2co3launcher/CriticalNativeTest.java": CRIT_JAVA,
        "org/h2co3/smoketest/NativeProbe.java": NATIVEPROBE_JAVA,
        "org/h2co3/smoketest/SmokeActivity.java": ACTIVITY_JAVA,
    }
    paths = []
    for rel, content in files.items():
        p = src_root / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content, encoding="utf-8")
        paths.append(p)
    return paths


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--libs-dir", type=Path, required=True, help="Directory with <abi>/lib*.so built by Zig")
    parser.add_argument("--abi", default="x86_64", help="ABI to package and test (e.g. x86_64 or arm64-v8a)")
    parser.add_argument("--serial", default="emulator-5554", help="adb device serial")
    parser.add_argument("--zig", default=os.environ.get("ZIG", "zig"), help="Zig 0.17.1 executable used to build the smoke probe")
    parser.add_argument("--bytehook-aar-dir", type=Path, default=Path("H2CO3Library/build/bytehook-aar-for-zig"))
    parser.add_argument("--keystore", type=Path, help="Optional existing keystore (otherwise generate throwaway keystore)")
    parser.add_argument("--workdir", type=Path, help="Keep artifacts in this directory instead of temp")
    parser.add_argument("--keep-installed", action="store_true", help="Do not uninstall test package on exit")
    parser.add_argument("--timeout", type=int, default=90, help="Seconds to wait for test result")
    args = parser.parse_args()

    abi = args.abi
    libs_abi = args.libs_dir / abi
    if not libs_abi.is_dir():
        print(f"ERROR: built libs directory not found: {libs_abi}", file=sys.stderr)
        return 2

    sdk = find_sdk()
    ndk = find_ndk(sdk)
    jdk = find_jdk()

    bt_dirs = sorted([p for p in (sdk / "build-tools").iterdir() if p.is_dir()], key=lambda p: p.name, reverse=True)
    bt = bt_dirs[0]
    platform_dirs = [sdk / "platforms" / "android-35"] + sorted((sdk / "platforms").glob("android-*"), key=lambda p: p.name, reverse=True)
    android_jar = next((d / "android.jar" for d in platform_dirs if (d / "android.jar").is_file()), None)
    if not android_jar:
        raise RuntimeError("No android.jar found in SDK platforms")

    adb = sdk / "platform-tools" / "adb.exe"
    sysroot = ndk / "toolchains" / "llvm" / "prebuilt" / "windows-x86_64" / "sysroot"

    env = dict(os.environ)
    env["JAVA_HOME"] = str(jdk)

    tmp_ctx = None
    if args.workdir:
        work = args.workdir
        work.mkdir(parents=True, exist_ok=True)
    else:
        tmp_ctx = tempfile.TemporaryDirectory(prefix="h2co3_zig_smoke_")
        work = Path(tmp_ctx.name)

    try:
        print(f"[smoke] workdir = {work}")
        src_root = work / "src"
        java_files = write_sources(src_root)

        # 1. Locate libbytehook.so from the extracted AAR (also passed to the Zig build).
        bh_roots = [
            args.bytehook_aar_dir,
            Path("H2CO3Library/build/bytehook-aar-for-zig"),
        ]
        bh_root = next(
            (r for r in bh_roots if (r / "prefab" / "modules" / "bytehook" / "libs" / f"android.{abi}" / "libbytehook.so").is_file()),
            None,
        )
        if not bh_root:
            print("ERROR: libbytehook.so not found in extracted bytehook AAR dirs", file=sys.stderr)
            return 2
        bh_src = bh_root / "prefab" / "modules" / "bytehook" / "libs" / f"android.{abi}" / "libbytehook.so"

        # 2. Build test-only JNI probe libsmokehelper.so from Zig via the project build.
        pkg_lib_dir = work / "zip_lib" / "lib" / abi
        pkg_lib_dir.mkdir(parents=True, exist_ok=True)
        smokehelper_so = pkg_lib_dir / "libsmokehelper.so"
        native_dir = Path(__file__).resolve().parent.parent
        smoke_out = work / "smokehelper-out"
        zig_env = dict(env)
        zig_env["ZIG_GLOBAL_CACHE_DIR"] = str(work / "zig-global-cache")
        run_cmd([
            args.zig, "build",
            "--prefix", smoke_out.resolve(),
            "--cache-dir", (work / "zig-cache").resolve(),
            "-Drequire-native=true",
            f"-Dndk={ndk.resolve()}",
            f"-Dbytehook-aar-dir={bh_root.resolve()}",
            f"-Dabis={abi}",
            "-Donly=smokehelper",
            "-Doptimize=ReleaseSafe",
        ], cwd=native_dir, env=zig_env, timeout=600)
        smoke_built = smoke_out / abi / "libsmokehelper.so"
        if not smoke_built.is_file():
            print(f"ERROR: Zig build did not produce {smoke_built}", file=sys.stderr)
            return 2
        shutil.copy2(smoke_built, smokehelper_so)

        # 3. Copy our 8 Zig libraries (+ libc++_shared and libbytehook from expected locations).
        eight_libs = [
            "libh2co3_launcher.so", "libglfw.so", "libdriver_helper.so", "liblinkerhook.so",
            "libawt_headless.so", "libawt_xawt.so", "libpojavexec_awt.so", "libpojavexec.so",
        ]
        for lib in eight_libs:
            src = libs_abi / lib
            if not src.is_file():
                print(f"ERROR: missing built library {src}", file=sys.stderr)
                return 2
            shutil.copy2(src, pkg_lib_dir / lib)

        if (libs_abi / "libc++_shared.so").is_file():
            shutil.copy2(libs_abi / "libc++_shared.so", pkg_lib_dir / "libc++_shared.so")
        else:
            tri_map = {
                "arm64-v8a": "aarch64-linux-android",
                "armeabi-v7a": "arm-linux-androideabi",
                "x86_64": "x86_64-linux-android",
                "x86": "i686-linux-android",
            }
            ndk_cxx = sysroot / "usr" / "lib" / tri_map[abi] / "libc++_shared.so"
            if ndk_cxx.is_file():
                shutil.copy2(ndk_cxx, pkg_lib_dir / "libc++_shared.so")

        shutil.copy2(bh_src, pkg_lib_dir / "libbytehook.so")

        # 4. Compile Java -> classes.jar -> classes.dex via D8.
        classes_dir = work / "classes"
        classes_dir.mkdir(parents=True, exist_ok=True)
        run_cmd([
            jdk / "bin" / "javac.exe", "-encoding", "UTF-8", "-classpath", android_jar,
            "-d", classes_dir, *[str(p) for p in java_files],
        ], env=env)

        classes_jar = work / "classes.jar"
        run_cmd([
            jdk / "bin" / "jar.exe", "cf", classes_jar, "-C", classes_dir, ".",
        ], env=env)

        dex_dir = work / "dex"
        dex_dir.mkdir(exist_ok=True)
        run_cmd([
            jdk / "bin" / "java.exe", "-cp", bt / "lib" / "d8.jar", "com.android.tools.r8.D8",
            "--lib", android_jar, "--min-api", "26", "--output", dex_dir, classes_jar,
        ], env=env, timeout=180)

        dex_file = dex_dir / "classes.dex"
        if not dex_file.is_file():
            raise RuntimeError("D8 did not produce classes.dex")

        # 4. Link binary manifest with aapt2, add dex + native libs uncompressed, zipalign, sign.
        manifest_path = work / "AndroidManifest.xml"
        manifest_path.write_text(MANIFEST, encoding="utf-8")
        aapt_out = work / "aapt_base.apk"
        run_cmd([
            bt / "aapt2.exe", "link", "--manifest", manifest_path,
            "-I", android_jar, "--min-sdk-version", "26", "--target-sdk-version", "35",
            "-o", aapt_out,
        ], env=env)

        unsigned_apk = work / "unsigned.apk"
        with zipfile.ZipFile(aapt_out, "r") as zin, zipfile.ZipFile(unsigned_apk, "w") as zout:
            for item in zin.infolist():
                data = zin.read(item.filename)
                compress_type = zipfile.ZIP_STORED if item.filename.endswith(".so") else item.compress_type
                zi = zipfile.ZipInfo(item.filename, date_time=(2024, 1, 1, 0, 0, 0))
                zi.compress_type = compress_type
                zi.external_attr = item.external_attr
                zout.writestr(zi, data)
            zi_dex = zipfile.ZipInfo("classes.dex", date_time=(2024, 1, 1, 0, 0, 0))
            zi_dex.compress_type = zipfile.ZIP_STORED
            zout.writestr(zi_dex, dex_file.read_bytes())
            for so in sorted(pkg_lib_dir.glob("*.so")):
                zi_so = zipfile.ZipInfo(f"lib/{abi}/{so.name}", date_time=(2024, 1, 1, 0, 0, 0))
                zi_so.compress_type = zipfile.ZIP_STORED
                zout.writestr(zi_so, so.read_bytes())

        aligned_apk = work / "aligned.apk"
        run_cmd([bt / "zipalign.exe", "-f", "-p", "4", unsigned_apk, aligned_apk], env=env)

        # Generate a throwaway debug keystore (avoid touching repo keystores).
        ks = work / "smoke.keystore"
        run_cmd([
            jdk / "bin" / "keytool.exe", "-genkeypair", "-keystore", ks, "-storetype", "JKS",
            "-storepass", "smokepass123", "-keypass", "smokepass123",
            "-alias", "smokekey", "-keyalg", "RSA", "-keysize", "2048", "-validity", "30",
            "-dname", "CN=H2CO3 Zig Smoke,O=Test,C=US",
        ], env=env)

        signed_apk = work / "smoke_signed.apk"
        run_cmd([
            jdk / "bin" / "java.exe", "-jar", bt / "lib" / "apksigner.jar", "sign",
            "--ks", ks, "--ks-pass", "pass:smokepass123", "--key-pass", "pass:smokepass123",
            "--ks-key-alias", "smokekey", "--out", signed_apk, aligned_apk,
        ], env=env)

        # 5. Install on device / emulator and launch.
        dev = ["-s", args.serial]
        run_cmd([adb, *dev, "wait-for-device"], env=env, timeout=60)
        run_cmd([adb, *dev, "shell", "am", "force-stop", PKG], env=env, check=False)
        run_cmd([adb, *dev, "uninstall", PKG], env=env, check=False)
        run_cmd([adb, *dev, "install", "-r", signed_apk], env=env, timeout=120)
        run_cmd([adb, *dev, "logcat", "-c"], env=env, check=False)
        run_cmd([adb, *dev, "shell", "am", "start", "-n", f"{PKG}/.SmokeActivity"], env=env)

        result_text = ""
        deadline = time.time() + args.timeout
        remote_cat = f"run-as {PKG} cat files/smoke_result.txt"
        while time.time() < deadline:
            r = subprocess.run([str(adb), *dev, "shell", remote_cat], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15)
            out = (r.stdout or "").strip()
            if r.returncode == 0 and ("ALL_TESTS_PASSED" in out or "SOME_TESTS_FAILED" in out):
                result_text = out
                break
            # Detect fatal process crash early to avoid waiting the full timeout.
            time.sleep(1.5)

        logcat_path = work / "smoke_logcat.txt"
        lc = run_cmd([adb, *dev, "logcat", "-d"], env=env, check=False)
        logcat_path.write_text(lc.stdout or "", encoding="utf-8")

        if not result_text:
            print("[smoke] FAILED: timed out waiting for smoke_result.txt")
            interesting = []
            for line in (lc.stdout or "").splitlines():
                if any(k in line for k in ("ZigSmoke", "DEBUG", "FATAL", "libc", "AndroidRuntime", "Environ", "pojavexec")):
                    interesting.append(line)
            print("\n".join(interesting[-120:]))
            print(f"[smoke] full logcat saved to {logcat_path}")
            run_cmd([adb, *dev, "shell", "am", "force-stop", PKG], env=env, check=False)
            return 1

        print("================ ON-DEVICE SMOKE RESULT ================")
        print(result_text)
        print("========================================================")

        # Pull native.log produced by redirectStdio logger as extra evidence if readable.
        native_log_r = run_cmd([adb, *dev, "shell", f"run-as {PKG} cat files/native.log"], env=env, check=False)
        (work / "native_log_redirected.txt").write_text(native_log_r.stdout or "", encoding="utf-8")

        run_cmd([adb, *dev, "shell", "am", "force-stop", PKG], env=env, check=False)
        if not args.keep_installed:
            run_cmd([adb, *dev, "uninstall", PKG], env=env, check=False)

        if args.workdir is None:
            # Save smoke result to native/tools last run dir for inspection before temp cleanup.
            keep_dir = Path(os.environ.get("TEMP", "/tmp")) / "opencode" / "last_smoke_result"
            keep_dir.mkdir(parents=True, exist_ok=True)
            shutil.copy2(logcat_path, keep_dir / "smoke_logcat.txt")
            shutil.copy2(work / "native_log_redirected.txt", keep_dir / "native_log_redirected.txt")
            (keep_dir / "smoke_result.txt").write_text(result_text, encoding="utf-8")
            print(f"[smoke] logs archived to {keep_dir}")

        return 0 if "ALL_TESTS_PASSED" in result_text else 1
    finally:
        if tmp_ctx is not None:
            tmp_ctx.cleanup()


if __name__ == "__main__":
    sys.exit(main())
