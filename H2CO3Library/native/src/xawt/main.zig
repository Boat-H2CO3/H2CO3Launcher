//! Headless replacement libawt_xawt.so for Cacio-based AWT on Android.
//! Pure Zig implementation exporting the exact 34 JNI symbols expected by JRE classes.
const c = @import("c");

fn noop2(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void {
    _ = env;
    _ = cls;
}

comptime {
    _ = noop2;
}

export fn Java_java_awt_AWTEvent_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Button_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Component_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Container_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Checkbox_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Cursor_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Dialog_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Event_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_FileDialog_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Frame_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Insets_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_KeyboardFocusManager_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Menu_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_MenuComponent_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_MenuItem_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Scrollbar_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_ScrollPane_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_TextArea_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_TextField_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_TrayIcon_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_Window_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_event_InputEvent_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }
export fn Java_java_awt_event_KeyEvent_initIDs(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void { noop2(env, cls); }

export fn Java_java_awt_Cursor_finalizeImpl(env: [*c]c.JNIEnv, cls: c.jclass, pData: c.jlong) callconv(.c) void {
    _ = env;
    _ = cls;
    _ = pData;
}

/// Intentional headless no-op: AWTEvent.setSource() already writes EventObject.source on the
/// Java side before invoking this native callback with the new ComponentPeer; there is no
/// native X11 peer state to update in our headless shim.
export fn Java_java_awt_AWTEvent_nativeSetSource(env: [*c]c.JNIEnv, self_obj: c.jobject, peer: c.jobject) callconv(.c) void {
    _ = env;
    _ = self_obj;
    _ = peer;
}

export fn Java_sun_awt_SunToolkit_closeSplashScreen(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) void {
    noop2(env, cls);
}

export fn Java_sun_awt_UNIXToolkit_check_1gtk(env: [*c]c.JNIEnv, cls: c.jclass, version: c.jint) callconv(.c) c.jboolean {
    _ = env;
    _ = cls;
    _ = version;
    return c.JNI_FALSE;
}

export fn Java_sun_awt_UNIXToolkit_get_1gtk_1version(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) c.jint {
    _ = env;
    _ = cls;
    return 1;
}

export fn Java_sun_awt_UNIXToolkit_gtkCheckVersionImpl(env: [*c]c.JNIEnv, self_obj: c.jobject, major: c.jint, minor: c.jint, micro: c.jint) callconv(.c) c.jboolean {
    _ = env;
    _ = self_obj;
    _ = major;
    _ = minor;
    _ = micro;
    return c.JNI_FALSE;
}

export fn Java_sun_awt_UNIXToolkit_load_1gtk(env: [*c]c.JNIEnv, cls: c.jclass, version: c.jint, verbose: c.jboolean) callconv(.c) c.jboolean {
    _ = env;
    _ = cls;
    _ = version;
    _ = verbose;
    return c.JNI_FALSE;
}

export fn Java_sun_awt_UNIXToolkit_load_1gtk_1icon(env: [*c]c.JNIEnv, self_obj: c.jobject, filename: c.jstring) callconv(.c) c.jboolean {
    _ = env;
    _ = self_obj;
    _ = filename;
    return c.JNI_FALSE;
}

export fn Java_sun_awt_UNIXToolkit_load_1stock_1icon(env: [*c]c.JNIEnv, self_obj: c.jobject, widget_type: c.jint, stock_id: c.jstring, icon_size: c.jint, text_direction: c.jint, detail: c.jstring) callconv(.c) c.jboolean {
    _ = env;
    _ = self_obj;
    _ = widget_type;
    _ = stock_id;
    _ = icon_size;
    _ = text_direction;
    _ = detail;
    return c.JNI_FALSE;
}

export fn Java_sun_awt_UNIXToolkit_nativeSync(env: [*c]c.JNIEnv, self_obj: c.jobject) callconv(.c) void {
    _ = env;
    _ = self_obj;
}

export fn Java_sun_awt_UNIXToolkit_unload_1gtk(env: [*c]c.JNIEnv, cls: c.jclass) callconv(.c) c.jboolean {
    _ = env;
    _ = cls;
    return c.JNI_FALSE;
}
