//! Cross-compile-only semantic check for common helpers (built by `zig build check-common`).
const c = @import("c");
const common = @import("common");

export fn h2co3CommonCompileCheck(env: [*c]c.JNIEnv, vm: [*c]c.JavaVM, js: c.jstring) c.jint {
    _ = common.abi.ShiftMask;
    _ = @offsetOf(common.abi.H2CO3LauncherInternal, "class_H2CO3LauncherBridge");
    _ = @offsetOf(common.abi.H2CO3LauncherInternal, "android_jvm");
    _ = @offsetOf(common.abi.H2CO3LauncherInternal, "fps");
    _ = @sizeOf(common.abi.H2CO3LauncherEvent);

    var sc = common.jni.AttachScope.init(vm);
    defer sc.deinit();
    const e = if (env != null) env else sc.env;
    if (e == null) return -1;

    const cls = common.jni.findClass(e, "java/lang/String");
    if (cls == null) return -2;
    defer common.jni.deleteLocal(e, cls);
    const mid = common.jni.getMethod(e, cls, "length", "()I");
    if (mid == null) return -3;
    var args = [_]c.jvalue{.{ .i = 0 }};
    _ = common.jni.t(e).CallIntMethodA.?(e, cls, mid, &args);

    const copied = common.jni.crossVmString(e, js, e);
    common.jni.deleteLocal(e, copied);
    const made = common.jni.utf8BytesToJavaString(e, "test 😀");
    defer common.jni.deleteLocal(e, made);
    var ulen: usize = 0;
    const cstr = common.jni.javaStringToUtf8Alloc(e, made, &ulen);
    if (cstr != null) c.free(cstr);
    common.log.logcat(common.log.ANDROID_LOG_INFO, "H2CO3Common", "check ulen={d}", .{ulen});
    return common.jni.arrayLength(e, null);
}
