//! OSMesa rendering bridge (Zink / Gallium drivers) with pre-lock → render → glFinish → post → pre-lock cycle.
const std = @import("std");
const c = @import("c");
const common = @import("common");
const environ = @import("environ.zig");
const osmesa_loader = @import("osmesa_loader.zig");

const log = environ.log;
const TAG: [*:0]const u8 = "pojavexec-OSMBridge";

pub const OsmRenderWindow = extern struct {
    state: u8,
    nativeSurface: ?*c.ANativeWindow,
    newNativeSurface: ?*c.ANativeWindow,
    buffer: c.ANativeWindow_Buffer,
    last_stride: c_int,
    disable_rendering: bool,
    context: ?*anyopaque,
    next: ?*OsmRenderWindow,
    locked_to_window: bool,
    backing: ?[*]u8,
    backing_cap: usize,
    backing_w: c_int,
    backing_h: c_int,
};

const AndroidNativeBase = extern struct {
    magic: c_int,
    version: c_int,
    reserved: [4]?*anyopaque,
    incRef: ?*anyopaque,
    decRef: ?*anyopaque,
};

const NativeWindowPrefix = extern struct {
    common: AndroidNativeBase,
    flags: u32,
    minSwapInterval: c_int,
    maxSwapInterval: c_int,
    xdpi: f32,
    ydpi: f32,
    oem: [4]isize,
    setSwapInterval: ?*const fn (?*c.ANativeWindow, c_int) callconv(.c) c_int,
};

threadlocal var current_bundle: ?*OsmRenderWindow = null;
var list_head: ?*OsmRenderWindow = null;
var main_bundle: ?*OsmRenderWindow = null;

pub fn osm_init() bool {
    return osmesa_loader.loadOsMesa();
}

pub fn osm_get_current() ?*anyopaque {
    if (current_bundle) |b| return @ptrCast(b);
    return null;
}

pub fn osm_init_context(share: ?*anyopaque) ?*anyopaque {
    if (!osm_init()) return null;
    const create_ctx = osmesa_loader.OSMesaCreateContext_p orelse return null;

    const raw = c.calloc(1, @sizeOf(OsmRenderWindow)) orelse return null;
    const b: *OsmRenderWindow = @ptrCast(@alignCast(raw));
    b.state = common.abi.STATE_RENDERER_ALIVE;
    b.disable_rendering = true;

    var share_ctx: ?*anyopaque = null;
    if (share) |sp| {
        const sb: *OsmRenderWindow = @ptrCast(@alignCast(sp));
        share_ctx = sb.context;
    }

    const ctx = create_ctx(osmesa_loader.GL_RGBA, share_ctx);
    if (ctx == null) {
        log.logcat(log.ANDROID_LOG_ERROR, TAG, "OSMesaCreateContext failed", .{});
        c.free(b);
        return null;
    }
    b.context = ctx;

    environ.lockBridge();
    b.next = list_head;
    list_head = b;
    environ.unlockBridge();

    return @ptrCast(b);
}

pub fn setNativeWindowSwapIntervalImpl(native_window: ?*c.ANativeWindow, swap_interval: c_int) callconv(.c) void {
    if (c.getenv("POJAV_VSYNC_IN_ZINK") == null or native_window == null) return;

    const nw: *NativeWindowPrefix = @ptrCast(@alignCast(native_window.?));
    const magic: c_int = 0x5f776e64; // '_', 'w', 'n', 'd'
    if (nw.common.magic != magic) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "ANativeWindow magic mismatch (0x{x})", .{nw.common.magic});
        return;
    }
    const min_version: c_int = @intCast(@offsetOf(NativeWindowPrefix, "setSwapInterval") + @sizeOf(usize));
    if (nw.common.version < min_version) {
        log.logcat(log.ANDROID_LOG_WARN, TAG, "ANativeWindow version too small ({d} < {d})", .{ nw.common.version, min_version });
        return;
    }
    if (nw.setSwapInterval) |f| {
        const rc = f(native_window, swap_interval);
        if (rc != 0) {
            log.logcat(log.ANDROID_LOG_WARN, TAG, "setSwapInterval returned {d}", .{rc});
        }
    }
}

fn swapSurfacesLocked(bundle: *OsmRenderWindow) void {
    if (bundle.locked_to_window) {
        if (bundle.nativeSurface) |ns| _ = c.ANativeWindow_unlockAndPost(ns);
        bundle.locked_to_window = false;
    }

    const old_native = bundle.nativeSurface;
    if (bundle.newNativeSurface) |nw| {
        // Ownership of nw's 1 ref moves from newNativeSurface to nativeSurface (no extra acquire).
        bundle.newNativeSurface = null;
        bundle.nativeSurface = nw;
        _ = c.ANativeWindow_setBuffersGeometry(nw, 0, 0, c.AHARDWAREBUFFER_FORMAT_R8G8B8X8_UNORM);
        bundle.disable_rendering = false;
    } else {
        bundle.nativeSurface = null;
        bundle.disable_rendering = true;
    }
    bundle.buffer = std.mem.zeroes(c.ANativeWindow_Buffer);

    if (old_native) |on| c.ANativeWindow_release(on);
}

fn applyWindowBufferLocked(bundle: *OsmRenderWindow) void {
    const make_cur = osmesa_loader.OSMesaMakeCurrent_p orelse return;
    _ = make_cur(bundle.context, bundle.buffer.bits, osmesa_loader.GL_UNSIGNED_BYTE, bundle.buffer.width, bundle.buffer.height);
    if (osmesa_loader.OSMesaPixelStore_p) |ps| {
        const row_len = if (bundle.buffer.stride > 0) bundle.buffer.stride else bundle.buffer.width;
        ps(osmesa_loader.OSMESA_ROW_LENGTH, row_len);
        ps(osmesa_loader.OSMESA_Y_UP, 0);
        bundle.last_stride = row_len;
    }
}

fn applyBackingLocked(bundle: *OsmRenderWindow) void {
    var w: usize = @intCast(@max(1, @min(16384, environ.getSavedWidth())));
    const h: usize = @intCast(@max(1, @min(16384, environ.getSavedHeight())));
    // Cap total pixel count to avoid absurd multi-GB backing allocations.
    if (w > 32 * 1024 * 1024 / h) w = 32 * 1024 * 1024 / h;
    if (w == 0) w = 1;
    const bytes = w * h * 4;

    if (bundle.backing == null or bundle.backing_cap < bytes) {
        if (c.malloc(bytes)) |raw| {
            _ = c.memset(raw, 0, bytes);
            if (bundle.backing) |old_b| c.free(@ptrCast(old_b));
            bundle.backing = @ptrCast(raw);
            bundle.backing_cap = bytes;
            bundle.backing_w = @intCast(w);
            bundle.backing_h = @intCast(h);
        }
    }

    // Use whichever dimensions actually fit in the currently allocated backing memory.
    var use_w: c_int = @intCast(w);
    var use_h: c_int = @intCast(h);
    if (bundle.backing == null or bundle.backing_w < 1 or bundle.backing_h < 1 or @as(usize, @intCast(bundle.backing_w)) * @as(usize, @intCast(bundle.backing_h)) * 4 > bundle.backing_cap) {
        return;
    }
    if (bundle.backing_cap < w * h * 4) {
        use_w = bundle.backing_w;
        use_h = bundle.backing_h;
    }

    const make_cur = osmesa_loader.OSMesaMakeCurrent_p orelse return;
    _ = make_cur(bundle.context, @ptrCast(bundle.backing.?), osmesa_loader.GL_UNSIGNED_BYTE, use_w, use_h);
    if (osmesa_loader.OSMesaPixelStore_p) |ps| {
        ps(osmesa_loader.OSMESA_ROW_LENGTH, use_w);
        ps(osmesa_loader.OSMESA_Y_UP, 0);
        bundle.last_stride = use_w;
    }
}

/// Bind context to a valid draw target. Never double-locks a window buffer that is already locked.
/// Caller must hold bridge_mutex.
fn bindBundleTargetLocked(bundle: *OsmRenderWindow) void {
    if (bundle.state == common.abi.STATE_RENDERER_NEW_WINDOW or bundle.newNativeSurface != null) {
        if (bundle == main_bundle and bundle.newNativeSurface == null) {
            if (environ.pojav_environ) |p| {
                if (p.pojavWindow) |w| environ.handWindowRefLocked(&bundle.newNativeSurface, w);
            }
        }
        swapSurfacesLocked(bundle);
        bundle.state = common.abi.STATE_RENDERER_ALIVE;
    }

    // Already holding a valid lock on nativeSurface? Just rebind OSMesa to it, never lock twice.
    if (bundle.locked_to_window and bundle.nativeSurface != null and bundle.buffer.bits != null and bundle.buffer.width > 0 and bundle.buffer.height > 0) {
        applyWindowBufferLocked(bundle);
        return;
    }

    if (bundle.nativeSurface != null and !bundle.disable_rendering) {
        bundle.buffer = std.mem.zeroes(c.ANativeWindow_Buffer);
        const rc = c.ANativeWindow_lock(bundle.nativeSurface.?, &bundle.buffer, null);
        if (rc == 0 and bundle.buffer.bits != null and bundle.buffer.width > 0 and bundle.buffer.height > 0) {
            bundle.locked_to_window = true;
            applyWindowBufferLocked(bundle);
            return;
        }
        // Lock failed: fall back to heap backing until surface changes.
        bundle.locked_to_window = false;
        bundle.disable_rendering = true;
    }

    applyBackingLocked(bundle);
}

pub fn osm_make_current(bundle_ptr: ?*anyopaque) void {
    if (!osm_init()) return;

    environ.lockBridge();
    defer environ.unlockBridge();

    if (bundle_ptr == null) {
        if (osmesa_loader.OSMesaMakeCurrent_p) |f| _ = f(null, null, 0, 0, 0);
        current_bundle = null;
        return;
    }

    const bundle: *OsmRenderWindow = @ptrCast(@alignCast(bundle_ptr.?));
    current_bundle = bundle;
    if (main_bundle == null) {
        main_bundle = bundle;
        if (environ.pojav_environ) |p| p.mainWindowBundle = @ptrCast(bundle);
    }
    if (bundle == main_bundle and bundle.nativeSurface == null and bundle.newNativeSurface == null) {
        if (environ.pojav_environ) |p| {
            if (p.pojavWindow) |w| environ.handWindowRefLocked(&bundle.newNativeSurface, w);
        }
    }
    bindBundleTargetLocked(bundle);
    bundle.state = common.abi.STATE_RENDERER_ALIVE;
}

pub fn osm_swap_buffers() void {
    const bundle = current_bundle orelse return;
    environ.lockBridge();
    defer environ.unlockBridge();

    if (osmesa_loader.glFinish_p) |gf| gf();

    // Post the frame that the application just rendered into.
    if (bundle.locked_to_window) {
        if (bundle.nativeSurface) |ns| {
            const rc = c.ANativeWindow_unlockAndPost(ns);
            bundle.locked_to_window = false;
            if (rc != 0) {
                log.logcat(log.ANDROID_LOG_WARN, TAG, "ANativeWindow_unlockAndPost failed ({d}); switching to backing buffer", .{rc});
                c.ANativeWindow_release(ns);
                bundle.nativeSurface = null;
                bundle.disable_rendering = true;
            }
        } else {
            bundle.locked_to_window = false;
        }
    }

    if (bundle.state == common.abi.STATE_RENDERER_NEW_WINDOW or bundle.newNativeSurface != null) {
        if (bundle == main_bundle and bundle.newNativeSurface == null) {
            if (environ.pojav_environ) |p| {
                if (p.pojavWindow) |w| environ.handWindowRefLocked(&bundle.newNativeSurface, w);
            }
        }
        swapSurfacesLocked(bundle);
        bundle.state = common.abi.STATE_RENDERER_ALIVE;
    }

    // Pre-lock and bind the next frame's target so drawing always hits valid memory.
    bindBundleTargetLocked(bundle);
}

pub fn osm_setup_window() void {
    environ.lockBridge();
    defer environ.unlockBridge();

    const mb = main_bundle orelse return;
    mb.state = common.abi.STATE_RENDERER_NEW_WINDOW;
    if (environ.pojav_environ) |p| {
        if (p.pojavWindow) |w| {
            environ.handWindowRefLocked(&mb.newNativeSurface, w);
        }
    }
}

pub fn osm_swap_interval(swap_interval: c_int) void {
    environ.lockBridge();
    defer environ.unlockBridge();

    if (main_bundle) |mb| {
        if (mb.nativeSurface) |ns| {
            setNativeWindowSwapIntervalImpl(ns, swap_interval);
        }
    }
}

pub fn osm_terminate() void {
    environ.lockBridge();
    defer environ.unlockBridge();

    if (osmesa_loader.OSMesaMakeCurrent_p) |f| _ = f(null, null, 0, 0, 0);

    var it = list_head;
    while (it) |b| {
        const next = b.next;
        if (b.locked_to_window and b.nativeSurface != null) {
            _ = c.ANativeWindow_unlockAndPost(b.nativeSurface.?);
            b.locked_to_window = false;
        }
        if (b.context != null and osmesa_loader.OSMesaDestroyContext_p != null) {
            osmesa_loader.OSMesaDestroyContext_p.?(b.context);
        }
        if (b.nativeSurface) |ns| c.ANativeWindow_release(ns);
        if (b.newNativeSurface) |nns| c.ANativeWindow_release(nns);
        if (b.backing) |bp| c.free(@ptrCast(bp));
        b.backing = null;
        b.backing_cap = 0;
        c.free(b);
        it = next;
    }
    list_head = null;
    main_bundle = null;
    current_bundle = null;
}
