//! libzrender.so — ZRender: direct native OpenGL ES renderer backend for LWJGL/GLFW.
//!
//! Exposes a desktop-GL-3.3-looking entry-point surface to LWJGL (`GL.create()` via
//! `glXGetProcAddress` + `dlsym`), while delegating almost all real work directly to the
//! phone's native `libGLESv3.so` driver. Only functions whose semantics differ between
//! desktop GL 3.3 and native GLES 3.0/3.1+ (or that are missing on GLES) are wrapped/shimmed.
//!
//! Anti-recursion rule: NEVER call a bare `gl*` symbol from inside this library. All native
//! GL calls go through cached pointers resolved with `dlsym` on a `libGLESv3.so` handle.

const std = @import("std");
const c = @import("c");
const glsl = @import("glsl.zig");

// ------------------------- GL / EGL constants -------------------------
const GL_VENDOR: c_uint = 0x1F00;
const GL_RENDERER: c_uint = 0x1F01;
const GL_VERSION: c_uint = 0x1F02;
const GL_EXTENSIONS: c_uint = 0x1F03;
const GL_SHADING_LANGUAGE_VERSION: c_uint = 0x8B8C;
const GL_MAJOR_VERSION: c_uint = 0x821B;
const GL_MINOR_VERSION: c_uint = 0x821C;
const GL_NUM_EXTENSIONS: c_uint = 0x821D;
const GL_CONTEXT_FLAGS: c_uint = 0x821E;
const GL_CONTEXT_PROFILE_MASK: c_uint = 0x9126;

const GL_TEXTURE_2D: c_uint = 0x0DE1;
const GL_TEXTURE_BINDING_2D: c_uint = 0x8069;
const GL_TEXTURE_BUFFER: c_uint = 0x8C2A;
const GL_PROXY_TEXTURE_2D: c_uint = 0x8064;
const GL_ACTIVE_TEXTURE: c_uint = 0x84E0;

const GL_TEXTURE_WIDTH: c_uint = 4096;
const GL_TEXTURE_HEIGHT: c_uint = 4097;

const GL_PROGRAM_POINT_SIZE: c_uint = 0x8642;
const GL_FRAMEBUFFER_SRGB: c_uint = 0x8DB9;
const GL_TEXTURE_CUBE_MAP_SEAMLESS: c_uint = 0x884F;
const GL_COLOR_LOGIC_OP: c_uint = 0x0BF2; // 3058

const GL_TEXTURE_MAX_ANISOTROPY_EXT: c_uint = 0x84FE;
const GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT: c_uint = 0x84FF;
const GL_MAX_TEXTURE_SIZE: c_uint = 0x0D33;

const GL_R8I: c_int = 0x8231;
const GL_R8: c_int = 0x8229;
const GL_RGBA8: c_int = 0x8058;
const GL_RED_INTEGER: c_uint = 0x8D94;
const GL_RED: c_uint = 0x1903;
const GL_RGBA: c_uint = 0x1908;
const GL_BYTE: c_uint = 0x1400;
const GL_UNSIGNED_BYTE: c_uint = 0x1401;
const GL_DEPTH_COMPONENT: c_uint = 0x1902;
const GL_DEPTH_COMPONENT32: c_int = 0x81A7;
const GL_DEPTH_COMPONENT32F: c_int = 0x8CAC;
const GL_FLOAT: c_uint = 0x1406;
const GL_NEAREST: c_int = 0x2600;
const GL_TEXTURE_MIN_FILTER: c_uint = 0x2801;
const GL_TEXTURE_MAG_FILTER: c_uint = 0x2800;
const GL_TEXTURE_WRAP_S: c_uint = 0x2802;
const GL_TEXTURE_WRAP_T: c_uint = 0x2803;
const GL_CLAMP_TO_EDGE: c_int = 0x812F;

const GL_COPY_READ_BUFFER: c_uint = 0x8F36;
const GL_COPY_READ_BUFFER_BINDING: c_uint = 0x8F36;
const GL_BUFFER_SIZE: c_uint = 0x8764;
const GL_UNPACK_ALIGNMENT: c_uint = 0x0CF5;
const GL_MAP_READ_BIT: c_uint = 0x0001;
const GL_MAP_WRITE_BIT: c_uint = 0x0002;
const GL_ELEMENT_ARRAY_BUFFER: c_uint = 0x8893;
const GL_ELEMENT_ARRAY_BUFFER_BINDING: c_uint = 0x8895;

const GL_FRAMEBUFFER_BINDING: c_uint = 0x8CA6;
const GL_COLOR_ATTACHMENT0: c_uint = 0x8CE0;

const GL_QUERY_RESULT: c_uint = 0x8866;
const GL_QUERY_RESULT_AVAILABLE: c_uint = 0x8867;
const GL_TIME_ELAPSED: c_uint = 0x88BF;
const GL_SAMPLES_PASSED: c_uint = 0x8914;
const GL_ANY_SAMPLES_PASSED: c_uint = 0x8C2F;

// GLES 3.1 buffer targets not valid in GLES 3.0 contexts (MC uses 36663 SSBO target for TBO backing).
const GL_SHADER_STORAGE_BUFFER: c_uint = 0x90D3;

const GL_TRIANGLES: c_uint = 0x0004;
const GL_UNSIGNED_INT: c_uint = 0x1405;
const GL_UNSIGNED_SHORT: c_uint = 0x1403;
const GL_STREAM_DRAW: c_uint = 0x88E4;

// ------------------------- Logging -------------------------
fn logInfo(msg: [*:0]const u8) void {
    _ = c.__android_log_write(c.ANDROID_LOG_INFO, "ZRender", msg);
}

// ------------------------- Native GLESv3 function pointers -------------------------
const GetStringFn = fn (c_uint) callconv(.c) [*c]const u8;
const GetStringiFn = fn (c_uint, c_uint) callconv(.c) [*c]const u8;
const GetIntegervFn = fn (c_uint, [*c]c_int) callconv(.c) void;
const GetFloatvFn = fn (c_uint, [*c]f32) callconv(.c) void;
const GetErrorFn = fn () callconv(.c) c_uint;
const CapFn = fn (c_uint) callconv(.c) void;
const ClearDepthfFn = fn (f32) callconv(.c) void;
const DepthRangefFn = fn (f32, f32) callconv(.c) void;
const PixelStoreiFn = fn (c_uint, c_int) callconv(.c) void;
const BindTextureFn = fn (c_uint, c_uint) callconv(.c) void;
const GenTexturesFn = fn (c_int, [*c]c_uint) callconv(.c) void;
const DeleteTexturesFn = fn (c_int, [*c]const c_uint) callconv(.c) void;
const TexParameteriFn = fn (c_uint, c_uint, c_int) callconv(.c) void;
const TexParameterfFn = fn (c_uint, c_uint, f32) callconv(.c) void;
const TexImage2DFn = fn (c_uint, c_int, c_int, c_int, c_int, c_int, c_uint, c_uint, ?*const anyopaque) callconv(.c) void;
const TexSubImage2DFn = fn (c_uint, c_int, c_int, c_int, c_int, c_int, c_uint, c_uint, ?*const anyopaque) callconv(.c) void;
const GetTexLevelParameterivFn = fn (c_uint, c_int, c_uint, [*c]c_int) callconv(.c) void;
const DrawBuffersFn = fn (c_int, [*c]const c_uint) callconv(.c) void;
const ShaderSourceFn = fn (c_uint, c_int, [*c]const [*c]const u8, [*c]const c_int) callconv(.c) void;
const SamplerParameteriFn = fn (c_uint, c_uint, c_int) callconv(.c) void;
const SamplerParameterfFn = fn (c_uint, c_uint, f32) callconv(.c) void;
const BeginQueryFn = fn (c_uint, c_uint) callconv(.c) void;
const EndQueryFn = fn (c_uint) callconv(.c) void;
const DeleteQueriesFn = fn (c_int, [*c]const c_uint) callconv(.c) void;
const GetQueryObjectivFn = fn (c_uint, c_uint, [*c]c_int) callconv(.c) void;
const GetQueryObjectuivFn = fn (c_uint, c_uint, [*c]c_uint) callconv(.c) void;
const GetQueryObjecti64vFn = fn (c_uint, c_uint, [*c]i64) callconv(.c) void;
const GetQueryObjectui64vFn = fn (c_uint, c_uint, [*c]u64) callconv(.c) void;
const DrawElementsFn = fn (c_uint, c_int, c_uint, ?*const anyopaque) callconv(.c) void;
const DrawElementsInstancedFn = fn (c_uint, c_int, c_uint, ?*const anyopaque, c_int) callconv(.c) void;
const DrawElementsBaseVertexFn = fn (c_uint, c_int, c_uint, ?*const anyopaque, c_int) callconv(.c) void;
const DrawElementsInstancedBaseVertexFn = fn (c_uint, c_int, c_uint, ?*const anyopaque, c_int, c_int) callconv(.c) void;
const DrawArraysFn = fn (c_uint, c_int, c_int) callconv(.c) void;
const MapBufferRangeFn = fn (c_uint, isize, isize, c_uint) callconv(.c) ?*anyopaque;
const UnmapBufferFn = fn (c_uint) callconv(.c) u8;
const FlushMappedBufferRangeFn = fn (c_uint, isize, isize) callconv(.c) void;
const BindBufferFn = fn (c_uint, c_uint) callconv(.c) void;
const BufferDataFn = fn (c_uint, isize, ?*const anyopaque, c_uint) callconv(.c) void;
const BufferSubDataFn = fn (c_uint, isize, isize, ?*const anyopaque) callconv(.c) void;
const GetBufferParameterivFn = fn (c_uint, c_uint, [*c]c_int) callconv(.c) void;
const GenBuffersFn = fn (c_int, [*c]c_uint) callconv(.c) void;
const DeleteBuffersFn = fn (c_int, [*c]const c_uint) callconv(.c) void;
const VertexAttrib4fFn = fn (c_uint, f32, f32, f32, f32) callconv(.c) void;
const VertexAttribI4iFn = fn (c_uint, c_int, c_int, c_int, c_int) callconv(.c) void;
const VertexAttribI4uiFn = fn (c_uint, c_uint, c_uint, c_uint, c_uint) callconv(.c) void;
const GetVertexAttribfvFn = fn (c_uint, c_uint, [*c]f32) callconv(.c) void;
const GetActiveUniformFn = fn (c_uint, c_uint, c_int, [*c]c_int, [*c]c_int, [*c]c_uint, [*c]u8) callconv(.c) void;
const BindFragDataLocationIndexedFn = fn (c_uint, c_uint, c_uint) callconv(.c) void;

const Native = struct {
    glGetString: *const GetStringFn,
    glGetStringi: *const GetStringiFn,
    glGetIntegerv: *const GetIntegervFn,
    glGetFloatv: *const GetFloatvFn,
    glGetError: *const GetErrorFn,
    glEnable: *const CapFn,
    glDisable: *const CapFn,
    glClearDepthf: *const ClearDepthfFn,
    glDepthRangef: *const DepthRangefFn,
    glPixelStorei: *const PixelStoreiFn,
    glBindTexture: *const BindTextureFn,
    glGenTextures: *const GenTexturesFn,
    glDeleteTextures: *const DeleteTexturesFn,
    glTexParameteri: *const TexParameteriFn,
    glTexParameterf: *const TexParameterfFn,
    glTexImage2D: *const TexImage2DFn,
    glTexSubImage2D: *const TexSubImage2DFn,
    glGetTexLevelParameteriv: *const GetTexLevelParameterivFn,
    glDrawBuffers: *const DrawBuffersFn,
    glShaderSource: *const ShaderSourceFn,
    glSamplerParameteri: *const SamplerParameteriFn,
    glSamplerParameterf: *const SamplerParameterfFn,
    glBeginQuery: *const BeginQueryFn,
    glEndQuery: *const EndQueryFn,
    glDeleteQueries: *const DeleteQueriesFn,
    glGetQueryObjectuiv: *const GetQueryObjectuivFn,
    glGetQueryObjectiv: ?*const GetQueryObjectivFn,
    glGetQueryObjecti64v: ?*const GetQueryObjecti64vFn,
    glGetQueryObjectui64v: ?*const GetQueryObjectui64vFn,
    glDrawElements: *const DrawElementsFn,
    glDrawElementsInstanced: *const DrawElementsInstancedFn,
    glDrawElementsBaseVertex: ?*const DrawElementsBaseVertexFn,
    glDrawElementsInstancedBaseVertex: ?*const DrawElementsInstancedBaseVertexFn,
    glDrawArrays: *const DrawArraysFn,
    glMapBufferRange: *const MapBufferRangeFn,
    glUnmapBuffer: *const UnmapBufferFn,
    glFlushMappedBufferRange: *const FlushMappedBufferRangeFn,
    glBindBuffer: *const BindBufferFn,
    glBufferData: *const BufferDataFn,
    glBufferSubData: *const BufferSubDataFn,
    glGetBufferParameteriv: *const GetBufferParameterivFn,
    glGenBuffers: *const GenBuffersFn,
    glDeleteBuffers: *const DeleteBuffersFn,
    glVertexAttrib4f: *const VertexAttrib4fFn,
    glVertexAttribI4i: *const VertexAttribI4iFn,
    glVertexAttribI4ui: *const VertexAttribI4uiFn,
    glGetVertexAttribfv: *const GetVertexAttribfvFn,
    glGetActiveUniform: *const GetActiveUniformFn,
    glBindFragDataLocationIndexed: ?*const BindFragDataLocationIndexedFn,
};

var glesv3_handle: ?*anyopaque = null;
var N: Native = undefined;
var native_loaded = false;
var init_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);
var state_mutex: c.pthread_mutex_t = std.mem.zeroes(c.pthread_mutex_t);

fn dlsymOpt(comptime T: type, handle: ?*anyopaque, comptime name: [*:0]const u8) ?*const T {
    const p = c.dlsym(handle, name) orelse return null;
    return @ptrCast(@alignCast(p));
}

fn dlsymReq(comptime T: type, handle: ?*anyopaque, comptime name: [*:0]const u8) *const T {
    return dlsymOpt(T, handle, name) orelse @panic("zrender: required GLES symbol missing");
}

fn ensureNativeLoaded() void {
    if (@atomicLoad(bool, &native_loaded, .acquire)) return;
    _ = c.pthread_mutex_lock(&init_mutex);
    defer _ = c.pthread_mutex_unlock(&init_mutex);
    if (native_loaded) return;

    glesv3_handle = c.dlopen("libGLESv3.so", c.RTLD_NOW | c.RTLD_GLOBAL);
    if (glesv3_handle == null) {
        glesv3_handle = c.dlopen("libGLESv2.so", c.RTLD_NOW | c.RTLD_GLOBAL);
    }
    const h = glesv3_handle;
    N = .{
        .glGetString = dlsymReq(GetStringFn, h, "glGetString"),
        .glGetStringi = dlsymReq(GetStringiFn, h, "glGetStringi"),
        .glGetIntegerv = dlsymReq(GetIntegervFn, h, "glGetIntegerv"),
        .glGetFloatv = dlsymReq(GetFloatvFn, h, "glGetFloatv"),
        .glGetError = dlsymReq(GetErrorFn, h, "glGetError"),
        .glEnable = dlsymReq(CapFn, h, "glEnable"),
        .glDisable = dlsymReq(CapFn, h, "glDisable"),
        .glClearDepthf = dlsymReq(ClearDepthfFn, h, "glClearDepthf"),
        .glDepthRangef = dlsymReq(DepthRangefFn, h, "glDepthRangef"),
        .glPixelStorei = dlsymReq(PixelStoreiFn, h, "glPixelStorei"),
        .glBindTexture = dlsymReq(BindTextureFn, h, "glBindTexture"),
        .glGenTextures = dlsymReq(GenTexturesFn, h, "glGenTextures"),
        .glDeleteTextures = dlsymReq(DeleteTexturesFn, h, "glDeleteTextures"),
        .glTexParameteri = dlsymReq(TexParameteriFn, h, "glTexParameteri"),
        .glTexParameterf = dlsymReq(TexParameterfFn, h, "glTexParameterf"),
        .glTexImage2D = dlsymReq(TexImage2DFn, h, "glTexImage2D"),
        .glTexSubImage2D = dlsymReq(TexSubImage2DFn, h, "glTexSubImage2D"),
        .glGetTexLevelParameteriv = dlsymReq(GetTexLevelParameterivFn, h, "glGetTexLevelParameteriv"),
        .glDrawBuffers = dlsymReq(DrawBuffersFn, h, "glDrawBuffers"),
        .glShaderSource = dlsymReq(ShaderSourceFn, h, "glShaderSource"),
        .glSamplerParameteri = dlsymReq(SamplerParameteriFn, h, "glSamplerParameteri"),
        .glSamplerParameterf = dlsymReq(SamplerParameterfFn, h, "glSamplerParameterf"),
        .glBeginQuery = dlsymReq(BeginQueryFn, h, "glBeginQuery"),
        .glEndQuery = dlsymReq(EndQueryFn, h, "glEndQuery"),
        .glDeleteQueries = dlsymReq(DeleteQueriesFn, h, "glDeleteQueries"),
        .glGetQueryObjectuiv = dlsymReq(GetQueryObjectuivFn, h, "glGetQueryObjectuiv"),
        .glGetQueryObjectiv = dlsymOpt(GetQueryObjectivFn, h, "glGetQueryObjectiv"),
        .glGetQueryObjecti64v = dlsymOpt(GetQueryObjecti64vFn, h, "glGetQueryObjecti64v"),
        .glGetQueryObjectui64v = dlsymOpt(GetQueryObjectui64vFn, h, "glGetQueryObjectui64v"),
        .glDrawElements = dlsymReq(DrawElementsFn, h, "glDrawElements"),
        .glDrawElementsInstanced = dlsymReq(DrawElementsInstancedFn, h, "glDrawElementsInstanced"),
        .glDrawElementsBaseVertex = dlsymOpt(DrawElementsBaseVertexFn, h, "glDrawElementsBaseVertex"),
        .glDrawElementsInstancedBaseVertex = dlsymOpt(DrawElementsInstancedBaseVertexFn, h, "glDrawElementsInstancedBaseVertex"),
        .glDrawArrays = dlsymReq(DrawArraysFn, h, "glDrawArrays"),
        .glMapBufferRange = dlsymReq(MapBufferRangeFn, h, "glMapBufferRange"),
        .glUnmapBuffer = dlsymReq(UnmapBufferFn, h, "glUnmapBuffer"),
        .glFlushMappedBufferRange = dlsymReq(FlushMappedBufferRangeFn, h, "glFlushMappedBufferRange"),
        .glBindBuffer = dlsymReq(BindBufferFn, h, "glBindBuffer"),
        .glBufferData = dlsymReq(BufferDataFn, h, "glBufferData"),
        .glBufferSubData = dlsymReq(BufferSubDataFn, h, "glBufferSubData"),
        .glGetBufferParameteriv = dlsymReq(GetBufferParameterivFn, h, "glGetBufferParameteriv"),
        .glGenBuffers = dlsymReq(GenBuffersFn, h, "glGenBuffers"),
        .glDeleteBuffers = dlsymReq(DeleteBuffersFn, h, "glDeleteBuffers"),
        .glVertexAttrib4f = dlsymReq(VertexAttrib4fFn, h, "glVertexAttrib4f"),
        .glVertexAttribI4i = dlsymReq(VertexAttribI4iFn, h, "glVertexAttribI4i"),
        .glVertexAttribI4ui = dlsymReq(VertexAttribI4uiFn, h, "glVertexAttribI4ui"),
        .glGetVertexAttribfv = dlsymReq(GetVertexAttribfvFn, h, "glGetVertexAttribfv"),
        .glGetActiveUniform = dlsymReq(GetActiveUniformFn, h, "glGetActiveUniform"),
        .glBindFragDataLocationIndexed = dlsymOpt(BindFragDataLocationIndexedFn, h, "glBindFragDataLocationIndexed"),
    };
    @atomicStore(bool, &native_loaded, true, .release);
    logInfo("ZRender native GLESv3 entry points loaded");
}

// ------------------------- Context capability probe -------------------------
const MAX_TBO_SLOTS = 256;
const MAX_QUERIES = 1024;

const TboEntry = struct {
    used: bool = false,
    tbo_id: c_uint = 0,
    shadow_tex: c_uint = 0,
    src_buffer: c_uint = 0,
    internalformat: c_int = GL_R8I,
    tex_w: c_int = 256,
    tex_h: c_int = 1,
    format_id: c_int = 0, // highest unit_tbo generation / binding token to force draw-time bind
};

const QueryEntry = struct {
    used: bool = false,
    id: c_uint = 0,
    active: bool = false,
    start_ns: i64 = 0,
    elapsed_ns: i64 = 0,
};

var tbo_table: [MAX_TBO_SLOTS]TboEntry = std.mem.zeroes([MAX_TBO_SLOTS]TboEntry);
var unit_tbo: [128]c_uint = @splat(0); // current logical TBO id bound per texture unit
var query_table: [MAX_QUERIES]QueryEntry = std.mem.zeroes([MAX_QUERIES]QueryEntry);
var virtual_ssbo_buffer: c_uint = 0; // last glBindBuffer for virtual target on ES3.0 (unused, tracked via real 0x8F36)

var native_es_major: c_int = 3;
var native_es_minor: c_int = 0;
var native_max_tex_size: c_int = 16384;
var aniso_supported: bool = false;
var native_tbo_ok: bool = false;
var aniso_query_val: f32 = 1.0;

const TexBufferFn = fn (c_uint, c_uint, c_uint) callconv(.c) void;
const EglGetProcAddressFn = fn ([*c]const u8) callconv(.c) ?*anyopaque;
var native_tex_buffer_fn: ?*const TexBufferFn = null;
var tbo_shader_target: glsl.Target = .es300;
var eglGetProcAddressFn: ?*const EglGetProcAddressFn = null;

var proxy_w: c_int = 0;
var proxy_h: c_int = 0;

var base_vertex_probed: bool = false;
var base_vertex_native_ok: bool = false;
var scratch_ebo: c_uint = 0;
var scratch_buf: std.ArrayListUnmanaged(u8) = .empty;

var context_probed = false;
var probed_context: ?*anyopaque = null;
var eglGetCurrentContextFn: ?*const fn () callconv(.c) ?*anyopaque = null;

fn monotonicNs() i64 {
    var ts: c.struct_timespec = undefined;
    _ = c.clock_gettime(c.CLOCK_MONOTONIC, &ts);
    return @as(i64, @intCast(ts.tv_sec)) * 1_000_000_000 + @as(i64, @intCast(ts.tv_nsec));
}

fn drainErrors() void {
    ensureNativeLoaded();
    while (N.glGetError() != 0) {}
}

fn ensureEglGetProcAddress() void {
    if (eglGetProcAddressFn != null) return;
    const egl_lib = c.dlopen("libEGL.so", c.RTLD_NOW | c.RTLD_GLOBAL);
    if (egl_lib != null) {
        eglGetProcAddressFn = dlsymOpt(EglGetProcAddressFn, egl_lib, "eglGetProcAddress");
    }
}

fn resolveNativeGlProc(comptime T: type, comptime name: [*:0]const u8) ?*const T {
    if (dlsymOpt(T, glesv3_handle, name)) |p| return p;
    ensureEglGetProcAddress();
    if (eglGetProcAddressFn) |gp| {
        if (gp(name)) |p| return @ptrCast(@alignCast(p));
    }
    return null;
}

fn nativeHasExtension(name: []const u8) bool {
    // Query native driver directly through N.* (never our exported wrappers).
    var num_ext: c_int = 0;
    N.glGetIntegerv(GL_NUM_EXTENSIONS, &num_ext);
    if (num_ext > 0) {
        var i: c_uint = 0;
        while (i < @as(c_uint, @intCast(num_ext))) : (i += 1) {
            if (N.glGetStringi(GL_EXTENSIONS, i)) |eptr| {
                if (std.mem.eql(u8, std.mem.span(eptr), name)) return true;
            }
        }
    }
    // Fallback to space-separated glGetString(GL_EXTENSIONS).
    _ = N.glGetError();
    if (N.glGetString(GL_EXTENSIONS)) |all| {
        const slice = std.mem.span(all);
        if (std.mem.indexOf(u8, slice, name)) |pos| {
            const end = pos + name.len;
            const before_ok = pos == 0 or slice[pos - 1] == ' ';
            const after_ok = end == slice.len or slice[end] == ' ';
            if (before_ok and after_ok) return true;
        }
    }
    return false;
}

fn ensureContextProbed() void {
    ensureNativeLoaded();
    if (eglGetCurrentContextFn == null) {
        const egl_lib = c.dlopen("libEGL.so", c.RTLD_NOW | c.RTLD_GLOBAL);
        if (egl_lib != null) {
            eglGetCurrentContextFn = dlsymOpt(fn () callconv(.c) ?*anyopaque, egl_lib, "eglGetCurrentContext");
        }
    }
    const cur_ctx: ?*anyopaque = if (eglGetCurrentContextFn) |f| f() else null;
    if (context_probed and cur_ctx == probed_context) return;

    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    if (context_probed and cur_ctx == probed_context) return;

    native_es_major = 3;
    native_es_minor = 0;
    if (N.glGetString(GL_VERSION)) |vptr| {
        const vstr = std.mem.span(vptr);
        if (std.mem.indexOf(u8, vstr, "OpenGL ES ")) |idx| {
            const rest = vstr[idx + 10 ..];
            var it = std.mem.splitScalar(u8, rest, '.');
            if (it.next()) |maj_s| {
                var m_end: usize = 0;
                while (m_end < maj_s.len and maj_s[m_end] >= '0' and maj_s[m_end] <= '9') : (m_end += 1) {}
                if (m_end > 0) native_es_major = std.fmt.parseInt(c_int, maj_s[0..m_end], 10) catch 3;
            }
            if (it.next()) |min_s| {
                var n_end: usize = 0;
                while (n_end < min_s.len and min_s[n_end] >= '0' and min_s[n_end] <= '9') : (n_end += 1) {}
                if (n_end > 0) native_es_minor = std.fmt.parseInt(c_int, min_s[0..n_end], 10) catch 0;
            }
        }
    }

    native_max_tex_size = 16384;
    var max_sz: c_int = 0;
    N.glGetIntegerv(GL_MAX_TEXTURE_SIZE, &max_sz);
    if (max_sz > 0) native_max_tex_size = max_sz;

    // Detect anisotropy support without relying solely on extension string (some Android
    // drivers expose MAX_TEXTURE_MAX_ANISOTROPY_EXT without listing the EXT token).
    aniso_supported = false;
    var max_aniso: f32 = 1.0;
    _ = N.glGetError();
    N.glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, &max_aniso);
    if (N.glGetError() == 0 and max_aniso >= 2.0) {
        aniso_supported = true;
        aniso_query_val = max_aniso;
    } else {
        aniso_query_val = 1.0;
    }

    // TBO is core only in GLES 3.2 (GLSL ES 3.20). On GLES 3.1 it requires
    // GL_EXT_texture_buffer or GL_OES_texture_buffer both in GL and in GLSL.
    native_tex_buffer_fn = resolveNativeGlProc(TexBufferFn, "glTexBuffer");
    if (native_tex_buffer_fn == null) native_tex_buffer_fn = resolveNativeGlProc(TexBufferFn, "glTexBufferEXT");
    if (native_tex_buffer_fn == null) native_tex_buffer_fn = resolveNativeGlProc(TexBufferFn, "glTexBufferOES");

    const is_es32 = (native_es_major > 3) or (native_es_major == 3 and native_es_minor >= 2);
    const is_es31 = is_es32 or (native_es_major == 3 and native_es_minor >= 1);
    _ = N.glGetError();
    const has_tbo_ext = nativeHasExtension("GL_EXT_texture_buffer");
    _ = N.glGetError();
    const has_tbo_oes = nativeHasExtension("GL_OES_texture_buffer");
    _ = N.glGetError();

    native_tbo_ok = false;
    tbo_shader_target = .es300;
    if (native_tex_buffer_fn != null and is_es32) {
        native_tbo_ok = true;
        tbo_shader_target = .es320;
    } else if (native_tex_buffer_fn != null and is_es31 and has_tbo_ext) {
        native_tbo_ok = true;
        tbo_shader_target = .es310_ext;
    } else if (native_tex_buffer_fn != null and is_es31 and has_tbo_oes) {
        native_tbo_ok = true;
        tbo_shader_target = .es310_oes;
    }

    base_vertex_probed = false;
    base_vertex_native_ok = false;
    drainErrors();

    probed_context = cur_ctx;
    context_probed = true;
    _ = c.__android_log_print(
        c.ANDROID_LOG_INFO,
        "ZRender",
        "ZRender context probed: native GLES %d.%d, tbo_ext=%d, tbo_oes=%d, texBufferFn=%d, native_tbo=%d, target=%d",
        native_es_major,
        native_es_minor,
        @as(c_int, if (has_tbo_ext) 1 else 0),
        @as(c_int, if (has_tbo_oes) 1 else 0),
        @as(c_int, if (native_tex_buffer_fn != null) 1 else 0),
        @as(c_int, if (native_tbo_ok) 1 else 0),
        @as(c_int, @intFromEnum(tbo_shader_target)),
    );
}

// ------------------------- TBO shadow 2D helpers -------------------------
fn findTboEntry(tbo_id: c_uint) ?*TboEntry {
    for (&tbo_table) |*e| {
        if (e.used and e.tbo_id == tbo_id) return e;
    }
    return null;
}

fn findOrCreateTboEntry(tbo_id: c_uint) ?*TboEntry {
    if (tbo_id == 0) return null;
    if (findTboEntry(tbo_id)) |e| return e;
    for (&tbo_table) |*e| {
        if (!e.used) {
            e.* = .{ .used = true, .tbo_id = tbo_id };
            var tex: c_uint = 0;
            N.glGenTextures(1, &tex);
            e.shadow_tex = tex;
            if (tex != 0) {
                // Configure texture parameters via native pointers directly (no wrapper interference).
                var saved_2d: c_int = 0;
                N.glGetIntegerv(GL_TEXTURE_BINDING_2D, &saved_2d);
                N.glBindTexture(GL_TEXTURE_2D, tex);
                N.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                N.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                N.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                N.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                // Allocate a minimal valid 1x1 placeholder for its default format.
                const px = [_]u8{ 0, 0, 0, 0 };
                N.glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, 1, 1, 0, GL_RED, GL_UNSIGNED_BYTE, &px);
                N.glBindTexture(GL_TEXTURE_2D, @intCast(saved_2d));
            }
            drainErrors();
            return e;
        }
    }
    return null;
}

fn currentUnitIndex() usize {
    var active: c_int = 0x84C0; // GL_TEXTURE0
    N.glGetIntegerv(GL_ACTIVE_TEXTURE, &active);
    const u = active - 0x84C0;
    if (u < 0 or u >= 128) return 0;
    return @intCast(u);
}


/// Upload the backing GL buffer's bytes into the shadow GL_TEXTURE_2D texture.
fn uploadTboShadow(e: *TboEntry) void {
    if (e.shadow_tex == 0 or e.src_buffer == 0) return;

    const bpp: c_int = switch (e.internalformat) {
        0x8058, 0x8F97 => 4, // RGBA8 / RGBA32F (not expected; 4 fallback)
        GL_R8I, GL_R8 => 1,
        else => 4,
    };

    var saved_copy: c_int = 0;
    var saved_unpack: c_int = 4;
    var saved_2d: c_int = 0;
    N.glGetIntegerv(GL_COPY_READ_BUFFER_BINDING, &saved_copy);
    N.glGetIntegerv(GL_UNPACK_ALIGNMENT, &saved_unpack);
    N.glGetIntegerv(GL_TEXTURE_BINDING_2D, &saved_2d);

    N.glBindBuffer(GL_COPY_READ_BUFFER, e.src_buffer);
    var size: c_int = 0;
    N.glGetBufferParameteriv(GL_COPY_READ_BUFFER, GL_BUFFER_SIZE, &size);

    if (size > 0) {
        const bytes_per_texel: usize = @intCast(bpp);
        const total_texels: usize = @divTrunc(@as(usize, @intCast(size)), bytes_per_texel);
        const texels_per_row: usize = 256;
        const h: usize = if (total_texels == 0) 1 else @max(@as(usize, 1), (total_texels + texels_per_row - 1) / texels_per_row);
        const w: usize = texels_per_row;

        if (h < 65536) {
            e.tex_w = @intCast(w);
            e.tex_h = @intCast(h);

            N.glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
            N.glBindTexture(GL_TEXTURE_2D, e.shadow_tex);

            const mapped = N.glMapBufferRange(GL_COPY_READ_BUFFER, 0, size, GL_MAP_READ_BIT);
            if (mapped) |mptr| {
                const raw: [*]const u8 = @ptrCast(mptr);
                const data_len = h * w * bytes_per_texel;
                // Buffer size may be smaller than padded height*256; read directly from mapped pointer only
                // up to buffer size, copying into a zero-padded temp row buffer if needed.
                if (data_len <= @as(usize, @intCast(size))) {
                    uploadTexelsByFormat(e, raw[0..data_len], w, h, bpp);
                } else {
                    // Pad tail with zeros using a heap buffer to never read past mapped range.
                    const alloc = std.heap.c_allocator.alloc(u8, data_len) catch null;
                    if (alloc) |buf| {
                        defer std.heap.c_allocator.free(buf);
                        @memset(buf, 0);
                        const src_len: usize = @intCast(size);
                        @memcpy(buf[0..src_len], raw[0..src_len]);
                        uploadTexelsByFormat(e, buf, w, h, bpp);
                    }
                }
                _ = N.glUnmapBuffer(GL_COPY_READ_BUFFER);
            }
        }
    }

    // Restore buffer binding and unpack alignment.
    N.glBindBuffer(GL_COPY_READ_BUFFER, @intCast(saved_copy));
    N.glPixelStorei(GL_UNPACK_ALIGNMENT, saved_unpack);

    // Always restore whatever GL_TEXTURE_2D was bound on the current unit before our temporary upload.
    N.glBindTexture(GL_TEXTURE_2D, @intCast(saved_2d));
    drainErrors();
}

fn uploadTexelsByFormat(e: *TboEntry, bytes: []const u8, w: usize, h: usize, bpp: c_int) void {
    const w_c: c_int = @intCast(w);
    const h_c: c_int = @intCast(h);
    switch (e.internalformat) {
        GL_R8I => N.glTexImage2D(GL_TEXTURE_2D, 0, GL_R8I, w_c, h_c, 0, GL_RED_INTEGER, GL_BYTE, bytes.ptr),
        GL_R8 => N.glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, w_c, h_c, 0, GL_RED, GL_UNSIGNED_BYTE, bytes.ptr),
        GL_RGBA8 => N.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w_c, h_c, 0, GL_RGBA, GL_UNSIGNED_BYTE, bytes.ptr),
        else => {
            // Generic RGBA8 fallback for unmapped formats (R32I/R32F etc. in ES3.0 shader would be usampler2D/isampler2D).
            // Keep bpp-accurate data in R32UI if available on native? Stick to RGBA8 for wide formats.
            N.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w_c, h_c, 0, GL_RGBA, GL_UNSIGNED_BYTE, bytes.ptr);
        },
    }
    _ = bpp;
}

/// Find shadow TBO entry whose backing buffer is currently bound at `binding_pname`.
fn refreshTbosForBuffer(buf_id: c_uint) void {
    if (buf_id == 0) return;
    if (native_tbo_ok) return;
    for (&tbo_table) |*e| {
        if (e.used and e.src_buffer == buf_id) {
            uploadTboShadow(e);
        }
    }
}

fn mapVirtualBufferTarget(target: c_uint) c_uint {
    if (native_tbo_ok) return target;
    if (target == GL_TEXTURE_BUFFER or target == GL_SHADER_STORAGE_BUFFER) return GL_COPY_READ_BUFFER;
    return target;
}

fn targetBindingPname(target: c_uint) c_uint {
    return switch (target) {
        0x8892 => 0x8894, // GL_ARRAY_BUFFER -> GL_ARRAY_BUFFER_BINDING
        0x8893 => GL_ELEMENT_ARRAY_BUFFER_BINDING,
        0x8A11 => 0x8A28, // GL_UNIFORM_BUFFER -> GL_UNIFORM_BUFFER_BINDING
        GL_COPY_READ_BUFFER => GL_COPY_READ_BUFFER_BINDING,
        0x8F37 => 0x8F37, // GL_COPY_WRITE_BUFFER -> GL_COPY_WRITE_BUFFER_BINDING (0x8F37 in GLES3)
        else => 0,
    };
}

fn refreshTbosAfterBufferOp(target: c_uint) void {
    if (native_tbo_ok) return;
    const bp = targetBindingPname(target);
    if (bp == 0) return;
    var buf_id: c_int = 0;
    N.glGetIntegerv(bp, &buf_id);
    if (buf_id > 0) refreshTbosForBuffer(@intCast(buf_id));
}

// ------------------------- Query software timing helpers -------------------------
fn findQueryEntry(id: c_uint) ?*QueryEntry {
    for (&query_table) |*q| {
        if (q.used and q.id == id) return q;
    }
    return null;
}

fn getOrCreateQueryEntry(id: c_uint) ?*QueryEntry {
    if (findQueryEntry(id)) |q| return q;
    for (&query_table) |*q| {
        if (!q.used) {
            q.* = .{ .used = true, .id = id };
            return q;
        }
    }
    return null;
}

var active_time_query_id: c_uint = 0;

fn queryResultValue(q: *QueryEntry, pname: c_uint) u64 {
    if (pname == GL_QUERY_RESULT_AVAILABLE) return 1;
    if (pname == GL_QUERY_RESULT or pname == 0x9194) { // QUERY_RESULT_NO_WAIT
        if (q.active) return @intCast(monotonicNs() - q.start_ns);
        return @intCast(@max(q.elapsed_ns, 0));
    }
    return 0;
}

// ------------------------- Exported wrappers & shims -------------------------

export fn glGetString(name: c_uint) callconv(.c) [*c]const u8 {
    ensureContextProbed();
    switch (name) {
        GL_VENDOR, GL_RENDERER => return N.glGetString(name),
        GL_VERSION => return "3.3.0 zrender",
        GL_SHADING_LANGUAGE_VERSION => return "3.30",
        GL_EXTENSIONS => {
            if (aniso_supported) return "GL_EXT_texture_filter_anisotropic";
            return "";
        },
        else => return N.glGetString(name),
    }
}

export fn glGetStringi(name: c_uint, index: c_uint) callconv(.c) [*c]const u8 {
    ensureContextProbed();
    if (name == GL_EXTENSIONS) {
        if (aniso_supported and index == 0) return "GL_EXT_texture_filter_anisotropic";
        return null;
    }
    return N.glGetStringi(name, index);
}

export fn glGetIntegerv(pname: c_uint, data: [*c]c_int) callconv(.c) void {
    if (data == null) return;
    switch (pname) {
        GL_MAJOR_VERSION => data[0] = 3,
        GL_MINOR_VERSION => data[0] = 3,
        GL_CONTEXT_FLAGS => data[0] = 1, // GL_CONTEXT_FLAG_FORWARD_COMPATIBLE_BIT
        GL_CONTEXT_PROFILE_MASK => data[0] = 1, // GL_CONTEXT_CORE_PROFILE_BIT
        GL_NUM_EXTENSIONS => {
            ensureContextProbed();
            data[0] = if (aniso_supported) 1 else 0;
        },
        else => N.glGetIntegerv(pname, data),
    }
}

export fn glGetFloatv(pname: c_uint, data: [*c]f32) callconv(.c) void {
    if (data == null) return;
    if (pname == GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT) {
        ensureContextProbed();
        if (aniso_supported) {
            N.glGetFloatv(pname, data);
        } else {
            data[0] = 1.0;
        }
        return;
    }
    N.glGetFloatv(pname, data);
}

fn capBlocked(cap: c_uint) bool {
    ensureContextProbed();
    switch (cap) {
        GL_PROGRAM_POINT_SIZE, GL_FRAMEBUFFER_SRGB, GL_COLOR_LOGIC_OP => return true,
        GL_TEXTURE_CUBE_MAP_SEAMLESS => {
            const es32 = (native_es_major > 3) or (native_es_major == 3 and native_es_minor >= 2);
            return !es32;
        },
        else => return false,
    }
}

export fn glEnable(cap: c_uint) callconv(.c) void {
    if (capBlocked(cap)) return;
    N.glEnable(cap);
}

export fn glDisable(cap: c_uint) callconv(.c) void {
    if (capBlocked(cap)) return;
    N.glDisable(cap);
}

export fn glPixelStoref(pname: c_uint, param: f32) callconv(.c) void {
    N.glPixelStorei(pname, @intFromFloat(param));
}

export fn glClearDepth(depth: f64) callconv(.c) void {
    N.glClearDepthf(@floatCast(depth));
}

export fn glDepthRange(near_v: f64, far_v: f64) callconv(.c) void {
    N.glDepthRangef(@floatCast(near_v), @floatCast(far_v));
}

export fn glDrawBuffer(buf: c_uint) callconv(.c) void {
    var fbo: c_int = 0;
    N.glGetIntegerv(GL_FRAMEBUFFER_BINDING, &fbo);
    if (fbo == 0) {
        // On the default framebuffer any glDrawBuffer value is a no-op to avoid GL_INVALID_OPERATION.
        return;
    }
    if (buf == 0) {
        const none_buf = [_]c_uint{0};
        N.glDrawBuffers(1, &none_buf);
    } else if (buf >= GL_COLOR_ATTACHMENT0 and buf < GL_COLOR_ATTACHMENT0 + 16) {
        const one_buf = [_]c_uint{buf};
        N.glDrawBuffers(1, &one_buf);
    } else {
        const c0 = [_]c_uint{GL_COLOR_ATTACHMENT0};
        N.glDrawBuffers(1, &c0);
    }
}

export fn glGetDoublev(pname: c_uint, params: [*c]f64) callconv(.c) void {
    if (params == null) return;
    if (pname == GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT) {
        var f: f32 = 1.0;
        glGetFloatv(pname, &f);
        params[0] = @floatCast(f);
    } else {
        params[0] = 0.0;
    }
}

export fn glGetVertexAttribdv(index: c_uint, pname: c_uint, params: [*c]f64) callconv(.c) void {
    if (params == null) return;
    var f: [4]f32 = .{ 0, 0, 0, 1 };
    N.glGetVertexAttribfv(index, pname, &f);
    params[0] = @floatCast(f[0]);
}

export fn glGetFragDataIndex(program: c_uint, name: [*c]const u8) callconv(.c) c_int {
    _ = program;
    _ = name;
    return -1;
}

export fn glGetActiveUniformName(program: c_uint, uniformIndex: c_uint, bufSize: c_int, length: [*c]c_int, uniformName: [*c]u8) callconv(.c) void {
    var sz: c_int = 0;
    var ty: c_uint = 0;
    N.glGetActiveUniform(program, uniformIndex, bufSize, length, &sz, &ty, uniformName);
}



export fn glGetBufferSubData(target: c_uint, offset: isize, size: isize, data: ?*anyopaque) callconv(.c) void {
    if (data == null or size <= 0) return;
    const t = mapVirtualBufferTarget(target);
    const ptr = N.glMapBufferRange(t, offset, size, GL_MAP_READ_BIT);
    if (ptr) |p| {
        _ = c.memcpy(data, p, @intCast(size));
        _ = N.glUnmapBuffer(t);
    } else {
        drainErrors();
    }
}

export fn glMapBuffer(target: c_uint, access: c_uint) callconv(.c) ?*anyopaque {
    const t = mapVirtualBufferTarget(target);
    var sz: c_int = 0;
    N.glGetBufferParameteriv(t, GL_BUFFER_SIZE, &sz);
    if (sz <= 0) {
        drainErrors();
        return null;
    }
    const flags: c_uint = switch (access) {
        0x88B8 => GL_MAP_READ_BIT, // GL_READ_ONLY
        0x88B9 => GL_MAP_WRITE_BIT, // GL_WRITE_ONLY
        else => (GL_MAP_READ_BIT | GL_MAP_WRITE_BIT), // GL_READ_WRITE (0x88BA)
    };
    const p = N.glMapBufferRange(t, 0, sz, flags);
    if (p == null) drainErrors();
    return p;
}

export fn glMultiDrawArrays(mode: c_uint, first: [*c]const c_int, count: [*c]const c_int, drawcount: c_int) callconv(.c) void {
    if (first == null or count == null or drawcount <= 0) return;
    var i: c_int = 0;
    while (i < drawcount) : (i += 1) {
        N.glDrawArrays(mode, first[@intCast(i)], count[@intCast(i)]);
    }
}

export fn glMultiDrawElements(mode: c_uint, count: [*c]const c_int, type_: c_uint, indices: [*c]const ?*const anyopaque, drawcount: c_int) callconv(.c) void {
    if (count == null or indices == null or drawcount <= 0) return;
    var i: c_int = 0;
    while (i < drawcount) : (i += 1) {
        N.glDrawElements(mode, count[@intCast(i)], type_, indices[@intCast(i)]);
    }
}

fn ensureBaseVertexProbed() void {
    ensureContextProbed();
    if (base_vertex_probed) return;
    base_vertex_probed = true;
    // glDrawElementsBaseVertex is core only in GLES 3.2; on ES 3.0/3.1 libGLESv3 exports a
    // silent no-op stub (count=0 returns GL_NO_ERROR without drawing), so never probe with a
    // dummy draw. Decide strictly by native context version (and function pointers).
    const force_fallback = c.getenv("ZRENDER_FORCE_BV_FALLBACK") != null;
    const es32 = (native_es_major > 3) or (native_es_major == 3 and native_es_minor >= 2);
    base_vertex_native_ok = !force_fallback and es32 and
        N.glDrawElementsBaseVertex != null and N.glDrawElementsInstancedBaseVertex != null;
    logInfo(if (base_vertex_native_ok) "ZRender BaseVertex: native ES3.2 driver path" else "ZRender BaseVertex: using software index offset fallback");
}

fn drawElementsBaseVertexImpl(mode: c_uint, count: c_int, type_: c_uint, indices: ?*const anyopaque, basevertex: c_int, instanced: bool, instancecount: c_int) void {
    ensureContextProbed();
    ensureBaseVertexProbed();
    if (base_vertex_native_ok) {
        if (instanced) {
            if (N.glDrawElementsInstancedBaseVertex) |f| f(mode, count, type_, indices, instancecount, basevertex);
        } else {
            if (N.glDrawElementsBaseVertex) |f| f(mode, count, type_, indices, basevertex);
        }
        return;
    }
    if (count <= 0 or indices == null) return;

    // CPU index-offset fallback into a persistent scratch EBO.
    const idx_bytes: usize = switch (type_) {
        GL_UNSIGNED_BYTE => 1,
        GL_UNSIGNED_SHORT => 2,
        GL_UNSIGNED_INT => 4,
        else => 2,
    };
    var saved_ebo: c_int = 0;
    N.glGetIntegerv(GL_ELEMENT_ARRAY_BUFFER_BINDING, &saved_ebo);
    if (saved_ebo == 0) return;

    var saved_copy: c_int = 0;
    N.glGetIntegerv(GL_COPY_READ_BUFFER_BINDING, &saved_copy);
    N.glBindBuffer(GL_COPY_READ_BUFFER, @intCast(saved_ebo));
    var ebo_size: c_int = 0;
    N.glGetBufferParameteriv(GL_COPY_READ_BUFFER, GL_BUFFER_SIZE, &ebo_size);

    const start_byte: usize = @intFromPtr(indices);
    const need_src: usize = start_byte + @as(usize, @intCast(count)) * idx_bytes;
    const out_size: usize = @as(usize, @intCast(count)) * 4;

    if (ebo_size <= 0 or need_src > @as(usize, @intCast(ebo_size))) {
        N.glBindBuffer(GL_COPY_READ_BUFFER, @intCast(saved_copy));
        drainErrors();
        return;
    }

    scratch_buf.resize(std.heap.c_allocator, out_size) catch {
        N.glBindBuffer(GL_COPY_READ_BUFFER, @intCast(saved_copy));
        drainErrors();
        return;
    };

    var ok = false;
    if (N.glMapBufferRange(GL_COPY_READ_BUFFER, 0, ebo_size, GL_MAP_READ_BIT)) |mp| {
        const src_base: [*]const u8 = @ptrCast(mp);
        const src = src_base[start_byte..need_src];
        const dst = scratch_buf.items[0..out_size];
        for (0..@intCast(count)) |k| {
            var v: u32 = 0;
            if (idx_bytes == 1) {
                v = src[k];
            } else if (idx_bytes == 2) {
                v = std.mem.readInt(u16, src[k * 2 ..][0..2], .little);
            } else {
                v = std.mem.readInt(u32, src[k * 4 ..][0..4], .little);
            }
            const shifted: u32 = @bitCast(@as(i32, @bitCast(v)) + basevertex);
            std.mem.writeInt(u32, dst[k * 4 ..][0..4], shifted, .little);
        }
        _ = N.glUnmapBuffer(GL_COPY_READ_BUFFER);
        ok = true;
    }

    N.glBindBuffer(GL_COPY_READ_BUFFER, @intCast(saved_copy));
    if (!ok) {
        drainErrors();
        return;
    }

    if (scratch_ebo == 0) N.glGenBuffers(1, &scratch_ebo);
    N.glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, scratch_ebo);
    N.glBufferData(GL_ELEMENT_ARRAY_BUFFER, @intCast(out_size), scratch_buf.items.ptr, GL_STREAM_DRAW);
    if (instanced) {
        N.glDrawElementsInstanced(mode, count, GL_UNSIGNED_INT, null, instancecount);
    } else {
        N.glDrawElements(mode, count, GL_UNSIGNED_INT, null);
    }
    N.glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, @intCast(saved_ebo));
    drainErrors();
}

export fn glDrawElementsBaseVertex(mode: c_uint, count: c_int, type_: c_uint, indices: ?*const anyopaque, basevertex: c_int) callconv(.c) void {
    drawElementsBaseVertexImpl(mode, count, type_, indices, basevertex, false, 0);
}

export fn glDrawElementsInstancedBaseVertex(mode: c_uint, count: c_int, type_: c_uint, indices: ?*const anyopaque, instancecount: c_int, basevertex: c_int) callconv(.c) void {
    drawElementsBaseVertexImpl(mode, count, type_, indices, basevertex, true, instancecount);
}

export fn glMultiDrawElementsBaseVertex(mode: c_uint, count: [*c]const c_int, type_: c_uint, indices: [*c]const ?*const anyopaque, drawcount: c_int, basevertex: [*c]const c_int) callconv(.c) void {
    if (count == null or indices == null or basevertex == null or drawcount <= 0) return;
    var i: c_int = 0;
    while (i < drawcount) : (i += 1) {
        drawElementsBaseVertexImpl(mode, count[@intCast(i)], type_, indices[@intCast(i)], basevertex[@intCast(i)], false, 0);
    }
}

// ----- Buffer functions: handle SSBO(0x90D3)/TBO(0x8C2A) targets on ES 3.0 & sync TBO shadow -----

export fn glBindBuffer(target: c_uint, buffer: c_uint) callconv(.c) void {
    const t = mapVirtualBufferTarget(target);
    N.glBindBuffer(t, buffer);
}

export fn glBufferData(target: c_uint, size: isize, data: ?*const anyopaque, usage: c_uint) callconv(.c) void {
    ensureContextProbed();
    const t = mapVirtualBufferTarget(target);
    N.glBufferData(t, size, data, usage);
    refreshTbosAfterBufferOp(t);
}

export fn glBufferSubData(target: c_uint, offset: isize, size: isize, data: ?*const anyopaque) callconv(.c) void {
    ensureContextProbed();
    const t = mapVirtualBufferTarget(target);
    N.glBufferSubData(t, offset, size, data);
    refreshTbosAfterBufferOp(t);
}

export fn glMapBufferRange(target: c_uint, offset: isize, length: isize, access: c_uint) callconv(.c) ?*anyopaque {
    return N.glMapBufferRange(mapVirtualBufferTarget(target), offset, length, access);
}

export fn glUnmapBuffer(target: c_uint) callconv(.c) u8 {
    ensureContextProbed();
    const t = mapVirtualBufferTarget(target);
    const r = N.glUnmapBuffer(t);
    refreshTbosAfterBufferOp(t);
    return r;
}

export fn glFlushMappedBufferRange(target: c_uint, offset: isize, length: isize) callconv(.c) void {
    N.glFlushMappedBufferRange(mapVirtualBufferTarget(target), offset, length);
}

export fn glGetBufferParameteriv(target: c_uint, pname: c_uint, params: [*c]c_int) callconv(.c) void {
    N.glGetBufferParameteriv(mapVirtualBufferTarget(target), pname, params);
}

// ----- TBO texture & sampler functions -----

export fn glBindTexture(target: c_uint, texture: c_uint) callconv(.c) void {
    ensureContextProbed();
    if (target == GL_TEXTURE_BUFFER and !native_tbo_ok) {
        const u = currentUnitIndex();
        if (u < unit_tbo.len) unit_tbo[u] = texture;
        if (texture == 0) {
            N.glBindTexture(GL_TEXTURE_2D, 0);
            return;
        }
        if (findOrCreateTboEntry(texture)) |e| {
            N.glBindTexture(GL_TEXTURE_2D, e.shadow_tex);
        }
        return;
    }
    N.glBindTexture(target, texture);
}

export fn glTexBuffer(target: c_uint, internalformat: c_uint, buffer: c_uint) callconv(.c) void {
    ensureContextProbed();
    if (target == GL_TEXTURE_BUFFER and !native_tbo_ok) {
        const u = currentUnitIndex();
        var tbo_id: c_uint = 0;
        if (u < unit_tbo.len) tbo_id = unit_tbo[u];
        if (tbo_id == 0) {
            // No TBO bound on this unit; nothing to attach (still avoid native error).
            return;
        }
        if (findOrCreateTboEntry(tbo_id)) |e| {
            e.src_buffer = buffer;
            e.internalformat = @bitCast(internalformat);
            uploadTboShadow(e);
            // Bind shadow on this unit (in case uploadTboShadow restored a different one).
            N.glBindTexture(GL_TEXTURE_2D, e.shadow_tex);
        }
        return;
    }
    // Native TBO path (ES 3.2 core or GL_EXT/OES_texture_buffer on ES 3.1+).
    if (native_tex_buffer_fn == null) {
        native_tex_buffer_fn = resolveNativeGlProc(TexBufferFn, "glTexBuffer");
        if (native_tex_buffer_fn == null) native_tex_buffer_fn = resolveNativeGlProc(TexBufferFn, "glTexBufferEXT");
        if (native_tex_buffer_fn == null) native_tex_buffer_fn = resolveNativeGlProc(TexBufferFn, "glTexBufferOES");
    }
    if (native_tex_buffer_fn) |real| real(target, internalformat, buffer);
}

export fn glDeleteTextures(n: c_int, textures: [*c]const c_uint) callconv(.c) void {
    if (n <= 0 or textures == null) return;
    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    var i: c_int = 0;
    while (i < n) : (i += 1) {
        const tid = textures[@intCast(i)];
        for (&tbo_table) |*e| {
            if (e.used and e.tbo_id == tid) {
                if (e.shadow_tex != 0) {
                    var st = [_]c_uint{e.shadow_tex};
                    N.glDeleteTextures(1, &st);
                }
                e.* = .{};
            }
        }
        for (&unit_tbo) |*u| {
            if (u.* == tid) u.* = 0;
        }
    }
    N.glDeleteTextures(n, textures);
}

export fn glTexParameteri(target: c_uint, pname: c_uint, param: c_int) callconv(.c) void {
    if (target == GL_TEXTURE_BUFFER and !native_tbo_ok) {
        N.glTexParameteri(GL_TEXTURE_2D, pname, param);
        return;
    }
    N.glTexParameteri(target, pname, param);
}

export fn glTexParameterf(target: c_uint, pname: c_uint, param: f32) callconv(.c) void {
    if (target == GL_TEXTURE_BUFFER and !native_tbo_ok) {
        N.glTexParameterf(GL_TEXTURE_2D, pname, param);
        return;
    }
    N.glTexParameterf(target, pname, param);
}

export fn glTexImage2D(target: c_uint, level: c_int, internalformat: c_int, width: c_int, height: c_int, border: c_int, format: c_uint, type_: c_uint, pixels: ?*const anyopaque) callconv(.c) void {
    if (target == GL_PROXY_TEXTURE_2D) {
        ensureContextProbed();
        if (width <= native_max_tex_size and height <= native_max_tex_size and width > 0 and height > 0) {
            proxy_w = width;
            proxy_h = height;
        } else {
            proxy_w = 0;
            proxy_h = 0;
        }
        return;
    }
    if (target == GL_TEXTURE_BUFFER and !native_tbo_ok) return;

    var inf = internalformat;
    var fmt = format;
    var typ = type_;
    if (inf == GL_DEPTH_COMPONENT32) {
        inf = GL_DEPTH_COMPONENT32F;
        typ = GL_FLOAT;
    } else if (inf == GL_R8I) {
        fmt = GL_RED_INTEGER;
        typ = GL_BYTE;
    }
    N.glTexImage2D(target, level, inf, width, height, border, fmt, typ, pixels);
}

export fn glTexSubImage2D(target: c_uint, level: c_int, xoffset: c_int, yoffset: c_int, width: c_int, height: c_int, format: c_uint, type_: c_uint, pixels: ?*const anyopaque) callconv(.c) void {
    if (target == GL_PROXY_TEXTURE_2D) return;
    if (target == GL_TEXTURE_BUFFER and !native_tbo_ok) return;
    N.glTexSubImage2D(target, level, xoffset, yoffset, width, height, format, type_, pixels);
}

export fn glGetTexLevelParameteriv(target: c_uint, level: c_int, pname: c_uint, params: [*c]c_int) callconv(.c) void {
    if (params == null) return;
    if (target == GL_PROXY_TEXTURE_2D) {
        switch (pname) {
            GL_TEXTURE_WIDTH => params[0] = proxy_w,
            GL_TEXTURE_HEIGHT => params[0] = proxy_h,
            else => params[0] = 0,
        }
        return;
    }
    N.glGetTexLevelParameteriv(target, level, pname, params);
}

export fn glSamplerParameteri(sampler: c_uint, pname: c_uint, param: c_int) callconv(.c) void {
    if (pname == GL_TEXTURE_MAX_ANISOTROPY_EXT) {
        ensureContextProbed();
        if (!aniso_supported) return;
    }
    N.glSamplerParameteri(sampler, pname, param);
}

export fn glSamplerParameterf(sampler: c_uint, pname: c_uint, param: f32) callconv(.c) void {
    if (pname == GL_TEXTURE_MAX_ANISOTROPY_EXT) {
        ensureContextProbed();
        if (!aniso_supported) return;
    }
    N.glSamplerParameterf(sampler, pname, param);
}

// ----- Shader source conversion -----

export fn glShaderSource(shader: c_uint, count: c_int, strings: [*c]const [*c]const u8, lengths: [*c]const c_int) callconv(.c) void {
    ensureContextProbed();
    if (count <= 0 or strings == null) return;

    var combined: std.ArrayListUnmanaged(u8) = .empty;
    defer combined.deinit(std.heap.c_allocator);

    var i: c_int = 0;
    while (i < count) : (i += 1) {
        const s = strings[@intCast(i)];
        if (s == null) continue;
        const part: []const u8 = if (lengths != null and lengths[@intCast(i)] >= 0)
            s[0..@intCast(lengths[@intCast(i)])]
        else
            std.mem.span(@as([*:0]const u8, @ptrCast(s)));
        combined.appendSlice(std.heap.c_allocator, part) catch {
            N.glShaderSource(shader, count, strings, lengths);
            return;
        };
        combined.append(std.heap.c_allocator, '\n') catch {
            N.glShaderSource(shader, count, strings, lengths);
            return;
        };
    }

    const converted = glsl.convertShader(std.heap.c_allocator, combined.items, tbo_shader_target) catch {
        N.glShaderSource(shader, count, strings, lengths);
        return;
    };
    defer std.heap.c_allocator.free(converted);

    var p: [*c]const u8 = converted.ptr;
    var l: c_int = @intCast(converted.len);
    N.glShaderSource(shader, 1, &p, &l);
}

// ----- Timer query wrappers -----

export fn glBeginQuery(target: c_uint, id: c_uint) callconv(.c) void {
    ensureContextProbed();
    if (target == GL_TIME_ELAPSED) {
        if (id == 0) return;
        _ = c.pthread_mutex_lock(&state_mutex);
        defer _ = c.pthread_mutex_unlock(&state_mutex);
        if (getOrCreateQueryEntry(id)) |q| {
            q.active = true;
            q.start_ns = monotonicNs();
            active_time_query_id = id;
        }
        return;
    }
    const t = if (target == GL_SAMPLES_PASSED and native_es_major == 3 and native_es_minor == 0) GL_ANY_SAMPLES_PASSED else target;
    N.glBeginQuery(t, id);
}

export fn glEndQuery(target: c_uint) callconv(.c) void {
    ensureContextProbed();
    if (target == GL_TIME_ELAPSED) {
        _ = c.pthread_mutex_lock(&state_mutex);
        defer _ = c.pthread_mutex_unlock(&state_mutex);
        if (active_time_query_id != 0) {
            if (findQueryEntry(active_time_query_id)) |q| {
                if (q.active) {
                    q.elapsed_ns = monotonicNs() - q.start_ns;
                    q.active = false;
                }
            }
            active_time_query_id = 0;
        }
        return;
    }
    const t = if (target == GL_SAMPLES_PASSED and native_es_major == 3 and native_es_minor == 0) GL_ANY_SAMPLES_PASSED else target;
    N.glEndQuery(t);
}

export fn glDeleteQueries(n: c_int, ids: [*c]const c_uint) callconv(.c) void {
    if (n <= 0 or ids == null) return;
    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    var i: c_int = 0;
    while (i < n) : (i += 1) {
        const id = ids[@intCast(i)];
        if (findQueryEntry(id)) |q| {
            q.* = .{};
        }
    }
    // Query ids are borrowed from glGenQueries (driver namespace), so forward deletion to free them.
    N.glDeleteQueries(n, ids);
}

export fn glGetQueryObjectiv(id: c_uint, pname: c_uint, params: [*c]c_int) callconv(.c) void {
    if (params == null) return;
    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    if (findQueryEntry(id)) |q| {
        params[0] = @intCast(queryResultValue(q, pname));
        return;
    }
    if (N.glGetQueryObjectiv) |f| {
        f(id, pname, params);
    } else {
        var u: c_uint = 0;
        N.glGetQueryObjectuiv(id, pname, &u);
        params[0] = @intCast(u);
    }
}

export fn glGetQueryObjectuiv(id: c_uint, pname: c_uint, params: [*c]c_uint) callconv(.c) void {
    if (params == null) return;
    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    if (findQueryEntry(id)) |q| {
        params[0] = @intCast(queryResultValue(q, pname));
        return;
    }
    N.glGetQueryObjectuiv(id, pname, params);
}

export fn glGetQueryObjecti64v(id: c_uint, pname: c_uint, params: [*c]i64) callconv(.c) void {
    if (params == null) return;
    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    if (findQueryEntry(id)) |q| {
        params[0] = @intCast(queryResultValue(q, pname));
        return;
    }
    if (N.glGetQueryObjecti64v) |f| {
        f(id, pname, params);
    } else {
        var u: c_uint = 0;
        N.glGetQueryObjectuiv(id, pname, &u);
        params[0] = @intCast(u);
    }
}

export fn glGetQueryObjectui64v(id: c_uint, pname: c_uint, params: [*c]u64) callconv(.c) void {
    if (params == null) return;
    _ = c.pthread_mutex_lock(&state_mutex);
    defer _ = c.pthread_mutex_unlock(&state_mutex);
    if (findQueryEntry(id)) |q| {
        params[0] = queryResultValue(q, pname);
        return;
    }
    if (N.glGetQueryObjectui64v) |f| {
        f(id, pname, params);
    } else {
        var u: c_uint = 0;
        N.glGetQueryObjectuiv(id, pname, &u);
        params[0] = u;
    }
}

// ------------------------- Pure no-op shims -------------------------
fn shimNoop() callconv(.c) void {}

const NOOP_NAMES = [_][:0]const u8{
    "glBeginConditionalRender",   "glBindFragDataLocation",
    "glBindFragDataLocationIndexed", "glClampColor",
    "glCompressedTexImage1D",     "glCompressedTexSubImage1D",
    "glCopyTexImage1D",           "glCopyTexSubImage1D",
    "glEndConditionalRender",     "glFramebufferTexture1D",
    "glFramebufferTexture3D",     "glGetCompressedTexImage",
    "glGetTexImage",              "glLogicOp",
    "glPointParameterf",          "glPointParameterfv",
    "glPointParameteri",          "glPointParameteriv",
    "glPointSize",                "glPolygonMode",
    "glPrimitiveRestartIndex",    "glProvokingVertex",
    "glQueryCounter",             "glTexImage1D",
    "glTexImage2DMultisample",    "glTexImage3DMultisample",
    "glTexSubImage1D",
};

comptime {
    for (NOOP_NAMES) |nm| {
        @export(&shimNoop, .{ .name = nm, .visibility = .default });
    }
}

// ------------------------- VertexAttrib conversion helpers -------------------------
fn vaFloat(i: c_uint, x: f32, y: f32, z: f32, w: f32) void {
    ensureNativeLoaded();
    N.glVertexAttrib4f(i, x, y, z, w);
}

fn vaInt(i: c_uint, x: c_int, y: c_int, z: c_int, w: c_int) void {
    ensureNativeLoaded();
    N.glVertexAttribI4i(i, x, y, z, w);
}

fn vaIntU(i: c_uint, x: c_uint, y: c_uint, z: c_uint, w: c_uint) void {
    ensureNativeLoaded();
    N.glVertexAttribI4ui(i, x, y, z, w);
}

export fn glVertexAttrib1d(i: c_uint, x: f64) callconv(.c) void {
    vaFloat(i, @floatCast(x), 0, 0, 1);
}
export fn glVertexAttrib1dv(i: c_uint, v: [*c]const f64) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatCast(v[0])), 0, 0, 1);
}
export fn glVertexAttrib1s(i: c_uint, x: i16) callconv(.c) void {
    vaFloat(i, @floatFromInt(x), 0, 0, 1);
}
export fn glVertexAttrib1sv(i: c_uint, v: [*c]const i16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), 0, 0, 1);
}
export fn glVertexAttrib2d(i: c_uint, x: f64, y: f64) callconv(.c) void {
    vaFloat(i, @floatCast(x), @floatCast(y), 0, 1);
}
export fn glVertexAttrib2dv(i: c_uint, v: [*c]const f64) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatCast(v[0])), @as(f32, @floatCast(v[1])), 0, 1);
}
export fn glVertexAttrib2s(i: c_uint, x: i16, y: i16) callconv(.c) void {
    vaFloat(i, @floatFromInt(x), @floatFromInt(y), 0, 1);
}
export fn glVertexAttrib2sv(i: c_uint, v: [*c]const i16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), 0, 1);
}
export fn glVertexAttrib3d(i: c_uint, x: f64, y: f64, z: f64) callconv(.c) void {
    vaFloat(i, @floatCast(x), @floatCast(y), @floatCast(z), 1);
}
export fn glVertexAttrib3dv(i: c_uint, v: [*c]const f64) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatCast(v[0])), @as(f32, @floatCast(v[1])), @as(f32, @floatCast(v[2])), 1);
}
export fn glVertexAttrib3s(i: c_uint, x: i16, y: i16, z: i16) callconv(.c) void {
    vaFloat(i, @floatFromInt(x), @floatFromInt(y), @floatFromInt(z), 1);
}
export fn glVertexAttrib3sv(i: c_uint, v: [*c]const i16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), 1);
}
export fn glVertexAttrib4Nbv(i: c_uint, v: [*c]const i8) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, (@as(f32, @floatFromInt(v[0])) / 127.0), (@as(f32, @floatFromInt(v[1])) / 127.0), (@as(f32, @floatFromInt(v[2])) / 127.0), (@as(f32, @floatFromInt(v[3])) / 127.0));
}
export fn glVertexAttrib4Niv(i: c_uint, v: [*c]const c_int) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, (@as(f32, @floatFromInt(v[0])) / 2147483647.0), (@as(f32, @floatFromInt(v[1])) / 2147483647.0), (@as(f32, @floatFromInt(v[2])) / 2147483647.0), (@as(f32, @floatFromInt(v[3])) / 2147483647.0));
}
export fn glVertexAttrib4Nsv(i: c_uint, v: [*c]const i16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, (@as(f32, @floatFromInt(v[0])) / 32767.0), (@as(f32, @floatFromInt(v[1])) / 32767.0), (@as(f32, @floatFromInt(v[2])) / 32767.0), (@as(f32, @floatFromInt(v[3])) / 32767.0));
}
export fn glVertexAttrib4Nub(i: c_uint, x: u8, y: u8, z: u8, w: u8) callconv(.c) void {
    vaFloat(i, @as(f32, @floatFromInt(x)) / 255.0, @as(f32, @floatFromInt(y)) / 255.0, @as(f32, @floatFromInt(z)) / 255.0, @as(f32, @floatFromInt(w)) / 255.0);
}
export fn glVertexAttrib4Nubv(i: c_uint, v: [*c]const u8) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, (@as(f32, @floatFromInt(v[0])) / 255.0), (@as(f32, @floatFromInt(v[1])) / 255.0), (@as(f32, @floatFromInt(v[2])) / 255.0), (@as(f32, @floatFromInt(v[3])) / 255.0));
}
export fn glVertexAttrib4Nuiv(i: c_uint, v: [*c]const c_uint) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, (@as(f32, @floatFromInt(v[0])) / 4294967295.0), (@as(f32, @floatFromInt(v[1])) / 4294967295.0), (@as(f32, @floatFromInt(v[2])) / 4294967295.0), (@as(f32, @floatFromInt(v[3])) / 4294967295.0));
}
export fn glVertexAttrib4Nusv(i: c_uint, v: [*c]const u16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, (@as(f32, @floatFromInt(v[0])) / 65535.0), (@as(f32, @floatFromInt(v[1])) / 65535.0), (@as(f32, @floatFromInt(v[2])) / 65535.0), (@as(f32, @floatFromInt(v[3])) / 65535.0));
}
export fn glVertexAttrib4bv(i: c_uint, v: [*c]const i8) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), @as(f32, @floatFromInt(v[3])));
}
export fn glVertexAttrib4d(i: c_uint, x: f64, y: f64, z: f64, w: f64) callconv(.c) void {
    vaFloat(i, @floatCast(x), @floatCast(y), @floatCast(z), @floatCast(w));
}
export fn glVertexAttrib4dv(i: c_uint, v: [*c]const f64) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatCast(v[0])), @as(f32, @floatCast(v[1])), @as(f32, @floatCast(v[2])), @as(f32, @floatCast(v[3])));
}
export fn glVertexAttrib4iv(i: c_uint, v: [*c]const c_int) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), @as(f32, @floatFromInt(v[3])));
}
export fn glVertexAttrib4s(i: c_uint, x: i16, y: i16, z: i16, w: i16) callconv(.c) void {
    vaFloat(i, @floatFromInt(x), @floatFromInt(y), @floatFromInt(z), @floatFromInt(w));
}
export fn glVertexAttrib4sv(i: c_uint, v: [*c]const i16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), @as(f32, @floatFromInt(v[3])));
}
export fn glVertexAttrib4ubv(i: c_uint, v: [*c]const u8) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), @as(f32, @floatFromInt(v[3])));
}
export fn glVertexAttrib4uiv(i: c_uint, v: [*c]const c_uint) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), @as(f32, @floatFromInt(v[3])));
}
export fn glVertexAttrib4usv(i: c_uint, v: [*c]const u16) callconv(.c) void {
    if (v == null) return;
    vaFloat(i, @as(f32, @floatFromInt(v[0])), @as(f32, @floatFromInt(v[1])), @as(f32, @floatFromInt(v[2])), @as(f32, @floatFromInt(v[3])));
}
export fn glVertexAttribI1i(i: c_uint, x: c_int) callconv(.c) void {
    vaInt(i, (x), 0, 0, 1);
}
export fn glVertexAttribI1iv(i: c_uint, v: [*c]const c_int) callconv(.c) void {
    if (v == null) return;
    vaInt(i, (v[0]), 0, 0, 1);
}
export fn glVertexAttribI1ui(i: c_uint, x: c_uint) callconv(.c) void {
    vaIntU(i, (x), 0, 0, 1);
}
export fn glVertexAttribI1uiv(i: c_uint, v: [*c]const c_uint) callconv(.c) void {
    if (v == null) return;
    vaIntU(i, (v[0]), 0, 0, 1);
}
export fn glVertexAttribI2i(i: c_uint, x: c_int, y: c_int) callconv(.c) void {
    vaInt(i, (x), (y), 0, 1);
}
export fn glVertexAttribI2iv(i: c_uint, v: [*c]const c_int) callconv(.c) void {
    if (v == null) return;
    vaInt(i, (v[0]), (v[1]), 0, 1);
}
export fn glVertexAttribI2ui(i: c_uint, x: c_uint, y: c_uint) callconv(.c) void {
    vaIntU(i, (x), (y), 0, 1);
}
export fn glVertexAttribI2uiv(i: c_uint, v: [*c]const c_uint) callconv(.c) void {
    if (v == null) return;
    vaIntU(i, (v[0]), (v[1]), 0, 1);
}
export fn glVertexAttribI3i(i: c_uint, x: c_int, y: c_int, z: c_int) callconv(.c) void {
    vaInt(i, (x), (y), (z), 1);
}
export fn glVertexAttribI3iv(i: c_uint, v: [*c]const c_int) callconv(.c) void {
    if (v == null) return;
    vaInt(i, (v[0]), (v[1]), (v[2]), 1);
}
export fn glVertexAttribI3ui(i: c_uint, x: c_uint, y: c_uint, z: c_uint) callconv(.c) void {
    vaIntU(i, (x), (y), (z), 1);
}
export fn glVertexAttribI3uiv(i: c_uint, v: [*c]const c_uint) callconv(.c) void {
    if (v == null) return;
    vaIntU(i, (v[0]), (v[1]), (v[2]), 1);
}
export fn glVertexAttribI4bv(i: c_uint, v: [*c]const i8) callconv(.c) void {
    if (v == null) return;
    vaInt(i, (v[0]), (v[1]), (v[2]), (v[3]));
}
export fn glVertexAttribI4sv(i: c_uint, v: [*c]const i16) callconv(.c) void {
    if (v == null) return;
    vaInt(i, (v[0]), (v[1]), (v[2]), (v[3]));
}
export fn glVertexAttribI4ubv(i: c_uint, v: [*c]const u8) callconv(.c) void {
    if (v == null) return;
    vaIntU(i, (v[0]), (v[1]), (v[2]), (v[3]));
}
export fn glVertexAttribI4usv(i: c_uint, v: [*c]const u16) callconv(.c) void {
    if (v == null) return;
    vaIntU(i, (v[0]), (v[1]), (v[2]), (v[3]));
}
export fn glVertexAttribP1ui(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt((value >> 0) & 0x3FF)), 0, 0, 1);
}
export fn glVertexAttribP1uiv(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt((value >> 0) & 0x3FF)), 0, 0, 1);
}
export fn glVertexAttribP2ui(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt((value >> 0) & 0x3FF)), @as(f32, @floatFromInt((value >> 10) & 0x3FF)), 0, 1);
}
export fn glVertexAttribP2uiv(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt((value >> 0) & 0x3FF)), @as(f32, @floatFromInt((value >> 10) & 0x3FF)), 0, 1);
}
export fn glVertexAttribP3ui(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt((value >> 0) & 0x3FF)), @as(f32, @floatFromInt((value >> 10) & 0x3FF)), @as(f32, @floatFromInt((value >> 20) & 0x3FF)), 1);
}
export fn glVertexAttribP3uiv(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt((value >> 0) & 0x3FF)), @as(f32, @floatFromInt((value >> 10) & 0x3FF)), @as(f32, @floatFromInt((value >> 20) & 0x3FF)), 1);
}
export fn glVertexAttribP4ui(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt(value & 0xFF)) / 255.0, @as(f32, @floatFromInt((value >> 8) & 0xFF)) / 255.0, @as(f32, @floatFromInt((value >> 16) & 0xFF)) / 255.0, @as(f32, @floatFromInt((value >> 24) & 0xFF)) / 255.0);
}
export fn glVertexAttribP4uiv(i: c_uint, type_: c_uint, norm: u8, value: c_uint) callconv(.c) void {
    _ = type_; _ = norm;
    vaFloat(i, @as(f32, @floatFromInt(value & 0xFF)) / 255.0, @as(f32, @floatFromInt((value >> 8) & 0xFF)) / 255.0, @as(f32, @floatFromInt((value >> 16) & 0xFF)) / 255.0, @as(f32, @floatFromInt((value >> 24) & 0xFF)) / 255.0);
}


// ------------------------- glXGetProcAddress & procedure lookup table -------------------------
const ProcEntry = struct {
    name: [:0]const u8,
    ptr: *const anyopaque,
};

fn lookupProc(name: [*c]const u8) ?*anyopaque {
    if (name == null) return null;
    ensureNativeLoaded();
    const s = std.mem.span(@as([*:0]const u8, @ptrCast(name)));
    for (&PROC_TABLE) |e| {
        if (std.mem.eql(u8, e.name, s)) return @constCast(e.ptr);
    }
    for (NOOP_NAMES) |nm| {
        if (std.mem.eql(u8, nm, s)) return @constCast(@ptrCast(&shimNoop));
    }
    if (c.dlsym(glesv3_handle, name)) |p| return p;
    ensureEglGetProcAddress();
    if (eglGetProcAddressFn) |gp| return gp(name);
    return null;
}

export fn glXGetProcAddress(name: [*c]const u8) callconv(.c) ?*anyopaque {
    return lookupProc(name);
}

export fn glXGetProcAddressARB(name: [*c]const u8) callconv(.c) ?*anyopaque {
    return lookupProc(name);
}

const PROC_TABLE = [_]ProcEntry{
    .{ .name = "glXGetProcAddress", .ptr = @ptrCast(&glXGetProcAddress) },
    .{ .name = "glXGetProcAddressARB", .ptr = @ptrCast(&glXGetProcAddressARB) },
    .{ .name = "glGetString", .ptr = @ptrCast(&glGetString) },
    .{ .name = "glGetStringi", .ptr = @ptrCast(&glGetStringi) },
    .{ .name = "glGetIntegerv", .ptr = @ptrCast(&glGetIntegerv) },
    .{ .name = "glGetFloatv", .ptr = @ptrCast(&glGetFloatv) },
    .{ .name = "glEnable", .ptr = @ptrCast(&glEnable) },
    .{ .name = "glDisable", .ptr = @ptrCast(&glDisable) },
    .{ .name = "glPixelStoref", .ptr = @ptrCast(&glPixelStoref) },
    .{ .name = "glClearDepth", .ptr = @ptrCast(&glClearDepth) },
    .{ .name = "glDepthRange", .ptr = @ptrCast(&glDepthRange) },
    .{ .name = "glDrawBuffer", .ptr = @ptrCast(&glDrawBuffer) },
    .{ .name = "glGetDoublev", .ptr = @ptrCast(&glGetDoublev) },
    .{ .name = "glGetVertexAttribdv", .ptr = @ptrCast(&glGetVertexAttribdv) },
    .{ .name = "glGetFragDataIndex", .ptr = @ptrCast(&glGetFragDataIndex) },
    .{ .name = "glGetActiveUniformName", .ptr = @ptrCast(&glGetActiveUniformName) },
    .{ .name = "glGetBufferSubData", .ptr = @ptrCast(&glGetBufferSubData) },
    .{ .name = "glMapBuffer", .ptr = @ptrCast(&glMapBuffer) },
    .{ .name = "glMultiDrawArrays", .ptr = @ptrCast(&glMultiDrawArrays) },
    .{ .name = "glMultiDrawElements", .ptr = @ptrCast(&glMultiDrawElements) },
    .{ .name = "glMultiDrawElementsBaseVertex", .ptr = @ptrCast(&glMultiDrawElementsBaseVertex) },
    .{ .name = "glDrawElementsBaseVertex", .ptr = @ptrCast(&glDrawElementsBaseVertex) },
    .{ .name = "glDrawElementsInstancedBaseVertex", .ptr = @ptrCast(&glDrawElementsInstancedBaseVertex) },
    .{ .name = "glBindBuffer", .ptr = @ptrCast(&glBindBuffer) },
    .{ .name = "glBufferData", .ptr = @ptrCast(&glBufferData) },
    .{ .name = "glBufferSubData", .ptr = @ptrCast(&glBufferSubData) },
    .{ .name = "glMapBufferRange", .ptr = @ptrCast(&glMapBufferRange) },
    .{ .name = "glUnmapBuffer", .ptr = @ptrCast(&glUnmapBuffer) },
    .{ .name = "glFlushMappedBufferRange", .ptr = @ptrCast(&glFlushMappedBufferRange) },
    .{ .name = "glGetBufferParameteriv", .ptr = @ptrCast(&glGetBufferParameteriv) },
    .{ .name = "glBindTexture", .ptr = @ptrCast(&glBindTexture) },
    .{ .name = "glTexBuffer", .ptr = @ptrCast(&glTexBuffer) },
    .{ .name = "glDeleteTextures", .ptr = @ptrCast(&glDeleteTextures) },
    .{ .name = "glTexParameteri", .ptr = @ptrCast(&glTexParameteri) },
    .{ .name = "glTexParameterf", .ptr = @ptrCast(&glTexParameterf) },
    .{ .name = "glTexImage2D", .ptr = @ptrCast(&glTexImage2D) },
    .{ .name = "glTexSubImage2D", .ptr = @ptrCast(&glTexSubImage2D) },
    .{ .name = "glGetTexLevelParameteriv", .ptr = @ptrCast(&glGetTexLevelParameteriv) },
    .{ .name = "glSamplerParameteri", .ptr = @ptrCast(&glSamplerParameteri) },
    .{ .name = "glSamplerParameterf", .ptr = @ptrCast(&glSamplerParameterf) },
    .{ .name = "glShaderSource", .ptr = @ptrCast(&glShaderSource) },
    .{ .name = "glBeginQuery", .ptr = @ptrCast(&glBeginQuery) },
    .{ .name = "glEndQuery", .ptr = @ptrCast(&glEndQuery) },
    .{ .name = "glDeleteQueries", .ptr = @ptrCast(&glDeleteQueries) },
    .{ .name = "glGetQueryObjectiv", .ptr = @ptrCast(&glGetQueryObjectiv) },
    .{ .name = "glGetQueryObjectuiv", .ptr = @ptrCast(&glGetQueryObjectuiv) },
    .{ .name = "glGetQueryObjecti64v", .ptr = @ptrCast(&glGetQueryObjecti64v) },
    .{ .name = "glGetQueryObjectui64v", .ptr = @ptrCast(&glGetQueryObjectui64v) },
    .{ .name = "glVertexAttrib1d", .ptr = @ptrCast(&glVertexAttrib1d) },
    .{ .name = "glVertexAttrib1dv", .ptr = @ptrCast(&glVertexAttrib1dv) },
    .{ .name = "glVertexAttrib1s", .ptr = @ptrCast(&glVertexAttrib1s) },
    .{ .name = "glVertexAttrib1sv", .ptr = @ptrCast(&glVertexAttrib1sv) },
    .{ .name = "glVertexAttrib2d", .ptr = @ptrCast(&glVertexAttrib2d) },
    .{ .name = "glVertexAttrib2dv", .ptr = @ptrCast(&glVertexAttrib2dv) },
    .{ .name = "glVertexAttrib2s", .ptr = @ptrCast(&glVertexAttrib2s) },
    .{ .name = "glVertexAttrib2sv", .ptr = @ptrCast(&glVertexAttrib2sv) },
    .{ .name = "glVertexAttrib3d", .ptr = @ptrCast(&glVertexAttrib3d) },
    .{ .name = "glVertexAttrib3dv", .ptr = @ptrCast(&glVertexAttrib3dv) },
    .{ .name = "glVertexAttrib3s", .ptr = @ptrCast(&glVertexAttrib3s) },
    .{ .name = "glVertexAttrib3sv", .ptr = @ptrCast(&glVertexAttrib3sv) },
    .{ .name = "glVertexAttrib4Nbv", .ptr = @ptrCast(&glVertexAttrib4Nbv) },
    .{ .name = "glVertexAttrib4Niv", .ptr = @ptrCast(&glVertexAttrib4Niv) },
    .{ .name = "glVertexAttrib4Nsv", .ptr = @ptrCast(&glVertexAttrib4Nsv) },
    .{ .name = "glVertexAttrib4Nub", .ptr = @ptrCast(&glVertexAttrib4Nub) },
    .{ .name = "glVertexAttrib4Nubv", .ptr = @ptrCast(&glVertexAttrib4Nubv) },
    .{ .name = "glVertexAttrib4Nuiv", .ptr = @ptrCast(&glVertexAttrib4Nuiv) },
    .{ .name = "glVertexAttrib4Nusv", .ptr = @ptrCast(&glVertexAttrib4Nusv) },
    .{ .name = "glVertexAttrib4bv", .ptr = @ptrCast(&glVertexAttrib4bv) },
    .{ .name = "glVertexAttrib4d", .ptr = @ptrCast(&glVertexAttrib4d) },
    .{ .name = "glVertexAttrib4dv", .ptr = @ptrCast(&glVertexAttrib4dv) },
    .{ .name = "glVertexAttrib4iv", .ptr = @ptrCast(&glVertexAttrib4iv) },
    .{ .name = "glVertexAttrib4s", .ptr = @ptrCast(&glVertexAttrib4s) },
    .{ .name = "glVertexAttrib4sv", .ptr = @ptrCast(&glVertexAttrib4sv) },
    .{ .name = "glVertexAttrib4ubv", .ptr = @ptrCast(&glVertexAttrib4ubv) },
    .{ .name = "glVertexAttrib4uiv", .ptr = @ptrCast(&glVertexAttrib4uiv) },
    .{ .name = "glVertexAttrib4usv", .ptr = @ptrCast(&glVertexAttrib4usv) },
    .{ .name = "glVertexAttribI1i", .ptr = @ptrCast(&glVertexAttribI1i) },
    .{ .name = "glVertexAttribI1iv", .ptr = @ptrCast(&glVertexAttribI1iv) },
    .{ .name = "glVertexAttribI1ui", .ptr = @ptrCast(&glVertexAttribI1ui) },
    .{ .name = "glVertexAttribI1uiv", .ptr = @ptrCast(&glVertexAttribI1uiv) },
    .{ .name = "glVertexAttribI2i", .ptr = @ptrCast(&glVertexAttribI2i) },
    .{ .name = "glVertexAttribI2iv", .ptr = @ptrCast(&glVertexAttribI2iv) },
    .{ .name = "glVertexAttribI2ui", .ptr = @ptrCast(&glVertexAttribI2ui) },
    .{ .name = "glVertexAttribI2uiv", .ptr = @ptrCast(&glVertexAttribI2uiv) },
    .{ .name = "glVertexAttribI3i", .ptr = @ptrCast(&glVertexAttribI3i) },
    .{ .name = "glVertexAttribI3iv", .ptr = @ptrCast(&glVertexAttribI3iv) },
    .{ .name = "glVertexAttribI3ui", .ptr = @ptrCast(&glVertexAttribI3ui) },
    .{ .name = "glVertexAttribI3uiv", .ptr = @ptrCast(&glVertexAttribI3uiv) },
    .{ .name = "glVertexAttribI4bv", .ptr = @ptrCast(&glVertexAttribI4bv) },
    .{ .name = "glVertexAttribI4sv", .ptr = @ptrCast(&glVertexAttribI4sv) },
    .{ .name = "glVertexAttribI4ubv", .ptr = @ptrCast(&glVertexAttribI4ubv) },
    .{ .name = "glVertexAttribI4usv", .ptr = @ptrCast(&glVertexAttribI4usv) },
    .{ .name = "glVertexAttribP1ui", .ptr = @ptrCast(&glVertexAttribP1ui) },
    .{ .name = "glVertexAttribP1uiv", .ptr = @ptrCast(&glVertexAttribP1uiv) },
    .{ .name = "glVertexAttribP2ui", .ptr = @ptrCast(&glVertexAttribP2ui) },
    .{ .name = "glVertexAttribP2uiv", .ptr = @ptrCast(&glVertexAttribP2uiv) },
    .{ .name = "glVertexAttribP3ui", .ptr = @ptrCast(&glVertexAttribP3ui) },
    .{ .name = "glVertexAttribP3uiv", .ptr = @ptrCast(&glVertexAttribP3uiv) },
    .{ .name = "glVertexAttribP4ui", .ptr = @ptrCast(&glVertexAttribP4ui) },
    .{ .name = "glVertexAttribP4uiv", .ptr = @ptrCast(&glVertexAttribP4uiv) },
};
