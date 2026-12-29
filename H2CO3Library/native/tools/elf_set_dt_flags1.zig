//! Host build utility: OR additional DF_1_* bits into DT_FLAGS_1 of an ELF shared object.
//! Usage: elf_set_dt_flags1 <input.so> <output.so> <hex_or_decimal_bits>
//! Equivalent to linking with `-z global` (for bits=0x2): DT_FLAGS_1 is updated in place
//! in PT_DYNAMIC without changing file size or section layout.
const std = @import("std");

fn rd16(buf: []const u8, off: usize) u16 {
    return std.mem.readInt(u16, buf[off..][0..2], .little);
}

fn rd32(buf: []const u8, off: usize) u32 {
    return std.mem.readInt(u32, buf[off..][0..4], .little);
}

fn rd64(buf: []const u8, off: usize) u64 {
    return std.mem.readInt(u64, buf[off..][0..8], .little);
}

fn wr32(buf: []u8, off: usize, value: u32) void {
    std.mem.writeInt(u32, buf[off..][0..4], value, .little);
}

fn wr64(buf: []u8, off: usize, value: u64) void {
    std.mem.writeInt(u64, buf[off..][0..8], value, .little);
}

fn parseBits(s: []const u8) !u64 {
    if (s.len >= 2 and s[0] == '0' and (s[1] == 'x' or s[1] == 'X')) {
        return std.fmt.parseInt(u64, s[2..], 16);
    }
    if (s.len > 1 and s[0] == '0') {
        return std.fmt.parseInt(u64, s, 8);
    }
    return std.fmt.parseInt(u64, s, 10);
}

/// Patches DT_FLAGS_1 in place. The buffer must contain a complete little-endian ELF image.
fn applyFlags(buf: []u8, bits: u64) !void {
    if (buf.len < 64 or !std.mem.eql(u8, buf[0..4], "\x7fELF")) return error.NotElf;
    if (buf[5] != 1) return error.NotLittleEndian;
    const is64 = switch (buf[4]) {
        1 => false,
        2 => true,
        else => return error.BadElfClass,
    };

    const phoff: u64 = if (is64) rd64(buf, 32) else rd32(buf, 28);
    const phentsize: u16 = if (is64) rd16(buf, 54) else rd16(buf, 42);
    const phnum: u16 = if (is64) rd16(buf, 56) else rd16(buf, 44);
    const min_phentsize: u16 = if (is64) 56 else 32;
    if (phnum != 0 and phentsize < min_phentsize) return error.BadPhdr;

    var dyn_off: u64 = 0;
    var dyn_size: u64 = 0;
    var found_dyn = false;
    var i: usize = 0;
    while (i < phnum) : (i += 1) {
        const off64 = std.math.add(u64, phoff, @as(u64, @intCast(i)) * @as(u64, phentsize)) catch return error.PhdrOutOfRange;
        if (off64 > buf.len or phentsize > buf.len - off64) return error.PhdrOutOfRange;
        const off: usize = @intCast(off64);
        if (rd32(buf, off) == 2) { // PT_DYNAMIC
            dyn_off = if (is64) rd64(buf, off + 8) else rd32(buf, off + 4);
            dyn_size = if (is64) rd64(buf, off + 32) else rd32(buf, off + 16);
            found_dyn = true;
            break;
        }
    }
    if (!found_dyn) return error.NoDynamic;
    if (dyn_off > buf.len or dyn_size > buf.len - dyn_off) return error.DynamicOutOfRange;

    const d_off: usize = @intCast(dyn_off);
    const d_size: usize = @intCast(dyn_size);
    const esz: usize = if (is64) 16 else 8;

    var patched = false;
    var pos: usize = d_off;
    while (pos + esz <= d_off + d_size) : (pos += esz) {
        const tag: u64 = if (is64) rd64(buf, pos) else rd32(buf, pos);
        if (tag == 0) break; // DT_NULL
        if (tag == 0x6ffffffb) { // DT_FLAGS_1
            if (is64) {
                wr64(buf, pos + 8, rd64(buf, pos + 8) | bits);
            } else {
                wr32(buf, pos + 4, rd32(buf, pos + 4) | @as(u32, @truncate(bits)));
            }
            patched = true;
            break;
        }
    }
    if (!patched) return error.Flags1NotFound;
}

pub fn main(init: std.process.Init) void {
    run(init) catch |err| {
        std.debug.print("elf_set_dt_flags1: {s}\n", .{@errorName(err)});
        std.process.exit(1);
    };
}

fn run(init: std.process.Init) !void {
    const arena = init.arena.allocator();
    const args = try init.minimal.args.toSlice(arena);
    if (args.len != 4) {
        std.debug.print("usage: elf_set_dt_flags1 <input.so> <output.so> <bits>\n", .{});
        std.process.exit(2);
    }
    const bits = parseBits(args[3]) catch return error.InvalidBits;
    const cwd = std.Io.Dir.cwd();
    const buf = try cwd.readFileAlloc(init.io, args[1], init.gpa, .unlimited);
    defer init.gpa.free(buf);
    try applyFlags(buf, bits);
    try cwd.writeFile(init.io, .{ .sub_path = args[2], .data = buf });
}

test "applyFlags patches ELF64 DT_FLAGS_1 in place" {
    var buf: [64 + 56 + 16 * 2]u8 = @splat(0);
    @memcpy(buf[0..4], "\x7fELF");
    buf[4] = 2; // ELFCLASS64
    buf[5] = 1; // little-endian
    // e_phoff = 64, e_phentsize = 56, e_phnum = 1
    std.mem.writeInt(u64, buf[32..40][0..8], 64, .little);
    std.mem.writeInt(u16, buf[54..56][0..2], 56, .little);
    std.mem.writeInt(u16, buf[56..58][0..2], 1, .little);
    // PT_DYNAMIC phdr at 64: p_type=2, p_offset=120, p_filesz=32
    std.mem.writeInt(u32, buf[64..68][0..4], 2, .little);
    std.mem.writeInt(u64, buf[72..80][0..8], 120, .little);
    std.mem.writeInt(u64, buf[96..104][0..8], 32, .little);
    // dynamic entry 0: DT_FLAGS_1 with value 1
    std.mem.writeInt(u64, buf[120..128][0..8], 0x6ffffffb, .little);
    std.mem.writeInt(u64, buf[128..136][0..8], 1, .little);
    // dynamic entry 1: DT_NULL (already zero)

    try applyFlags(&buf, 0x2);
    try std.testing.expectEqual(@as(u64, 0x3), std.mem.readInt(u64, buf[128..136][0..8], .little));
}
