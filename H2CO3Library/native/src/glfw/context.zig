//! Shared context configuration validation, make-current and GL context attribute queries.
const std = @import("std");
const st = @import("state.zig");
const c = st.c;
const K = st.K;
const gt = st.gt;

const GL_VERSION: c_uint = 0x1F02;
const GL_EXTENSIONS: c_uint = 0x1F03;
const GL_NUM_EXTENSIONS: c_uint = 0x821D;
const GL_CONTEXT_FLAGS: c_uint = 0x821E;
const GL_CONTEXT_FLAG_FORWARD_COMPATIBLE_BIT: c_int = 0x0001;
const GL_CONTEXT_FLAG_DEBUG_BIT: c_int = 0x0002;
const GL_CONTEXT_FLAG_NO_ERROR_BIT_KHR: c_int = 0x0008;
const GL_CONTEXT_PROFILE_MASK: c_uint = 0x9126;
const GL_CONTEXT_COMPATIBILITY_PROFILE_BIT: c_int = 0x0002;
const GL_CONTEXT_CORE_PROFILE_BIT: c_int = 0x0001;
const GL_RESET_NOTIFICATION_STRATEGY_ARB: c_uint = 0x8256;
const GL_LOSE_CONTEXT_ON_RESET_ARB: c_int = 0x8252;
const GL_NO_RESET_NOTIFICATION_ARB: c_int = 0x8261;
const GL_CONTEXT_RELEASE_BEHAVIOR: c_uint = 0x82FB;
const GL_CONTEXT_RELEASE_BEHAVIOR_FLUSH: c_int = 0x82FC;

const GetIntegervFn = fn (c_uint, [*c]c_int) callconv(.c) void;
const GetStringFn = fn (c_uint) callconv(.c) [*c]const u8;
const GetStringiFn = fn (c_uint, c_uint) callconv(.c) [*c]const u8;

pub fn isValidContextConfig(cfg: *const st.ContextConfig) bool {
    if (cfg.share) |share| {
        if (cfg.client == K.GLFW_NO_API or share.ctx.client == K.GLFW_NO_API) {
            st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Context sharing requires contexts for both windows");
            return false;
        }
    }

    if (cfg.source != K.GLFW_NATIVE_CONTEXT_API and
        cfg.source != K.GLFW_EGL_CONTEXT_API and
        cfg.source != K.GLFW_OSMESA_CONTEXT_API)
    {
        st.setError(K.GLFW_INVALID_ENUM, "Invalid context creation API");
        return false;
    }

    if (cfg.client != K.GLFW_NO_API and
        cfg.client != K.GLFW_OPENGL_API and
        cfg.client != K.GLFW_OPENGL_ES_API)
    {
        st.setError(K.GLFW_INVALID_ENUM, "Invalid client API");
        return false;
    }

    if (cfg.client == K.GLFW_OPENGL_API) {
        if (cfg.major < 1 or cfg.minor < 0 or
            (cfg.major == 1 and cfg.minor > 5) or
            (cfg.major == 2 and cfg.minor > 1) or
            (cfg.major == 3 and cfg.minor > 3))
        {
            st.setError(K.GLFW_INVALID_VALUE, "Invalid OpenGL version");
            return false;
        }

        if (cfg.profile != K.GLFW_OPENGL_ANY_PROFILE) {
            if (cfg.profile != K.GLFW_OPENGL_CORE_PROFILE and
                cfg.profile != K.GLFW_OPENGL_COMPAT_PROFILE)
            {
                st.setError(K.GLFW_INVALID_ENUM, "Invalid OpenGL profile");
                return false;
            }
            if (cfg.major <= 2 or (cfg.major == 3 and cfg.minor < 2)) {
                st.setError(K.GLFW_INVALID_VALUE, "Context profiles are only defined for OpenGL version 3.2 and above");
                return false;
            }
        }

        if (cfg.forward != 0 and cfg.major <= 2) {
            st.setError(K.GLFW_INVALID_VALUE, "Forward-compatibility is only defined for OpenGL version 3.0 and above");
            return false;
        }
    } else if (cfg.client == K.GLFW_OPENGL_ES_API) {
        if (cfg.major < 1 or cfg.minor < 0 or
            (cfg.major == 1 and cfg.minor > 1) or
            (cfg.major == 2 and cfg.minor > 0))
        {
            st.setError(K.GLFW_INVALID_VALUE, "Invalid OpenGL ES version");
            return false;
        }
    }

    if (cfg.robustness != K.GLFW_NO_ROBUSTNESS and
        cfg.robustness != K.GLFW_NO_RESET_NOTIFICATION and
        cfg.robustness != K.GLFW_LOSE_CONTEXT_ON_RESET)
    {
        st.setError(K.GLFW_INVALID_ENUM, "Invalid context robustness mode");
        return false;
    }

    if (cfg.release != K.GLFW_ANY_RELEASE_BEHAVIOR and
        cfg.release != K.GLFW_RELEASE_BEHAVIOR_FLUSH and
        cfg.release != K.GLFW_RELEASE_BEHAVIOR_NONE)
    {
        st.setError(K.GLFW_INVALID_ENUM, "Invalid context release behavior");
        return false;
    }

    return true;
}

pub fn makeContextCurrentInternal(w: ?*st.Window) void {
    if (w) |win| {
        if (win.ctx.client == K.GLFW_NO_API) {
            st.setError(K.GLFW_NO_WINDOW_CONTEXT, "Cannot make current with a window that has no OpenGL or OpenGL ES context");
            return;
        }
    }

    const previous = st.getCurrentWindow();
    if (previous != null and (w == null or w.?.ctx.source != previous.?.ctx.source)) {
        if (previous.?.ctx.makeCurrent) |mc| mc(null);
    }

    if (w) |win| {
        if (win.ctx.makeCurrent) |mc| {
            mc(win);
        } else {
            st.setCurrentWindow(win);
        }
    } else {
        st.setCurrentWindow(null);
    }
}

pub fn queryGLExtensionWith(w: ?*st.Window, ext: []const u8) c_int {
    if (ext.len == 0) return K.GLFW_FALSE;
    const win = w orelse return K.GLFW_FALSE;

    if (win.ctx.major >= 3 and win.ctx.GetStringi != null and win.ctx.GetIntegerv != null) {
        var count: c_int = 0;
        win.ctx.GetIntegerv.?(GL_NUM_EXTENSIONS, &count);
        if (count > 0 and count < 65536) {
            const ucount: c_uint = @intCast(count);
            var i: c_uint = 0;
            while (i < ucount) : (i += 1) {
                const s = win.ctx.GetStringi.?(GL_EXTENSIONS, i);
                if (s != null) {
                    const span = std.mem.span(s);
                    if (std.mem.eql(u8, span, ext)) return K.GLFW_TRUE;
                }
            }
        }
    }

    if (win.ctx.GetString) |gs| {
        const exts = gs(GL_EXTENSIONS);
        if (exts != null) {
            if (st.extensionInString(ext, exts)) return K.GLFW_TRUE;
        }
    }

    return K.GLFW_FALSE;
}

pub fn queryGLExtension(ext: [*c]const u8) c_int {
    if (ext == null or ext[0] == 0) return K.GLFW_FALSE;
    return queryGLExtensionWith(st.getCurrentWindow(), std.mem.span(ext));
}

fn parseNumber(s: []const u8, idx: *usize) ?c_int {
    var val: c_int = 0;
    var any = false;
    while (idx.* < s.len and s[idx.*] >= '0' and s[idx.*] <= '9') {
        any = true;
        const digit: c_int = s[idx.*] - '0';
        val = std.math.mul(c_int, val, 10) catch 100000;
        val = std.math.add(c_int, val, digit) catch 100000;
        if (val > 100000) val = 100000;
        idx.* += 1;
    }
    if (!any) return null;
    return val;
}

pub fn refreshContextAttribs(w: *st.Window, cfg: *const st.ContextConfig) bool {
    w.ctx.source = cfg.source;
    w.ctx.client = K.GLFW_OPENGL_API;
    w.ctx.major = 0;
    w.ctx.minor = 0;
    w.ctx.revision = 0;
    w.ctx.forward = 0;
    w.ctx.debug = 0;
    w.ctx.noerror = 0;
    w.ctx.profile = 0;

    const previous = st.getCurrentWindow();
    makeContextCurrentInternal(w);
    // Ensure queries below see the target window even if a backend omitted TLS update.
    if (st.getCurrentWindow() != w and w.ctx.client != K.GLFW_NO_API) {
        st.setCurrentWindow(w);
    }

    const gpa = w.ctx.getProcAddress orelse {
        st.setError(K.GLFW_PLATFORM_ERROR, "Entry point retrieval is broken");
        makeContextCurrentInternal(previous);
        return false;
    };

    const gi_raw = gpa("glGetIntegerv") orelse {
        st.setError(K.GLFW_PLATFORM_ERROR, "Entry point retrieval is broken");
        makeContextCurrentInternal(previous);
        return false;
    };
    const gs_raw = gpa("glGetString") orelse {
        st.setError(K.GLFW_PLATFORM_ERROR, "Entry point retrieval is broken");
        makeContextCurrentInternal(previous);
        return false;
    };
    const gi: *const GetIntegervFn = @ptrCast(gi_raw);
    const gs: *const GetStringFn = @ptrCast(gs_raw);
    w.ctx.GetIntegerv = gi;
    w.ctx.GetString = gs;

    const vptr = gs(GL_VERSION);
    if (vptr == null) {
        st.setError(K.GLFW_PLATFORM_ERROR, if (cfg.client == K.GLFW_OPENGL_API) "OpenGL version string retrieval is broken" else "OpenGL ES version string retrieval is broken");
        makeContextCurrentInternal(previous);
        return false;
    }

    var ver_span = std.mem.span(vptr);
    const prefixes = [_][]const u8{ "OpenGL ES-CM ", "OpenGL ES-CL ", "OpenGL ES " };
    for (prefixes) |p| {
        if (std.mem.startsWith(u8, ver_span, p)) {
            ver_span = ver_span[p.len..];
            w.ctx.client = K.GLFW_OPENGL_ES_API;
            break;
        }
    }

    var pos: usize = 0;
    const major = parseNumber(ver_span, &pos) orelse {
        st.setError(K.GLFW_PLATFORM_ERROR, if (w.ctx.client == K.GLFW_OPENGL_API) "No version found in OpenGL version string" else "No version found in OpenGL ES version string");
        makeContextCurrentInternal(previous);
        return false;
    };
    w.ctx.major = major;
    if (pos < ver_span.len and ver_span[pos] == '.') {
        pos += 1;
        if (parseNumber(ver_span, &pos)) |mn| w.ctx.minor = mn;
        if (pos < ver_span.len and ver_span[pos] == '.') {
            pos += 1;
            if (parseNumber(ver_span, &pos)) |rv| w.ctx.revision = rv;
        }
    }

    if (w.ctx.major >= 3) {
        const gsi_raw = gpa("glGetStringi") orelse {
            st.setError(K.GLFW_PLATFORM_ERROR, "Entry point retrieval is broken");
            makeContextCurrentInternal(previous);
            return false;
        };
        w.ctx.GetStringi = @ptrCast(gsi_raw);
    } else {
        w.ctx.GetStringi = null;
    }

    if (w.ctx.client == K.GLFW_OPENGL_API) {
        if (w.ctx.major >= 3) {
            var flags: c_int = 0;
            gi(GL_CONTEXT_FLAGS, &flags);
            if ((flags & GL_CONTEXT_FLAG_FORWARD_COMPATIBLE_BIT) != 0) w.ctx.forward = K.GLFW_TRUE;
            if ((flags & GL_CONTEXT_FLAG_DEBUG_BIT) != 0) {
                w.ctx.debug = K.GLFW_TRUE;
            } else if (cfg.debug != 0 and queryGLExtensionWith(w, "GL_ARB_debug_output") != 0) {
                w.ctx.debug = K.GLFW_TRUE;
            }
            if ((flags & GL_CONTEXT_FLAG_NO_ERROR_BIT_KHR) != 0) w.ctx.noerror = K.GLFW_TRUE;
        }

        if (w.ctx.major >= 4 or (w.ctx.major == 3 and w.ctx.minor >= 2)) {
            var mask: c_int = 0;
            gi(GL_CONTEXT_PROFILE_MASK, &mask);
            if ((mask & GL_CONTEXT_COMPATIBILITY_PROFILE_BIT) != 0) {
                w.ctx.profile = K.GLFW_OPENGL_COMPAT_PROFILE;
            } else if ((mask & GL_CONTEXT_CORE_PROFILE_BIT) != 0) {
                w.ctx.profile = K.GLFW_OPENGL_CORE_PROFILE;
            } else if (queryGLExtensionWith(w, "GL_ARB_compatibility") != 0) {
                w.ctx.profile = K.GLFW_OPENGL_COMPAT_PROFILE;
            }
        }

        if (queryGLExtensionWith(w, "GL_ARB_robustness") != 0) {
            var strategy: c_int = 0;
            gi(GL_RESET_NOTIFICATION_STRATEGY_ARB, &strategy);
            if (strategy == GL_LOSE_CONTEXT_ON_RESET_ARB) {
                w.ctx.robustness = K.GLFW_LOSE_CONTEXT_ON_RESET;
            } else if (strategy == GL_NO_RESET_NOTIFICATION_ARB) {
                w.ctx.robustness = K.GLFW_NO_RESET_NOTIFICATION;
            }
        }

        if (queryGLExtensionWith(w, "GL_ARB_context_flush_control") != 0) {
            var behavior: c_int = 0;
            gi(GL_CONTEXT_RELEASE_BEHAVIOR, &behavior);
            if (behavior == GL_CONTEXT_RELEASE_BEHAVIOR_FLUSH) {
                w.ctx.release = K.GLFW_RELEASE_BEHAVIOR_FLUSH;
            } else {
                w.ctx.release = K.GLFW_RELEASE_BEHAVIOR_NONE;
            }
        }
    }

    makeContextCurrentInternal(previous);
    if (previous == null) st.setCurrentWindow(null);
    return true;
}
