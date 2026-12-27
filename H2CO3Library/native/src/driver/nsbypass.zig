//! Linker namespace bypass for Turnip on arm64, plus ELF SONAME patching helpers.
//! Safety rules enforced here:
//! - No mprotect on executable mappings (never triggers Android W^X / SELinux execmod).
//! - Branch / PLT decoding is bounded to mapped executable ranges in /proc/self/maps
//!   (and readable ranges for GOT slots) and at most 256 instruction steps.
//! - arm64-only namespace logic; other ABIs return false / safe dlopen fallback.
//! - Caller-owned fds are never closed by patch_elf_soname; owned fds closed exactly once.
const std = @import("std");
const builtin = @import("builtin");
const c = @import("c");
const common = @import("common");
const log = common.log;

const SEARCH_PATH = "/system/lib64";

const CreateNamespaceFn = *const fn (
    [*c]const u8, // name
    [*c]const u8, // ld_library_path
    [*c]const u8, // default_library_path
    u64, // type
    [*c]const u8, // permitted_when_isolated_path
    ?*c.struct_android_namespace_t, // parent
    ?*const anyopaque, // caller_addr
) callconv(.c) ?*c.struct_android_namespace_t;

const LinkNamespacesFn = *const fn (
    ?*c.struct_android_namespace_t, // namespace_from
    ?*c.struct_android_namespace_t, // namespace_to
    [*c]const u8, // shared_libs_sonames
) callconv(.c) ?*anyopaque;

const LoaderDlopenFn = *const fn ([*c]const u8, c_int, ?*const anyopaque) callconv(.c) ?*anyopaque;

var ns_once: c.pthread_once_t = 0;
var ns_mutex: c.pthread_mutex_t = undefined;
var driver_namespace: ?*c.struct_android_namespace_t = null;
var unique_counter: std.atomic.Value(u32) = .init(1);

fn initNsMutex() callconv(.c) void {
    _ = c.pthread_mutex_init(&ns_mutex, null);
}

fn ensureNsMutex() void {
    _ = c.pthread_once(&ns_once, &initNsMutex);
}

pub fn getDriverNamespace() ?*c.struct_android_namespace_t {
    ensureNsMutex();
    _ = c.pthread_mutex_lock(&ns_mutex);
    defer _ = c.pthread_mutex_unlock(&ns_mutex);
    return driver_namespace;
}

fn writeHex(out: *[8]u8, value: u64, comptime digits: usize) void {
    const chars = "0123456789abcdef";
    comptime std.debug.assert(digits <= 8);
    var i: usize = 0;
    while (i < digits) : (i += 1) {
        const shift: u6 = @intCast((digits - 1 - i) * 4);
        out[i] = chars[@intCast((value >> shift) & 0xF)];
    }
}

fn loadU32Le(addr: u64) u32 {
    const p: *align(1) const [4]u8 = @ptrFromInt(@as(usize, @intCast(addr)));
    return std.mem.readInt(u32, p, .little);
}

fn loadU64Le(addr: u64) u64 {
    const p: *align(1) const [8]u8 = @ptrFromInt(@as(usize, @intCast(addr)));
    return std.mem.readInt(u64, p, .little);
}

const MapEntry = struct {
    start: usize,
    end: usize,
    path_off: usize,
    path_len: usize,
    is_read: bool,
    is_exec: bool,
};

const MapsSnapshot = struct {
    text: []u8,
    entries: []MapEntry,
    count: usize,

    fn deinit(self: *MapsSnapshot) void {
        c.free(self.text.ptr);
        c.free(self.entries.ptr);
    }

    fn isExec(self: *const MapsSnapshot, addr: u64) bool {
        if (addr == 0 or addr > std.math.maxInt(usize)) return false;
        const a: usize = @intCast(addr);
        for (self.entries[0..self.count]) |e| {
            if (e.is_exec and a >= e.start and a < e.end) return true;
        }
        return false;
    }

    fn isReadable(self: *const MapsSnapshot, addr: u64) bool {
        if (addr == 0 or addr > std.math.maxInt(usize)) return false;
        const a: usize = @intCast(addr);
        for (self.entries[0..self.count]) |e| {
            if (e.is_read and a >= e.start and a < e.end) return true;
        }
        return false;
    }
};

fn loadMapsSnapshot() ?MapsSnapshot {
    const fd = c.open64("/proc/self/maps", c.O_RDONLY | c.O_CLOEXEC);
    if (fd < 0) return null;
    defer _ = c.close(fd);

    var cap: usize = 256 * 1024;
    const max_cap: usize = 8 * 1024 * 1024;
    var raw: ?*anyopaque = c.malloc(cap) orelse return null;
    var total: usize = 0;
    while (true) {
        if (total == cap) {
            if (cap >= max_cap) break;
            const next_cap = cap * 2;
            const grown = c.realloc(raw, next_cap) orelse break;
            raw = grown;
            cap = next_cap;
        }
        const n = c.read(fd, @as([*]u8, @ptrCast(@alignCast(raw.?))) + total, cap - total);
        if (n < 0) {
            if (c.__errno().* == c.EINTR) continue;
            c.free(raw);
            return null;
        }
        if (n == 0) break;
        total += @intCast(n);
    }

    const max_entries: usize = 16384;
    const raw_entries = c.malloc(max_entries * @sizeOf(MapEntry)) orelse {
        c.free(raw);
        return null;
    };
    var snap: MapsSnapshot = .{
        .text = @as([*]u8, @ptrCast(@alignCast(raw.?)))[0..total],
        .entries = @as([*]MapEntry, @ptrCast(@alignCast(raw_entries)))[0..max_entries],
        .count = 0,
    };

    var line_it = std.mem.splitScalar(u8, snap.text, '\n');
    while (line_it.next()) |line| {
        if (snap.count >= max_entries) break;
        const dash = std.mem.indexOfScalar(u8, line, '-') orelse continue;
        var pos = dash + 1;
        while (pos < line.len and line[pos] == ' ') pos += 1;
        const end_start = pos;
        while (pos < line.len and line[pos] != ' ') pos += 1;
        if (pos >= line.len) continue;
        const end_stop = pos;
        pos += 1;
        if (pos + 4 > line.len) continue;
        const perms = line[pos .. pos + 4];

        // Skip offset, dev, inode fields to reach optional pathname.
        pos += 4;
        var fields_left: usize = 3;
        while (fields_left > 0 and pos < line.len) {
            while (pos < line.len and line[pos] == ' ') pos += 1;
            while (pos < line.len and line[pos] != ' ') pos += 1;
            fields_left -= 1;
        }
        while (pos < line.len and line[pos] == ' ') pos += 1;
        var path_end = line.len;
        while (path_end > pos and (line[path_end - 1] == ' ' or line[path_end - 1] == '\r')) path_end -= 1;

        const s_val = std.fmt.parseInt(usize, line[0..dash], 16) catch continue;
        const e_val = std.fmt.parseInt(usize, line[end_start..end_stop], 16) catch continue;
        if (e_val <= s_val) continue;

        snap.entries[snap.count] = .{
            .start = s_val,
            .end = e_val,
            .path_off = pos,
            .path_len = path_end - pos,
            .is_read = perms[0] == 'r',
            .is_exec = perms[2] == 'x',
        };
        snap.count += 1;
    }
    return snap;
}

/// Bounded resolver for __loader_dlopen starting from dlsym("libdl.so", "dlopen").
/// Follows B/BL branches and ADRP+LDR+BR PLT trampolines inside mapped executable
/// pages, stopping at the first target outside the libdl module mapping span.
fn findLoaderDlopenArm64(dlopen_addr: usize) ?LoaderDlopenFn {
    var snap = loadMapsSnapshot() orelse return null;
    defer snap.deinit();

    // Locate module span of dlopen (by file pathname if present, else single segment).
    var mod_min: u64 = dlopen_addr;
    var mod_max: u64 = dlopen_addr + 4;
    var anchor_path: []const u8 = "";
    var found_anchor = false;
    for (snap.entries[0..snap.count]) |e| {
        if (e.is_exec and dlopen_addr >= e.start and dlopen_addr < e.end) {
            anchor_path = snap.text[e.path_off .. e.path_off + e.path_len];
            mod_min = e.start;
            mod_max = e.end;
            found_anchor = true;
            break;
        }
    }
    if (!found_anchor) return null;

    if (anchor_path.len > 0) {
        for (snap.entries[0..snap.count]) |e| {
            const p = snap.text[e.path_off .. e.path_off + e.path_len];
            if (std.mem.eql(u8, p, anchor_path)) {
                if (e.start < mod_min) mod_min = e.start;
                if (e.end > mod_max) mod_max = e.end;
            }
        }
    }

    const inModule = struct {
        fn check(addr: u64, lo: u64, hi: u64) bool {
            return addr >= lo and addr < hi;
        }
    }.check;

    var pc: u64 = dlopen_addr;
    var steps: usize = 0;
    while (steps < 256) : (steps += 1) {
        if (pc & 3 != 0 or !snap.isExec(pc)) return null;
        const instr = loadU32Le(pc);

        // 1) Unconditional B / BL with proper 26-bit sign extension.
        if (common.arm64.decodeBOrBlOffset(instr)) |off| {
            const target = common.arm64.addSignedAddr(pc, off);
            if (!snap.isExec(target)) return null;
            if (!inModule(target, mod_min, mod_max)) {
                return @ptrFromInt(@as(usize, @intCast(target)));
            }
            pc = target;
            continue;
        }

        // 2) PLT trampoline: ADRP Xn, page ; LDR Xt, [Xn, #off] ; [ADD ...] ; BR Xt
        if (common.arm64.decodeAdrpPage(instr, pc)) |page| {
            const adrp_rd: u32 = instr & 0x1F;
            var jumped = false;
            var next_pc: u64 = 0;
            var j: u64 = 1;
            while (j <= 4 and !jumped) : (j += 1) {
                const sub_pc = pc + j * 4;
                if (!snap.isExec(sub_pc)) break;
                const sub = loadU32Le(sub_pc);
                if (common.arm64.decodeLdrXUnsignedOffset(sub)) |ldr_off| {
                    const rn: u32 = (sub >> 5) & 0x1F;
                    const rt: u32 = sub & 0x1F;
                    if (rn == adrp_rd) {
                        var k: u64 = 1;
                        while (k <= 3) : (k += 1) {
                            const br_pc = sub_pc + k * 4;
                            if (!snap.isExec(br_pc)) break;
                            const br_instr = loadU32Le(br_pc);
                            if (common.arm64.decodeBrReg(br_instr)) |br_reg| {
                                if (@as(u32, br_reg) == rt) {
                                    const slot = page + ldr_off;
                                    if (slot & 7 != 0 or !snap.isReadable(slot)) break;
                                    const fn_ptr = loadU64Le(slot);
                                    if (!snap.isExec(fn_ptr)) break;
                                    next_pc = fn_ptr;
                                    jumped = true;
                                }
                                break;
                            }
                        }
                    }
                }
                if (common.arm64.decodeBrReg(sub) != null) break;
            }
            if (jumped) {
                if (!inModule(next_pc, mod_min, mod_max)) {
                    return @ptrFromInt(@as(usize, @intCast(next_pc)));
                }
                pc = next_pc;
                continue;
            }
        }

        // Plain BR Xn with unknown register value: stop safely rather than guess.
        if (common.arm64.decodeBrReg(instr) != null) return null;

        pc += 4;
    }
    return null;
}

fn createNamespaceLocal(
    create_fn: CreateNamespaceFn,
    name: [*:0]const u8,
    ld_library_path: [*:0]const u8,
    default_library_path: [*:0]const u8,
    kind: u64,
    permitted_when_isolated_path: [*:0]const u8,
    parent: ?*c.struct_android_namespace_t,
) ?*c.struct_android_namespace_t {
    // @returnAddress() is an address inside libdriver_helper.so (omit_frame_pointer=false).
    const caller_addr: ?*const anyopaque = @ptrFromInt(@returnAddress());
    return create_fn(name, ld_library_path, default_library_path, kind, permitted_when_isolated_path, parent, caller_addr);
}

pub fn nsLoad(lib_search_path: [*c]const u8) bool {
    ensureNsMutex();
    if (lib_search_path == null or lib_search_path[0] == 0) {
        log.logcat(log.ANDROID_LOG_WARN, "driver_helper", "linker_ns_load: empty lib_search_path", .{});
        return false;
    }

    if (comptime builtin.target.cpu.arch != .aarch64) {
        log.logcat(log.ANDROID_LOG_WARN, "driver_helper", "linker_ns_load: namespace bypass only supported on arm64", .{});
        return false;
    } else {
        _ = c.pthread_mutex_lock(&ns_mutex);
        defer _ = c.pthread_mutex_unlock(&ns_mutex);

        if (driver_namespace != null) {
            return true; // already created
        }

        const caller_addr: ?*const anyopaque = @ptrFromInt(@returnAddress());

        // Resolve dlopen address from libdl.so handle.
        const libdl_handle = c.dlopen("libdl.so", c.RTLD_LAZY | c.RTLD_LOCAL);
        if (libdl_handle == null) {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: failed to dlopen libdl.so", .{});
            return false;
        }
        defer _ = c.dlclose(libdl_handle);

        _ = c.dlerror();
        const dlopen_sym = c.dlsym(libdl_handle, "dlopen");
        if (dlopen_sym == null) {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: dlsym(dlopen) failed: {s}", .{errStrSlice()});
            return false;
        }

        const loader_dlopen_ptr = findLoaderDlopenArm64(@intFromPtr(dlopen_sym)) orelse {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: bounded PLT scan for __loader_dlopen failed", .{});
            return false;
        };
        const loader_dlopen: LoaderDlopenFn = loader_dlopen_ptr;

        var ld_android_handle = loader_dlopen("ld-android.so", c.RTLD_LAZY, caller_addr);
        if (ld_android_handle == null) {
            ld_android_handle = c.dlopen("ld-android.so", c.RTLD_LAZY | c.RTLD_LOCAL);
        }
        if (ld_android_handle == null) {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: failed to load ld-android.so: {s}", .{errStrSlice()});
            return false;
        }
        defer _ = c.dlclose(ld_android_handle);

        _ = c.dlerror();
        const create_sym = c.dlsym(ld_android_handle, "__loader_android_create_namespace");
        const link_sym = c.dlsym(ld_android_handle, "__loader_android_link_namespaces");
        if (create_sym == null or link_sym == null) {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: missing __loader_android_create/link_namespaces", .{});
            return false;
        }
        const create_ns: CreateNamespaceFn = @ptrCast(@alignCast(create_sym.?));
        const link_ns: LinkNamespacesFn = @ptrCast(@alignCast(link_sym.?));

        var full_path_buf: [4096]u8 = undefined;
        const search_span = std.mem.span(@as([*:0]const u8, @ptrCast(lib_search_path)));
        const full_path = std.fmt.bufPrintSentinel(&full_path_buf, "{s}:{s}", .{ SEARCH_PATH, search_span }, 0) catch {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: search path too long", .{});
            return false;
        };

        const ns_ptr = createNamespaceLocal(
            create_ns,
            "driver_namespace",
            full_path.ptr,
            full_path.ptr,
            3,
            "/system/:/data/:/vendor/:/apex/",
            null,
        );
        if (ns_ptr == null) {
            log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "linker_ns_load: android_create_namespace returned NULL", .{});
            return false;
        }

        // Never pass a NULL namespace to android_link_namespaces (checked above).
        _ = link_ns(ns_ptr, null, "ld-android.so");
        _ = link_ns(ns_ptr, null, "libnativeloader.so");
        _ = link_ns(ns_ptr, null, "libnativeloader_lazy.so");

        driver_namespace = ns_ptr;
        log.logcat(log.ANDROID_LOG_INFO, "driver_helper", "linker_ns_load: driver namespace ready ({*})", .{ns_ptr});
        return true;
    }
}

pub fn nsDlopen(name: [*c]const u8, flag: c_int) ?*anyopaque {
    if (name == null or name[0] == 0) return null;
    const ns = getDriverNamespace();
    if (ns == null) {
        // Explicit null-namespace fallback (never USE_NAMESPACE with NULL ns).
        return c.dlopen(name, flag);
    }
    var extinfo: c.android_dlextinfo = std.mem.zeroes(c.android_dlextinfo);
    extinfo.flags = @as(u64, @intCast(c.ANDROID_DLEXT_USE_NAMESPACE));
    extinfo.library_namespace = ns;
    return c.android_dlopen_ext(name, flag, &extinfo);
}

pub fn nsDlopenUnique(tmpdir: [*c]const u8, name: [*c]const u8, flags: c_int) ?*anyopaque {
    if (name == null or name[0] == 0) return null;
    const ns = getDriverNamespace();
    if (ns == null) {
        return c.dlopen(name, flags);
    }
    if (tmpdir == null or tmpdir[0] == 0) return null;

    const tmp_span = std.mem.span(@as([*:0]const u8, @ptrCast(tmpdir)));
    var path_buf: [4096]u8 = undefined;
    var hex_buf: [8]u8 = undefined;
    var patch_fd: c_int = -1;
    var chosen_slice: []const u8 = "";

    var attempt: usize = 0;
    while (attempt < 64) : (attempt += 1) {
        const id: u64 = unique_counter.fetchAdd(1, .monotonic);
        writeHex(&hex_buf, id, 8);
        const slice = std.fmt.bufPrintSentinel(&path_buf, "{s}/h2co3_{s}_p.so", .{ tmp_span, hex_buf[0..] }, 0) catch return null;
        const path_c: [*:0]const u8 = slice.ptr;
        const fd = c.open64(path_c, c.O_RDWR | c.O_CREAT | c.O_EXCL | c.O_CLOEXEC, @as(c.mode_t, 0o600));
        if (fd >= 0) {
            patch_fd = fd;
            chosen_slice = hex_buf[0..];
            // Unlink immediately so no temporary files accumulate on disk. The open fd
            // (and /proc/self/fd/N with USE_LIBRARY_FD) remains valid until closed.
            _ = c.unlink(path_c);
            break;
        }
        if (c.__errno().* != c.EEXIST) return null;
    }
    if (patch_fd < 0) return null;
    defer _ = c.close(patch_fd); // single close on every path (after dlopen on success)

    // Open the real loader library to copy from.
    var real_fd: c_int = -1;
    var src_buf: [4096]u8 = undefined;
    if (name[0] == '/') {
        real_fd = c.open64(name, c.O_RDONLY | c.O_CLOEXEC);
    } else {
        const name_span = std.mem.span(@as([*:0]const u8, @ptrCast(name)));
        const roots = [_][]const u8{ SEARCH_PATH, "/vendor/lib64", "/system/product/lib64" };
        for (roots) |root| {
            const s = std.fmt.bufPrintSentinel(&src_buf, "{s}/{s}", .{ root, name_span }, 0) catch continue;
            real_fd = c.open64(s.ptr, c.O_RDONLY | c.O_CLOEXEC);
            if (real_fd >= 0) break;
        }
    }
    if (real_fd < 0) {
        const name_span_log = std.mem.span(@as([*:0]const u8, @ptrCast(name)));
        log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "nsDlopenUnique: failed to open source {s}: {s}", .{ name_span_log, errStrSlice() });
        return null;
    }
    defer _ = c.close(real_fd); // caller (patch_elf_soname) never closes real_fd

    if (!patchFileWithHex(patch_fd, real_fd, chosen_slice)) {
        log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "nsDlopenUnique: SONAME patch failed", .{});
        return null;
    }

    var extinfo: c.android_dlextinfo = std.mem.zeroes(c.android_dlextinfo);
    extinfo.flags = @as(u64, @intCast(
        c.ANDROID_DLEXT_USE_NAMESPACE | c.ANDROID_DLEXT_USE_LIBRARY_FD | c.ANDROID_DLEXT_FORCE_LOAD,
    ));
    extinfo.library_fd = patch_fd;
    extinfo.library_namespace = ns;

    var fd_path_buf: [64]u8 = undefined;
    const fd_path = std.fmt.bufPrintSentinel(&fd_path_buf, "/proc/self/fd/{d}", .{patch_fd}, 0) catch return null;

    const handle = c.android_dlopen_ext(fd_path.ptr, flags, &extinfo);
    if (handle == null) {
        log.logcat(log.ANDROID_LOG_ERROR, "driver_helper", "nsDlopenUnique: android_dlopen_ext failed: {s}", .{errStrSlice()});
    }
    return handle;
}

fn errStrSlice() []const u8 {
    const e = c.dlerror();
    if (e == null) return "(no dlerror)";
    return std.mem.span(@as([*:0]const u8, @ptrCast(e)));
}

fn readFullAt(fd: c_int, dst: []u8) bool {
    var done: usize = 0;
    while (done < dst.len) {
        const n = c.pread64(fd, @ptrCast(dst.ptr + done), dst.len - done, @as(c.off64_t, @intCast(done)));
        if (n < 0) {
            if (c.__errno().* == c.EINTR) continue;
            return false;
        }
        if (n == 0) return false; // unexpected EOF / short read
        done += @intCast(n);
    }
    return true;
}

fn writeFullAt(fd: c_int, src: []const u8) bool {
    var done: usize = 0;
    while (done < src.len) {
        const n = c.pwrite64(fd, @ptrCast(src.ptr + done), src.len - done, @as(c.off64_t, @intCast(done)));
        if (n < 0) {
            if (c.__errno().* == c.EINTR) continue;
            return false;
        }
        if (n == 0) return false;
        done += @intCast(n);
    }
    return true;
}

fn patchFileWithHex(patchfd: c_int, realfd: c_int, hex_prefix: []const u8) bool {
    if (patchfd < 0 or realfd < 0 or hex_prefix.len < 3) return false;

    var st: c.struct_stat64 = std.mem.zeroes(c.struct_stat64);
    if (c.fstat64(realfd, &st) != 0) return false;
    if (st.st_size < 64 or st.st_size > 512 * 1024 * 1024) return false;
    const size: usize = @intCast(st.st_size);

    const raw = c.malloc(size) orelse return false;
    defer c.free(raw);
    const buf: []u8 = @as([*]u8, @ptrCast(@alignCast(raw)))[0..size];

    if (!readFullAt(realfd, buf)) return false;
    if (!common.elf_patch.patchSoname(buf, hex_prefix)) return false;

    if (c.ftruncate64(patchfd, @as(c.off64_t, @intCast(size))) != 0) return false;
    if (!writeFullAt(patchfd, buf)) return false;

    _ = c.lseek64(patchfd, 0, c.SEEK_SET);
    return true;
}

pub fn patchElfSoname(patchfd: c_int, realfd: c_int, patchid: u16) bool {
    // Legacy wrote the first 3 characters of snprintf("%03x", patchid):
    // patchid=7 -> "007" -> "liblinkerhook.so" becomes "007linkerhook.so".
    var raw_hex: [8]u8 = undefined;
    const hex = std.fmt.bufPrint(&raw_hex, "{x}", .{patchid}) catch return false;
    var padded: [8]u8 = .{ '0', '0', '0', '0', '0', '0', '0', '0' };
    const pad_n: usize = if (hex.len < 3) 3 - hex.len else 0;
    @memcpy(padded[pad_n .. pad_n + hex.len], hex);
    const sprb: [3]u8 = padded[0..3].*;
    // Never close patchfd or realfd: both are owned by the caller.
    return patchFileWithHex(patchfd, realfd, sprb[0..]);
}
