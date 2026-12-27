//! Pure in-memory ELF64 SONAME patcher (little-endian).
//! Finds DT_SONAME via SHT_DYNAMIC section headers when present, and falls back
//! to PT_DYNAMIC + DT_STRTAB mapped through PT_LOAD segments when section headers
//! are stripped. Bounds-checks every offset before touching memory.

const std = @import("std");

fn readU16(buf: []const u8, off: usize) ?u16 {
    if (off + 2 > buf.len) return null;
    return std.mem.readInt(u16, buf[off..][0..2], .little);
}

fn readU32(buf: []const u8, off: usize) ?u32 {
    if (off + 4 > buf.len) return null;
    return std.mem.readInt(u32, buf[off..][0..4], .little);
}

fn readU64(buf: []const u8, off: usize) ?u64 {
    if (off + 8 > buf.len) return null;
    return std.mem.readInt(u64, buf[off..][0..8], .little);
}

fn vaddrToOffset(segments: []const Phdr, vaddr: u64) ?u64 {
    for (segments) |seg| {
        if (seg.p_type != PT_LOAD) continue;
        if (vaddr >= seg.vaddr and vaddr - seg.vaddr < seg.filesz) {
            const rel = vaddr - seg.vaddr;
            if (seg.offset + rel < seg.file_size) return seg.offset + rel;
        }
    }
    return null;
}

const PT_LOAD: u32 = 1;
const PT_DYNAMIC: u32 = 2;
const SHT_DYNAMIC: u32 = 6;
const DT_NULL: i64 = 0;
const DT_SONAME: i64 = 14;

const Phdr = struct {
    p_type: u32,
    offset: u64,
    vaddr: u64,
    filesz: u64,
    file_size: u64,
};

fn boundedStrLen(image: []const u8, start: usize, max_end: usize) ?usize {
    if (start >= image.len or start >= max_end) return null;
    const end_cap = @min(image.len, max_end);
    var i = start;
    while (i < end_cap) : (i += 1) {
        if (image[i] == 0) return i - start;
    }
    return null; // unterminated within strtab bounds
}

/// Overwrites the first N characters of DT_SONAME with `hex_prefix` (lowercase hex digits).
/// Never touches the terminating NUL, so the SONAME string length cannot grow.
/// `hex_prefix` should have at least 3 characters. Returns true on success.
pub fn patchSoname(image: []u8, hex_prefix: []const u8) bool {
    if (hex_prefix.len < 3 or image.len < 64) return false;
    if (!std.mem.eql(u8, image[0..4], &[_]u8{ 0x7F, 'E', 'L', 'F' })) return false;
    if (image[4] != 2 or image[5] != 1) return false; // ELFCLASS64, little-endian only

    const e_phoff: u64 = readU64(image, 32) orelse return false;
    const e_shoff: u64 = readU64(image, 40) orelse return false;
    const e_phentsize: u16 = readU16(image, 54) orelse return false;
    const e_phnum: u16 = readU16(image, 56) orelse return false;
    const e_shentsize: u16 = readU16(image, 58) orelse return false;
    const e_shnum: u16 = readU16(image, 60) orelse return false;

    // Collect PT_LOAD segments and PT_DYNAMIC location for fallback path.
    var segs_buf: [64]Phdr = undefined;
    var segs_count: usize = 0;
    var dyn_ph_off: u64 = 0;
    var dyn_ph_size: u64 = 0;

    if (e_phoff <= image.len and e_phentsize >= 56) {
        var i: usize = 0;
        while (i < e_phnum) : (i += 1) {
            const base_u64 = e_phoff + @as(u64, i) * @as(u64, e_phentsize);
            if (base_u64 + 56 > image.len) break;
            const base: usize = @intCast(base_u64);
            const p_type = readU32(image, base) orelse break;
            const p_offset = readU64(image, base + 8) orelse break;
            const p_vaddr = readU64(image, base + 16) orelse break;
            const p_filesz = readU64(image, base + 32) orelse break;
            if (p_type == PT_LOAD) {
                if (segs_count < segs_buf.len) {
                    segs_buf[segs_count] = .{ .p_type = p_type, .offset = p_offset, .vaddr = p_vaddr, .filesz = p_filesz, .file_size = image.len };
                    segs_count += 1;
                }
            } else if (p_type == PT_DYNAMIC) {
                dyn_ph_off = p_offset;
                dyn_ph_size = p_filesz;
            }
        }
    }
    const segs = segs_buf[0..segs_count];

    // 1) Prefer SHT_DYNAMIC from section headers.
    if (e_shoff > 0 and e_shnum > 0 and e_shentsize >= 64 and e_shoff < image.len) {
        var i: usize = 0;
        while (i < e_shnum) : (i += 1) {
            const sh_u64 = e_shoff + @as(u64, i) * @as(u64, e_shentsize);
            if (sh_u64 + 64 > image.len) break;
            const sh: usize = @intCast(sh_u64);
            const sh_type = readU32(image, sh + 4) orelse continue;
            if (sh_type != SHT_DYNAMIC) continue;
            const sh_offset: u64 = readU64(image, sh + 24) orelse continue;
            const sh_size: u64 = readU64(image, sh + 32) orelse continue;
            const sh_link: u32 = readU32(image, sh + 40) orelse continue;
            const sh_entsize: u64 = readU64(image, sh + 56) orelse continue;
            if (sh_link >= e_shnum or sh_entsize < 16) continue;
            const str_sh_u64 = e_shoff + @as(u64, sh_link) * @as(u64, e_shentsize);
            if (str_sh_u64 + 64 > image.len) continue;
            const str_sh: usize = @intCast(str_sh_u64);
            const str_off: u64 = readU64(image, str_sh + 24) orelse continue;
            const str_sz: u64 = readU64(image, str_sh + 32) orelse continue;
            if (str_off >= image.len or str_sz == 0 or str_sz > image.len - str_off) continue;

            if (patchInDynamic(image, sh_offset, sh_size, sh_entsize, str_off, str_sz, hex_prefix)) {
                return true;
            }
        }
    }

    // 2) Fallback to PT_DYNAMIC + DT_STRTAB mapped via PT_LOAD.
    if (dyn_ph_size >= 16 and segs.len > 0) {
        const strtab_vaddr = findStrtabVaddr(image, dyn_ph_off, dyn_ph_size) orelse return false;
        const strtab_off = vaddrToOffset(segs, strtab_vaddr) orelse return false;
        const strtab_end_off = findStrtabEndOffset(image, dyn_ph_off, dyn_ph_size, segs) orelse image.len;
        if (strtab_off < image.len and strtab_end_off > strtab_off) {
            return patchInDynamic(image, dyn_ph_off, dyn_ph_size, 16, strtab_off, strtab_end_off - strtab_off, hex_prefix);
        }
    }
    return false;
}

fn findStrtabVaddr(image: []const u8, dyn_off: u64, dyn_size: u64) ?u64 {
    var i: u64 = 0;
    while (i + 16 <= dyn_size) : (i += 16) {
        const off_u64 = dyn_off + i;
        if (off_u64 + 16 > image.len) return null;
        const off: usize = @intCast(off_u64);
        const tag: i64 = @bitCast(readU64(image, off) orelse return null);
        if (tag == DT_NULL) break;
        if (tag == 5) return readU64(image, off + 8); // DT_STRTAB
    }
    return null;
}

fn findStrtabEndOffset(image: []const u8, dyn_off: u64, dyn_size: u64, segs: []const Phdr) ?u64 {
    var strsz: u64 = 0;
    var i: u64 = 0;
    while (i + 16 <= dyn_size) : (i += 16) {
        const off_u64 = dyn_off + i;
        if (off_u64 + 16 > image.len) return null;
        const off: usize = @intCast(off_u64);
        const tag: i64 = @bitCast(readU64(image, off) orelse return null);
        if (tag == DT_NULL) break;
        if (tag == 10) strsz = readU64(image, off + 8) orelse 0; // DT_STRSZ
    }
    if (strsz == 0) return null;
    // Find strtab end mapped to file offset through PT_LOAD segments.
    const st_v = findStrtabVaddr(image, dyn_off, dyn_size) orelse return null;
    for (segs) |seg| {
        if (seg.p_type == PT_LOAD and st_v >= seg.vaddr and st_v - seg.vaddr < seg.filesz) {
            const st_off = seg.offset + (st_v - seg.vaddr);
            if (st_off + strsz <= image.len) return st_off + strsz;
            return image.len;
        }
    }
    return null;
}

fn patchInDynamic(
    image: []u8,
    dyn_off: u64,
    dyn_size: u64,
    entsize: u64,
    str_off: u64,
    str_sz: u64,
    hex_prefix: []const u8,
) bool {
    if (entsize == 0) return false;
    var k: u64 = 0;
    while (k * entsize + 16 <= dyn_size) : (k += 1) {
        const ent_u64 = dyn_off + k * entsize;
        if (ent_u64 + 16 > image.len) return false;
        const ent: usize = @intCast(ent_u64);
        const tag: i64 = @bitCast(readU64(image, ent) orelse return false);
        if (tag == DT_NULL) return false;
        if (tag == DT_SONAME) {
            const val: u64 = readU64(image, ent + 8) orelse return false;
            if (val >= str_sz) return false;
            const soname_off_u64 = str_off + val;
            if (soname_off_u64 >= image.len) return false;
            const soname_off: usize = @intCast(soname_off_u64);
            const str_end_u64 = str_off + str_sz;
            const max_end: usize = @intCast(@min(str_end_u64, image.len));
            const slen = boundedStrLen(image, soname_off, max_end) orelse return false;
            const write_n = @min(slen, hex_prefix.len);
            if (write_n == 0) return false;
            @memcpy(image[soname_off .. soname_off + write_n], hex_prefix[0..write_n]);
            return true;
        }
    }
    return false;
}

fn putU64(buf: []u8, off: usize, v: u64) void {
    std.mem.writeInt(u64, buf[off..][0..8], v, .little);
}

fn makeTestElf(with_sections: bool) [1024]u8 {
    var img = std.mem.zeroes([1024]u8);
    img[0] = 0x7F;
    img[1] = 'E';
    img[2] = 'L';
    img[3] = 'F';
    img[4] = 2;
    img[5] = 1;
    std.mem.writeInt(u16, img[16..18], 3, .little);
    std.mem.writeInt(u16, img[18..20], 183, .little);
    // Program headers at 64, two entries (PT_LOAD and PT_DYNAMIC)
    std.mem.writeInt(u64, img[32..40], 64, .little);
    std.mem.writeInt(u16, img[54..56], 56, .little);
    std.mem.writeInt(u16, img[56..58], 2, .little);
    // PT_LOAD mapping file offset 0 -> vaddr 0x400000, filesz 1024
    std.mem.writeInt(u32, img[64..68], PT_LOAD, .little);
    putU64(&img, 64 + 8, 0);
    putU64(&img, 64 + 16, 0x400000);
    putU64(&img, 64 + 32, 1024);
    // PT_DYNAMIC at file offset 256 (vaddr 0x400100), 5 entries * 16
    std.mem.writeInt(u32, img[120..124], PT_DYNAMIC, .little);
    putU64(&img, 120 + 8, 256);
    putU64(&img, 120 + 16, 0x400100);
    putU64(&img, 120 + 32, 80);

    // Dynamic entries: DT_STRTAB (strtab at file off 512 -> vaddr 0x400200), DT_STRSZ, DT_SONAME(val=0), DT_NULL
    putU64(&img, 256 + 0, 5);
    putU64(&img, 256 + 8, 0x400200);
    putU64(&img, 272 + 0, 10);
    putU64(&img, 272 + 8, 16);
    putU64(&img, 288 + 0, DT_SONAME);
    putU64(&img, 288 + 8, 1); // skip leading empty byte at strtab[0]
    const name = "libvulkan.so";
    @memcpy(img[513 .. 513 + name.len], name);
    img[513 + name.len] = 0;

    if (with_sections) {
        // Section headers at offset 768: 3 sections (null, dynamic, strtab)
        std.mem.writeInt(u64, img[40..48], 768, .little);
        std.mem.writeInt(u16, img[58..60], 64, .little);
        std.mem.writeInt(u16, img[60..62], 3, .little);
        // [1] SHT_DYNAMIC
        std.mem.writeInt(u32, img[64 * 0 + 768 + 64 + 4 ..][0..4], SHT_DYNAMIC, .little);
        putU64(&img, 768 + 64 + 24, 256);
        putU64(&img, 768 + 64 + 32, 80);
        std.mem.writeInt(u32, img[768 + 64 + 40 ..][0..4], 2, .little); // sh_link -> section 2
        putU64(&img, 768 + 64 + 56, 16);
        // [2] strtab
        putU64(&img, 768 + 128 + 24, 512);
        putU64(&img, 768 + 128 + 32, 16);
    }
    return img;
}

test "patch SONAME via section headers" {
    var img = makeTestElf(true);
    try std.testing.expect(patchSoname(&img, "1a2b3c4d"));
    try std.testing.expectEqualSlices(u8, "1a2b3c4dn.so", img[513..525]);
    try std.testing.expectEqual(@as(u8, 0), img[513 + 12]); // NUL intact
}

test "patch SONAME via PT_DYNAMIC fallback when stripped" {
    var img = makeTestElf(false);
    try std.testing.expect(patchSoname(&img, "00ff42aa"));
    try std.testing.expectEqualSlices(u8, "00ff42aa", img[513..521]);
}

test "patch SONAME rejects malformed ELF safely" {
    var img = makeTestElf(true);
    img[0] = 0;
    try std.testing.expect(!patchSoname(&img, "abcdef"));
}
