//! Pure AArch64 instruction decoding helpers for bounded PLT/trampoline scanning.
//! No C/NDK imports so these run in host unit tests.

/// Decode unconditional immediate branch `B` or `BL` -> byte offset from instruction PC.
/// Properly sign-extends imm26 (two's complement 26-bit).
pub fn decodeBOrBlOffset(instr: u32) ?i64 {
    const top6 = instr & 0xFC000000;
    if (top6 != 0x94000000 and top6 != 0x14000000) return null;
    const imm26: u26 = @truncate(instr & 0x03FFFFFF);
    const signed26: i26 = @bitCast(imm26);
    return @as(i64, signed26) * 4;
}

pub fn isBl(instr: u32) bool {
    return (instr & 0xFC000000) == 0x94000000;
}

/// Decode ADRP target page address for given instruction PC (64-bit).
pub fn decodeAdrpPage(instr: u32, pc: u64) ?u64 {
    if ((instr & 0x9F000000) != 0x90000000) return null;
    const immlo: u64 = (instr >> 29) & 0x3;
    const immhi: u64 = (instr >> 5) & 0x7FFFF;
    const imm21: u21 = @intCast((immhi << 2) | immlo);
    const signed21: i21 = @bitCast(imm21);
    const page_base = pc & ~@as(u64, 0xFFF);
    const delta: i64 = @as(i64, signed21) * 4096;
    return @bitCast(@as(i64, @bitCast(page_base)) + delta);
}

/// Decode LDR Xt, [Xn, #imm12*8] (64-bit unsigned immediate offset) -> byte offset.
pub fn decodeLdrXUnsignedOffset(instr: u32) ?u32 {
    if ((instr & 0xFFC00000) != 0xF9400000) return null;
    return ((instr >> 10) & 0xFFF) * 8;
}

/// Match `BR Xn` (register indirect branch) and return register number.
pub fn decodeBrReg(instr: u32) ?u5 {
    if ((instr & 0xFFFFFC1F) != 0xD61F0000) return null;
    return @intCast((instr >> 5) & 0x1F);
}

pub fn addSignedAddr(base: u64, delta: i64) u64 {
    if (delta >= 0) {
        return base +% @as(u64, @intCast(delta));
    } else {
        return base -% @as(u64, @intCast(-delta));
    }
}

const std = @import("std");
test "BL and B sign extension" {
    try std.testing.expectEqual(@as(?i64, 8), decodeBOrBlOffset(0x94000002));
    try std.testing.expectEqual(@as(?i64, -4), decodeBOrBlOffset(0x97FFFFFF)); // BL -4
    try std.testing.expectEqual(@as(?i64, -4), decodeBOrBlOffset(0x17FFFFFF)); // B -4 (was broken upstream)
    try std.testing.expectEqual(@as(?i64, null), decodeBOrBlOffset(0xD503201F)); // NOP
}

test "ADRP + LDR offset decoding" {
    // adrp x16, page: imm = 1 page forward -> 0x90000010? compute simple immlo=1 immhi=0
    const instr: u32 = 0x90000000 | (1 << 29) | 16;
    try std.testing.expectEqual(@as(?u64, 0x9000), decodeAdrpPage(instr, 0x8123));
    // ldr x17, [x16, #8]
    try std.testing.expectEqual(@as(?u32, 8), decodeLdrXUnsignedOffset(0xF9400000 | (1 << 10) | 17));
    try std.testing.expectEqual(@as(?u5, 17), decodeBrReg(0xD61F0220));
}
