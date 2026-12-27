//! Pure Zig UTF helpers (no libc imports so `zig test` runs on the host).
const std = @import("std");

/// In-place sanitizer for Modified UTF-8 passed to JNI NewStringUTF.
/// Operates strictly within `buf` bounds; never reads past slice end.
pub fn sanitizeModifiedUtf8(buf: []u8) void {
    var i: usize = 0;
    while (i < buf.len) {
        const b0 = buf[i];
        if (b0 == 0) {
            // Embedded NUL would truncate NewStringUTF; turn into space.
            buf[i] = ' ';
            i += 1;
            continue;
        }
        if (b0 < 0x80) {
            i += 1;
            continue;
        }
        if (b0 >= 0xC2 and b0 <= 0xDF) {
            // 2-byte sequence (also allow C0 80 for encoded NUL)
            if (i + 1 < buf.len and (buf[i + 1] & 0xC0) == 0x80) {
                i += 2;
            } else {
                buf[i] = '?';
                i += 1;
            }
            continue;
        }
        if (b0 == 0xC0) {
            // Allow only C0 80 (Modified UTF-8 NUL); other C0 overlongs become '?'
            if (i + 1 < buf.len and buf[i + 1] == 0x80) {
                i += 2;
            } else {
                buf[i] = '?';
                i += 1;
            }
            continue;
        }
        if (b0 >= 0xE0 and b0 <= 0xEF) {
            // 3-byte sequence (includes CESU-8 surrogate halves)
            if (i + 2 < buf.len and (buf[i + 1] & 0xC0) == 0x80 and (buf[i + 2] & 0xC0) == 0x80) {
                // Reject UTF-8 overlongs E0 80..9F except keep safe BMP range check loose for NewStringUTF
                if (b0 == 0xE0 and buf[i + 1] < 0xA0) {
                    buf[i] = '?';
                    i += 1;
                    continue;
                }
                i += 3;
            } else {
                buf[i] = '?';
                i += 1;
            }
            continue;
        }
        // Stray continuation bytes, 0xF0.. (4-byte UTF-8 is not Modified UTF-8), 0xF5..0xFF
        buf[i] = '?';
        i += 1;
    }
}

/// Decode standard UTF-8 (plus CESU-8 surrogate code units) into UTF-16 code units.
/// Invalid/truncated sequences emit U+FFFD and advance one byte. Never reads past input.
/// Returns number of u16 units written (never exceeds out.len).
pub fn utf8ToUtf16(input: []const u8, out: []u16) usize {
    var i: usize = 0;
    var n: usize = 0;
    while (i < input.len and n < out.len) {
        const b0 = input[i];
        if (b0 < 0x80) {
            out[n] = @as(u16, b0);
            n += 1;
            i += 1;
        } else if (b0 >= 0xC2 and b0 <= 0xDF) {
            if (i + 1 < input.len and (input[i + 1] & 0xC0) == 0x80) {
                const cp: u21 = (@as(u21, b0 & 0x1F) << 6) | @as(u21, input[i + 1] & 0x3F);
                out[n] = @intCast(cp);
                n += 1;
                i += 2;
            } else {
                out[n] = 0xFFFD;
                n += 1;
                i += 1;
            }
        } else if (b0 >= 0xE0 and b0 <= 0xEF) {
            if (i + 2 < input.len and (input[i + 1] & 0xC0) == 0x80 and (input[i + 2] & 0xC0) == 0x80) {
                const cp: u21 = (@as(u21, b0 & 0x0F) << 12) | (@as(u21, input[i + 1] & 0x3F) << 6) | @as(u21, input[i + 2] & 0x3F);
                if (b0 == 0xE0 and cp < 0x800) {
                    out[n] = 0xFFFD;
                    n += 1;
                    i += 1;
                } else {
                    // Surrogates (0xD800..0xDFFF) are written through as individual UTF-16 units
                    // so CESU-8 surrogate pairs naturally form a valid Java UTF-16 string.
                    out[n] = @intCast(cp);
                    n += 1;
                    i += 3;
                }
            } else {
                out[n] = 0xFFFD;
                n += 1;
                i += 1;
            }
        } else if (b0 >= 0xF0 and b0 <= 0xF4) {
            if (i + 3 < input.len and (input[i + 1] & 0xC0) == 0x80 and (input[i + 2] & 0xC0) == 0x80 and (input[i + 3] & 0xC0) == 0x80) {
                const cp: u21 = (@as(u21, b0 & 0x07) << 18) | (@as(u21, input[i + 1] & 0x3F) << 12) | (@as(u21, input[i + 2] & 0x3F) << 6) | @as(u21, input[i + 3] & 0x3F);
                if (cp < 0x10000 or cp > 0x10FFFF) {
                    out[n] = 0xFFFD;
                    n += 1;
                    i += 1;
                } else if (n + 1 >= out.len) {
                    // Not enough room for surrogate pair: do not write half pair, stop cleanly.
                    break;
                } else {
                    const v: u21 = cp - 0x10000;
                    out[n] = @intCast(0xD800 + (v >> 10));
                    out[n + 1] = @intCast(0xDC00 + (v & 0x3FF));
                    n += 2;
                    i += 4;
                }
            } else {
                out[n] = 0xFFFD;
                n += 1;
                i += 1;
            }
        } else {
            out[n] = 0xFFFD;
            n += 1;
            i += 1;
        }
    }
    return n;
}

/// Encode UTF-16 code units to standard UTF-8 into out (bounded).
/// Returns bytes written and never splits a surrogate pair across out capacity.
pub fn utf16ToUtf8(units: []const u16, out: []u8) usize {
    var i: usize = 0;
    var n: usize = 0;
    while (i < units.len) {
        var u: u21 = units[i];
        if (u >= 0xD800 and u <= 0xDBFF and i + 1 < units.len and units[i + 1] >= 0xDC00 and units[i + 1] <= 0xDFFF) {
            u = 0x10000 + ((u - 0xD800) << 10) + (@as(u21, units[i + 1]) - 0xDC00);
            i += 2;
        } else if (u >= 0xD800 and u <= 0xDFFF) {
            u = 0xFFFD;
            i += 1;
        } else {
            i += 1;
        }

        if (u < 0x80) {
            if (n + 1 > out.len) break;
            out[n] = @intCast(u);
            n += 1;
        } else if (u < 0x800) {
            if (n + 2 > out.len) break;
            out[n] = @intCast(0xC0 | (u >> 6));
            out[n + 1] = @intCast(0x80 | (u & 0x3F));
            n += 2;
        } else if (u < 0x10000) {
            if (n + 3 > out.len) break;
            out[n] = @intCast(0xE0 | (u >> 12));
            out[n + 1] = @intCast(0x80 | ((u >> 6) & 0x3F));
            out[n + 2] = @intCast(0x80 | (u & 0x3F));
            n += 3;
        } else {
            if (n + 4 > out.len) break;
            out[n] = @intCast(0xF0 | (u >> 18));
            out[n + 1] = @intCast(0x80 | ((u >> 12) & 0x3F));
            out[n + 2] = @intCast(0x80 | ((u >> 6) & 0x3F));
            out[n + 3] = @intCast(0x80 | (u & 0x3F));
            n += 4;
        }
    }
    return n;
}

test "sanitizeModifiedUtf8 bounds and invalid sequences" {
    // Truncated 3-byte sequence at end must not read past slice
    var a = [_]u8{ 'a', 0xE4, 0xB8 };
    sanitizeModifiedUtf8(&a);
    try std.testing.expectEqual(@as(u8, 'a'), a[0]);
    try std.testing.expectEqual(@as(u8, '?'), a[1]);

    var b = [_]u8{ 0xF0, 0x9F, 0x98, 0x80, 0 };
    sanitizeModifiedUtf8(&b);
    for (b[0..4]) |byte| try std.testing.expectEqual(@as(u8, '?'), byte);
    try std.testing.expectEqual(@as(u8, ' '), b[4]); // embedded NUL replaced

    var c = [_]u8{ 0xE4, 0xB8, 0xAD, 0xC0, 0x80 };
    sanitizeModifiedUtf8(&c);
    try std.testing.expectEqualSlices(u8, &[_]u8{ 0xE4, 0xB8, 0xAD, 0xC0, 0x80 }, &c);
}

test "utf8 <-> utf16 roundtrip with emoji and invalid bytes" {
    const src = "Hello 中文 😀!\x00";
    var u16buf: [64]u16 = undefined;
    const n = utf8ToUtf16(src, &u16buf);
    try std.testing.expect(n > 10);
    var out: [128]u8 = undefined;
    const m = utf16ToUtf8(u16buf[0..n], &out);
    try std.testing.expectEqualSlices(u8, src, out[0..m]);

    var bad: [16]u16 = undefined;
    const bn = utf8ToUtf16(&[_]u8{ 0xFF, 0xE4, 0xB8 }, &bad);
    try std.testing.expect(bn >= 2);
    try std.testing.expectEqual(@as(u16, 0xFFFD), bad[0]);

    // Capacity limit must never split surrogate pair
    var tiny: [1]u16 = undefined;
    const tn = utf8ToUtf16("😀", &tiny);
    try std.testing.expectEqual(@as(usize, 0), tn);
}

test "CESU-8 surrogate pair preserved" {
    // 😀 encoded as CESU-8: ED A0 BD ED B8 80
    var u16buf: [8]u16 = undefined;
    const n = utf8ToUtf16(&[_]u8{ 0xED, 0xA0, 0xBD, 0xED, 0xB8, 0x80 }, &u16buf);
    try std.testing.expectEqual(@as(usize, 2), n);
    var out: [8]u8 = undefined;
    const m = utf16ToUtf8(u16buf[0..n], &out);
    try std.testing.expectEqualSlices(u8, "😀", out[0..m]);
}
