//! Pure Zig 0.17 dual-VM bridge (Dalvik <-> Cacio JRE) replacing awt_bridge.c in libpojavexec_awt.so.
//! - Every JNIEnv is obtained per call on the current thread via AttachScope (never cached cross-thread).
//! - jstring values are never shared across VMs: crossVmString copies UTF-16 into the target VM.
//! - All method calls use non-variadic *A variants with jvalue arrays; exceptions are checked and cleared.
//! - GlobalRef caches are published once under a mutex and never freed (process-lifetime JNI caches).
const std = @import("std");
const c = @import("c");
const common = @import("common");
const jni = common.jni;
const abi = common.abi;
const log = common.log;

const LOG_TAG = "PojavexecAWT";

// Keep awt_bridge's original DT_NEEDED graph (no liblog.so dependency, matching legacy awt_bridge.c).
// Error diagnostics can be enabled by flipping DIAG_LOGS during local debugging.
const DIAG_LOGS = false;
fn diag(prio: c_int, comptime tag: []const u8, comptime fmt: []const u8, args: anytype) void {
    if (comptime DIAG_LOGS) log.logcat(prio, tag, fmt, args);
}
const MIN_FRAME_WIDTH: c.jsize = 1280;
const MIN_FRAME_HEIGHT: c.jsize = 720;
const MIN_FRAME_PIXELS: c.jsize = MIN_FRAME_WIDTH * MIN_FRAME_HEIGHT;

/// bionic PTHREAD_MUTEX_INITIALIZER is all-zero.
var state_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

var dalvikJavaVMPtr: [*c]c.JavaVM = null;
var runtimeJavaVMPtr: [*c]c.JavaVM = null;

// Dalvik-side GlobalRef + method IDs (only used with dalvikJavaVMPtr JNIEnv).
var class_bridge: c.jclass = null;
var method_OpenLink: c.jmethodID = null;
var method_QuerySystemClipboard: c.jmethodID = null;
var method_PutClipboardData: c.jmethodID = null;

const StaticClassMethodCache = struct {
    cls: c.jclass = null,
    method: c.jmethodID = null,
};

// JRE-side caches (only used with runtimeJavaVMPtr JNIEnv).
var clipboard_cache: StaticClassMethodCache = .{}; // CTCClipboard.systemClipboardDataReceived
var screen_cache: StaticClassMethodCache = .{}; // CTCScreen.getCurrentScreenRGB
var input_cache: StaticClassMethodCache = .{}; // CTCAndroidInput.receiveData

// JRE-side Frame/Rectangle reflection cache.
var frame_cache_ready: bool = false;
var class_Frame: c.jclass = null;
var method_GetFrames: c.jmethodID = null;
var method_GetBounds: c.jmethodID = null;
var method_SetBounds: c.jmethodID = null;
var class_Rectangle: c.jclass = null;
var constructor_Rectangle: c.jmethodID = null;
var field_x: c.jfieldID = null;
var field_y: c.jfieldID = null;

fn lockState() void {
    _ = c.pthread_mutex_lock(&state_mutex);
}

fn unlockState() void {
    _ = c.pthread_mutex_unlock(&state_mutex);
}

fn checkExcClear(env: [*c]c.JNIEnv, what: []const u8) bool {
    if (env == null) return false;
    if (jni.hasExc(env)) {
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Java exception during {s}; clearing", .{what});
        jni.clearExc(env);
        return true;
    }
    return false;
}

fn getDalvikVM() [*c]c.JavaVM {
    lockState();
    defer unlockState();
    if (dalvikJavaVMPtr != null) return dalvikJavaVMPtr;
    if (abi.h2co3Launcher) |h| {
        if (h.android_jvm != null) return h.android_jvm;
    }
    return null;
}

fn getRuntimeVM() [*c]c.JavaVM {
    lockState();
    defer unlockState();
    return runtimeJavaVMPtr;
}

fn getDalvikEnvScope() jni.AttachScope {
    return jni.AttachScope.init(getDalvikVM());
}

fn getRuntimeEnvScope() jni.AttachScope {
    return jni.AttachScope.init(getRuntimeVM());
}

/// Ensures Dalvik H2CO3LauncherBridge GlobalRef and its 3 static callback method IDs are cached.
/// Must be called with a Dalvik JNIEnv belonging to the current thread.
fn ensureBridgeCache(dalvik_env: [*c]c.JNIEnv) bool {
    if (dalvik_env == null) return false;
    lockState();
    const ready = class_bridge != null and method_OpenLink != null and
        method_QuerySystemClipboard != null and method_PutClipboardData != null;
    unlockState();
    if (ready) return true;

    const hl = abi.h2co3Launcher;
    var gcls: c.jclass = null;
    if (hl) |h| {
        const launcher_cls = h.class_H2CO3LauncherBridge;
        if (launcher_cls != null) {
            // h2co3_launcher is loaded before us in Dalvik; own our own GlobalRef instead of borrowing.
            const g: c.jclass = newGlobalRefClass(dalvik_env, launcher_cls);
            if (g != null and !jni.hasExc(dalvik_env)) {
                gcls = g;
            } else {
                if (g != null) jni.t(dalvik_env).DeleteGlobalRef.?(dalvik_env, g);
                jni.clearExc(dalvik_env);
            }
        }
    }

    if (gcls == null) {
        const local_cls = jni.findClass(dalvik_env, "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge");
        if (local_cls == null) {
            jni.clearExc(dalvik_env);
            diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Cannot find H2CO3LauncherBridge in Dalvik", .{});
            return false;
        }
        const g: c.jclass = newGlobalRefClass(dalvik_env, local_cls);
        jni.deleteLocal(dalvik_env, local_cls);
        if (g == null or jni.hasExc(dalvik_env)) {
            if (g != null) jni.t(dalvik_env).DeleteGlobalRef.?(dalvik_env, g);
            jni.clearExc(dalvik_env);
            return false;
        }
        gcls = g;
    }

    const m_open = jni.getStaticMethod(dalvik_env, gcls, "openLink", "(Ljava/lang/String;)V");
    const m_query = jni.getStaticMethod(dalvik_env, gcls, "querySystemClipboard", "()V");
    const m_put = jni.getStaticMethod(dalvik_env, gcls, "putClipboardData", "(Ljava/lang/String;Ljava/lang/String;)V");
    if (m_open == null or m_query == null or m_put == null or jni.hasExc(dalvik_env)) {
        jni.clearExc(dalvik_env);
        jni.t(dalvik_env).DeleteGlobalRef.?(dalvik_env, gcls);
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Failed to resolve H2CO3LauncherBridge callback methods", .{});
        return false;
    }

    lockState();
    if (class_bridge == null) {
        class_bridge = gcls;
        method_OpenLink = m_open;
        method_QuerySystemClipboard = m_query;
        method_PutClipboardData = m_put;
        unlockState();
        return true;
    }
    unlockState();

    // Another thread won the race; release our duplicate GlobalRef and reuse published cache.
    jni.t(dalvik_env).DeleteGlobalRef.?(dalvik_env, gcls);
    return true;
}

fn newGlobalRefClass(env: [*c]c.JNIEnv, obj: c.jobject) c.jclass {
    return jni.t(env).NewGlobalRef.?(env, obj);
}

/// Ensures a (GlobalRef jclass, static jmethodID) pair is cached once.
/// JNI FindClass/GetStaticMethodID run WITHOUT holding state_mutex (avoids <clinit> deadlocks).
fn ensureStaticClassMethod(
    env: [*c]c.JNIEnv,
    cache: *StaticClassMethodCache,
    preferred_local_cls: c.jclass,
    pkg1: ?[*:0]const u8,
    pkg2: ?[*:0]const u8,
    method_name: [*:0]const u8,
    method_sig: [*:0]const u8,
) bool {
    if (env == null) return false;
    lockState();
    const ready = cache.cls != null and cache.method != null;
    unlockState();
    if (ready) return true;

    var own_local_cls = false;
    var local_cls: c.jclass = preferred_local_cls;
    if (local_cls == null) {
        if (pkg1) |p1| {
            local_cls = jni.findClass(env, p1);
        }
        if (local_cls == null) {
            jni.clearExc(env);
            if (pkg2) |p2| {
                local_cls = jni.findClass(env, p2);
            }
        }
        if (local_cls == null) {
            jni.clearExc(env);
            diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Class lookup failed for method {s}", .{std.mem.span(method_name)});
            return false;
        }
        own_local_cls = true;
    }
    defer if (own_local_cls) jni.deleteLocal(env, local_cls);

    const gcls = newGlobalRefClass(env, local_cls);
    if (gcls == null or jni.hasExc(env)) {
        if (gcls != null) jni.t(env).DeleteGlobalRef.?(env, gcls);
        jni.clearExc(env);
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "NewGlobalRef failed for {s}", .{std.mem.span(method_name)});
        return false;
    }

    const mid = jni.getStaticMethod(env, local_cls, method_name, method_sig);
    if (mid == null or jni.hasExc(env)) {
        jni.clearExc(env);
        jni.t(env).DeleteGlobalRef.?(env, gcls);
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "GetStaticMethodID failed for {s}", .{std.mem.span(method_name)});
        return false;
    }

    lockState();
    if (cache.cls == null and cache.method == null) {
        cache.cls = gcls;
        cache.method = mid;
        unlockState();
        return true;
    }
    const other_ok = cache.cls != null and cache.method != null;
    unlockState();

    jni.t(env).DeleteGlobalRef.?(env, gcls);
    return other_ok;
}

fn ensureClipboardCache(jre_env: [*c]c.JNIEnv, clazz: c.jclass) bool {
    return ensureStaticClassMethod(
        jre_env,
        &clipboard_cache,
        clazz,
        "net/java/openjdk/cacio/ctc/CTCClipboard",
        "com/github/caciocavallosilano/cacio/ctc/CTCClipboard",
        "systemClipboardDataReceived",
        "(Ljava/lang/String;Ljava/lang/String;)V",
    );
}

fn ensureScreenCache(jre_env: [*c]c.JNIEnv) bool {
    return ensureStaticClassMethod(
        jre_env,
        &screen_cache,
        null,
        "net/java/openjdk/cacio/ctc/CTCScreen",
        "com/github/caciocavallosilano/cacio/ctc/CTCScreen",
        "getCurrentScreenRGB",
        "()[I",
    );
}

fn ensureInputCache(jre_env: [*c]c.JNIEnv) bool {
    return ensureStaticClassMethod(
        jre_env,
        &input_cache,
        null,
        "net/java/openjdk/cacio/ctc/CTCAndroidInput",
        "com/github/caciocavallosilano/cacio/ctc/CTCAndroidInput",
        "receiveData",
        "(IIIII)V",
    );
}

fn ensureFrameCache(jre_env: [*c]c.JNIEnv) bool {
    if (jre_env == null) return false;
    lockState();
    const ready = frame_cache_ready;
    unlockState();
    if (ready) return true;

    const local_frame = jni.findClass(jre_env, "java/awt/Frame");
    const local_rect = jni.findClass(jre_env, "java/awt/Rectangle");
    if (local_frame == null or local_rect == null) {
        jni.deleteLocal(jre_env, local_frame);
        jni.deleteLocal(jre_env, local_rect);
        jni.clearExc(jre_env);
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Failed to find java/awt Frame or Rectangle", .{});
        return false;
    }

    const m_get_frames = jni.getStaticMethod(jre_env, local_frame, "getFrames", "()[Ljava/awt/Frame;");
    const m_get_bounds = jni.getMethod(jre_env, local_frame, "getBounds", "(Ljava/awt/Rectangle;)Ljava/awt/Rectangle;");
    const m_set_bounds = jni.getMethod(jre_env, local_frame, "setBounds", "(Ljava/awt/Rectangle;)V");
    const ctor_rect = jni.getMethod(jre_env, local_rect, "<init>", "()V");
    const f_x = jni.getField(jre_env, local_rect, "x", "I");
    const f_y = jni.getField(jre_env, local_rect, "y", "I");

    const g_frame: c.jclass = if (local_frame != null) newGlobalRefClass(jre_env, local_frame) else null;
    const g_rect: c.jclass = if (local_rect != null) newGlobalRefClass(jre_env, local_rect) else null;

    jni.deleteLocal(jre_env, local_frame);
    jni.deleteLocal(jre_env, local_rect);

    if (g_frame == null or g_rect == null or m_get_frames == null or m_get_bounds == null or
        m_set_bounds == null or ctor_rect == null or f_x == null or f_y == null or jni.hasExc(jre_env))
    {
        jni.clearExc(jre_env);
        if (g_frame != null) jni.t(jre_env).DeleteGlobalRef.?(jre_env, g_frame);
        if (g_rect != null) jni.t(jre_env).DeleteGlobalRef.?(jre_env, g_rect);
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Failed to cache Frame/Rectangle members", .{});
        return false;
    }

    lockState();
    if (!frame_cache_ready) {
        class_Frame = g_frame;
        method_GetFrames = m_get_frames;
        method_GetBounds = m_get_bounds;
        method_SetBounds = m_set_bounds;
        class_Rectangle = g_rect;
        constructor_Rectangle = ctor_rect;
        field_x = f_x;
        field_y = f_y;
        frame_cache_ready = true;
        unlockState();
        return true;
    }
    unlockState();

    jni.t(jre_env).DeleteGlobalRef.?(jre_env, g_frame);
    jni.t(jre_env).DeleteGlobalRef.?(jre_env, g_rect);
    return true;
}

export fn JNI_OnLoad(vm: [*c]c.JavaVM, reserved: ?*anyopaque) callconv(.c) c.jint {
    _ = reserved;
    if (vm == null) return c.JNI_VERSION_1_4;

    var is_first_dalvik = false;
    lockState();
    if (dalvikJavaVMPtr == null) {
        dalvikJavaVMPtr = vm;
        is_first_dalvik = true;
    } else if (dalvikJavaVMPtr != vm) {
        // Second distinct VM is the JRE runtime. Keep Dalvik state intact.
        if (runtimeJavaVMPtr != vm) runtimeJavaVMPtr = vm;
    }
    unlockState();

    if (is_first_dalvik) {
        var env: [*c]c.JNIEnv = null;
        const rc = jni.jvmTbl(vm).GetEnv.?(vm, @ptrCast(&env), c.JNI_VERSION_1_4);
        if (rc == c.JNI_OK and env != null) {
            if (!ensureBridgeCache(env)) {
                diag(log.ANDROID_LOG_WARN, LOG_TAG, "Bridge cache init deferred to first Dalvik call", .{});
            }
        } else {
            diag(log.ANDROID_LOG_ERROR, LOG_TAG, "GetEnv failed in JNI_OnLoad (rc={d})", .{rc});
        }
    }
    return c.JNI_VERSION_1_4;
}

/// Called by JRE Cacio classes (openFile/openUri) with a JRE jstring; forwards to Dalvik openLink.
fn openLinkFromJre(jre_env: [*c]c.JNIEnv, jre_str: c.jstring) void {
    if (jre_env == null or jre_str == null) return;

    var dsc = getDalvikEnvScope();
    defer dsc.deinit();
    if (!dsc.ok or dsc.env == null) {
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Dalvik VM unavailable for openLink", .{});
        return;
    }
    const d_env = dsc.env;
    if (!ensureBridgeCache(d_env)) return;
    if (class_bridge == null or method_OpenLink == null) return;

    // Create a Dalvik-owned jstring from the JRE string via UTF-16 copy.
    const d_str = jni.crossVmString(jre_env, jre_str, d_env);
    if (d_str == null or jni.hasExc(d_env)) {
        _ = checkExcClear(d_env, "crossVmString(openLink)");
        if (d_str != null) jni.deleteLocal(d_env, d_str);
        return;
    }
    defer jni.deleteLocal(d_env, d_str);

    var args = [_]c.jvalue{.{ .l = d_str }};
    jni.t(d_env).CallStaticVoidMethodA.?(d_env, class_bridge, method_OpenLink, &args);
    _ = checkExcClear(d_env, "openLink");
}

export fn Java_net_java_openjdk_cacio_ctc_CTCDesktopPeer_openFile(env: [*c]c.JNIEnv, cls: c.jclass, filePath: c.jstring) callconv(.c) void {
    _ = cls;
    openLinkFromJre(env, filePath);
}

export fn Java_net_java_openjdk_cacio_ctc_CTCDesktopPeer_openUri(env: [*c]c.JNIEnv, cls: c.jclass, uri: c.jstring) callconv(.c) void {
    _ = cls;
    openLinkFromJre(env, uri);
}

export fn Java_sun_awt_peer_cacio_H2CO3LauncherClipboard_clipboardCopy(env: [*c]c.JNIEnv, cls: c.jclass, str: c.jstring) callconv(.c) void {
    _ = cls;
    if (env == null or str == null) return;

    // Convert to an owned NUL-terminated UTF-8 C string in native heap, pass to plain C ABI
    // function of libh2co3_launcher (which creates its own Dalvik string internally), then free.
    var len: usize = 0;
    const cstr = jni.javaStringToUtf8Alloc(env, str, &len);
    if (cstr == null) {
        _ = checkExcClear(env, "javaStringToUtf8Alloc");
        return;
    }
    defer c.free(cstr);
    abi.h2co3LauncherSetPrimaryClipString(cstr);
}

fn nQuerySystemClipboardImpl(env: [*c]c.JNIEnv, clazz: c.jclass) void {
    if (env == null) return;
    // Cache JRE CTCClipboard callback target while we have a valid JRE env + clazz.
    _ = ensureClipboardCache(env, clazz);

    var dsc = getDalvikEnvScope();
    defer dsc.deinit();
    if (!dsc.ok or dsc.env == null) {
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Dalvik VM unavailable for querySystemClipboard", .{});
        return;
    }
    const d_env = dsc.env;
    if (!ensureBridgeCache(d_env)) return;
    if (class_bridge == null or method_QuerySystemClipboard == null) return;

    jni.t(d_env).CallStaticVoidMethodA.?(d_env, class_bridge, method_QuerySystemClipboard, null);
    _ = checkExcClear(d_env, "querySystemClipboard");
}

fn nPutClipboardDataImpl(env: [*c]c.JNIEnv, clazz: c.jclass, data: c.jstring, mime: c.jstring) void {
    if (env == null) return;
    _ = ensureClipboardCache(env, clazz);

    var dsc = getDalvikEnvScope();
    defer dsc.deinit();
    if (!dsc.ok or dsc.env == null) {
        diag(log.ANDROID_LOG_ERROR, LOG_TAG, "Dalvik VM unavailable for putClipboardData", .{});
        return;
    }
    const d_env = dsc.env;
    if (!ensureBridgeCache(d_env)) return;
    if (class_bridge == null or method_PutClipboardData == null) return;

    const data_str: c.jstring = if (data != null) jni.crossVmString(env, data, d_env) else null;
    defer jni.deleteLocal(d_env, data_str);

    var mime_str: c.jstring = if (mime != null) jni.crossVmString(env, mime, d_env) else null;
    if (mime_str == null) {
        // Java putClipboardData switches on mimeType and would NPE on null.
        mime_str = jni.newJavaStringFromCString(d_env, "text/plain");
    }
    defer jni.deleteLocal(d_env, mime_str);

    _ = checkExcClear(env, "crossVmString src (putClipboardData)");
    if (checkExcClear(d_env, "crossVmString dst (putClipboardData)")) return;
    if (mime_str == null) return;

    var args = [_]c.jvalue{ .{ .l = data_str }, .{ .l = mime_str } };
    jni.t(d_env).CallStaticVoidMethodA.?(d_env, class_bridge, method_PutClipboardData, &args);
    _ = checkExcClear(d_env, "putClipboardData");
}

export fn Java_net_java_openjdk_cacio_ctc_CTCClipboard_nQuerySystemClipboard(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void {
    nQuerySystemClipboardImpl(env, cls);
}

export fn Java_net_java_openjdk_cacio_ctc_CTCClipboard_nPutClipboardData(env: [*c]c.JNIEnv, cls: c.jclass, clipboardData: c.jstring, clipboardDataMime: c.jstring) callconv(.c) void {
    nPutClipboardDataImpl(env, cls, clipboardData, clipboardDataMime);
}

export fn Java_com_github_caciocavallosilano_cacio_ctc_CTCClipboard_nQuerySystemClipboard(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void {
    nQuerySystemClipboardImpl(env, cls);
}

export fn Java_com_github_caciocavallosilano_cacio_ctc_CTCClipboard_nPutClipboardData(env: [*c]c.JNIEnv, cls: c.jclass, clipboardData: c.jstring, clipboardDataMime: c.jstring) callconv(.c) void {
    nPutClipboardDataImpl(env, cls, clipboardData, clipboardDataMime);
}

fn copyRgbPixels(dalvik_env: [*c]c.JNIEnv, jre_env: [*c]c.JNIEnv, jre_arr: c.jintArray, dst_arr: c.jintArray, len: c.jsize) bool {
    const src: [*c]c.jint = jni.t(jre_env).GetIntArrayElements.?(jre_env, jre_arr, null);
    if (src == null) {
        _ = checkExcClear(jre_env, "GetIntArrayElements");
        return false;
    }
    // Read-only: JNI_ABORT avoids writing pixels back into the JRE array.
    defer jni.t(jre_env).ReleaseIntArrayElements.?(jre_env, jre_arr, src, c.JNI_ABORT);

    // Pure native memory copy from src into Dalvik-owned dst_arr created on caller's env.
    jni.t(dalvik_env).SetIntArrayRegion.?(dalvik_env, dst_arr, 0, len, src);
    if (checkExcClear(dalvik_env, "SetIntArrayRegion")) return false;
    return true;
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_renderAWTScreenFrame(env: [*c]c.JNIEnv, thiz: c.jobject) callconv(.c) c.jintArray {
    _ = thiz;
    if (env == null) return null;

    var rsc = getRuntimeEnvScope();
    defer rsc.deinit();
    if (!rsc.ok or rsc.env == null) return null;
    const r_env = rsc.env;

    if (!ensureScreenCache(r_env)) return null;
    const cls_screen = screen_cache.cls;
    const m_get_rgb = screen_cache.method;
    if (cls_screen == null or m_get_rgb == null) return null;

    // Scope all JRE local refs so PopLocalFrame runs before rsc.deinit() (LIFO).
    if (jni.t(r_env).PushLocalFrame.?(r_env, 16) != 0) {
        _ = checkExcClear(r_env, "PushLocalFrame");
        return null;
    }
    defer _ = jni.t(r_env).PopLocalFrame.?(r_env, null);

    const jreRgbArray: c.jintArray = jni.t(r_env).CallStaticObjectMethodA.?(r_env, cls_screen, m_get_rgb, null);
    if (checkExcClear(r_env, "getCurrentScreenRGB") or jreRgbArray == null) return null;

    const len: c.jsize = jni.arrayLength(r_env, jreRgbArray);
    // Java caller calls rgbArrayBitmap.setPixels(rgbArray, 0, 1280, 0, 0, 1280, 720), which
    // throws IllegalArgumentException if the array is smaller than 1280*720. Skip bad frames.
    if (len < MIN_FRAME_PIXELS) return null;

    // Create the returned array directly on the caller's Dalvik env (local ref owned by caller frame).
    const androidRgbArray: c.jintArray = jni.t(env).NewIntArray.?(env, len);
    if (androidRgbArray == null) {
        _ = checkExcClear(env, "NewIntArray");
        return null;
    }

    if (!copyRgbPixels(env, r_env, jreRgbArray, androidRgbArray, len)) {
        jni.deleteLocal(env, androidRgbArray);
        return null;
    }
    return androidRgbArray;
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_nativeSendData(env: [*c]c.JNIEnv, cls: c.jclass, type_: c.jint, v1: c.jint, v2: c.jint, v3: c.jint, v4: c.jint) callconv(.c) void {
    _ = env;
    _ = cls;

    var rsc = getRuntimeEnvScope();
    defer rsc.deinit();
    if (!rsc.ok or rsc.env == null) return;
    const r_env = rsc.env;

    if (!ensureInputCache(r_env)) return;
    if (input_cache.cls == null or input_cache.method == null) return;

    // Keep original parameter order passed by AWTInput/nativeSendData(type, i1, i2, i3, i4).
    var args = [_]c.jvalue{
        .{ .i = type_ },
        .{ .i = v1 },
        .{ .i = v2 },
        .{ .i = v3 },
        .{ .i = v4 },
    };
    jni.t(r_env).CallStaticVoidMethodA.?(r_env, input_cache.cls, input_cache.method, &args);
    _ = checkExcClear(r_env, "receiveData");
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_nativeClipboardReceived(env: [*c]c.JNIEnv, cls: c.jclass, data: c.jstring, mime: c.jstring) callconv(.c) void {
    _ = cls;
    if (env == null) return;

    lockState();
    const clip_ready = clipboard_cache.cls != null and clipboard_cache.method != null;
    unlockState();
    if (!clip_ready) return;

    var rsc = getRuntimeEnvScope();
    defer rsc.deinit();
    if (!rsc.ok or rsc.env == null) return;
    const r_env = rsc.env;
    if (clipboard_cache.cls == null or clipboard_cache.method == null) return;

    // Copy Dalvik strings into JRE via UTF-16 NewString on the current thread's JRE JNIEnv.
    const r_data: c.jstring = if (data != null) jni.crossVmString(env, data, r_env) else null;
    defer jni.deleteLocal(r_env, r_data);
    const r_mime: c.jstring = if (mime != null) jni.crossVmString(env, mime, r_env) else null;
    defer jni.deleteLocal(r_env, r_mime);

    if (checkExcClear(r_env, "crossVmString(nativeClipboardReceived)")) return;
    _ = checkExcClear(env, "crossVmString(src nativeClipboardReceived)");

    var args = [_]c.jvalue{ .{ .l = r_data }, .{ .l = r_mime } };
    jni.t(r_env).CallStaticVoidMethodA.?(r_env, clipboard_cache.cls, clipboard_cache.method, &args);
    _ = checkExcClear(r_env, "systemClipboardDataReceived");
}

export fn Java_org_koishi_launcher_h2co3launcher_bridge_H2CO3LauncherBridge_nativeMoveWindow(env: [*c]c.JNIEnv, cls: c.jclass, x: c.jint, y: c.jint) callconv(.c) void {
    _ = env;
    _ = cls;

    var rsc = getRuntimeEnvScope();
    defer rsc.deinit();
    if (!rsc.ok or rsc.env == null) return;
    const r_env = rsc.env;

    if (!ensureFrameCache(r_env)) return;
    if (class_Frame == null or class_Rectangle == null or method_GetFrames == null or
        method_GetBounds == null or method_SetBounds == null or constructor_Rectangle == null or
        field_x == null or field_y == null) return;

    if (jni.t(r_env).PushLocalFrame.?(r_env, 64) != 0) {
        _ = checkExcClear(r_env, "PushLocalFrame(nativeMoveWindow)");
        return;
    }
    defer _ = jni.t(r_env).PopLocalFrame.?(r_env, null);

    const rectangle = jni.t(r_env).NewObjectA.?(r_env, class_Rectangle, constructor_Rectangle, null);
    if (checkExcClear(r_env, "new Rectangle") or rectangle == null) return;

    const frames = jni.t(r_env).CallStaticObjectMethodA.?(r_env, class_Frame, method_GetFrames, null);
    if (checkExcClear(r_env, "Frame.getFrames") or frames == null) return;

    const count: c.jsize = jni.t(r_env).GetArrayLength.?(r_env, frames);
    if (checkExcClear(r_env, "GetArrayLength(frames)") or count <= 0) return;
    const limit: c.jsize = @min(count, 65536);

    var i: c.jsize = 0;
    while (i < limit) : (i += 1) {
        const frame = jni.t(r_env).GetObjectArrayElement.?(r_env, frames, i);
        if (frame == null) {
            if (checkExcClear(r_env, "GetObjectArrayElement")) break;
            continue;
        }
        // Executed at the end of each loop iteration (including continue).
        defer jni.deleteLocal(r_env, frame);

        var bounds_args = [_]c.jvalue{.{ .l = rectangle }};
        _ = jni.t(r_env).CallObjectMethodA.?(r_env, frame, method_GetBounds, &bounds_args);
        if (checkExcClear(r_env, "getBounds")) continue;

        const bx: c.jint = jni.t(r_env).GetIntField.?(r_env, rectangle, field_x);
        const by: c.jint = jni.t(r_env).GetIntField.?(r_env, rectangle, field_y);
        if (checkExcClear(r_env, "GetIntField")) continue;

        jni.t(r_env).SetIntField.?(r_env, rectangle, field_x, bx +% x);
        jni.t(r_env).SetIntField.?(r_env, rectangle, field_y, by +% y);
        if (checkExcClear(r_env, "SetIntField")) continue;

        var set_args = [_]c.jvalue{.{ .l = rectangle }};
        jni.t(r_env).CallVoidMethodA.?(r_env, frame, method_SetBounds, &set_args);
        if (checkExcClear(r_env, "setBounds")) continue;
    }
}
