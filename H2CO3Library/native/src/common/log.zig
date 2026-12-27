const std = @import("std");
const c = @import("c");

pub const ANDROID_LOG_DEBUG: c_int = 3;
pub const ANDROID_LOG_INFO: c_int = 4;
pub const ANDROID_LOG_WARN: c_int = 5;
pub const ANDROID_LOG_ERROR: c_int = 6;

extern fn h2co3LauncherWriteLog(msg: [*c]const u8) void;

/// Always-safe logcat logging. Never touches any uninitialized FILE*.
pub fn logcat(prio: c_int, tag: [*:0]const u8, comptime fmt: []const u8, args: anytype) void {
    var buf: [1536]u8 = undefined;
    const slice = std.fmt.bufPrint(&buf, fmt, args) catch "log formatting error";
    const n = @min(slice.len, buf.len - 1);
    buf[n] = 0;
    _ = c.__android_log_print(prio, tag, "%s", &buf);
}

/// Internal launcher log: routes to libh2co3_launcher.so's logger pipe (or logcat fallback).
/// Only call from libraries that link libh2co3_launcher.so.
pub fn launcher(comptime fmt: []const u8, args: anytype) void {
    var buf: [1536]u8 = undefined;
    const slice = std.fmt.bufPrint(&buf, fmt, args) catch "log formatting error";
    const n = @min(slice.len, buf.len - 1);
    buf[n] = 0;
    h2co3LauncherWriteLog(&buf);
}
