//! GLSL desktop (#version 330) -> OpenGL ES 3.0 / 3.1 source conversion for ZRender.
//! Pure std logic (host-unit-testable, no libc / EGL dependency).
const std = @import("std");

pub const Target = enum {
    es300,      // ES 3.0 context: shadow 2D texture fallback for TBO
    es310,      // ES 3.1 context without TBO extension: shadow 2D texture fallback
    es310_ext,  // ES 3.1 context + GL_EXT_texture_buffer: native TBO via EXT
    es310_oes,  // ES 3.1 context + GL_OES_texture_buffer: native TBO via OES
    es320,      // ES >= 3.2 context: native core TBO
};

fn usesNativeTbo(target: Target) bool {
    return switch (target) {
        .es310_ext, .es310_oes, .es320 => true,
        .es300, .es310 => false,
    };
}

fn versionDirective(target: Target) []const u8 {
    return switch (target) {
        .es300 => "#version 300 es\n",
        .es310, .es310_ext, .es310_oes => "#version 310 es\n",
        .es320 => "#version 320 es\n",
    };
}

const HeaderCommon =
    \\precision highp float;
    \\precision highp int;
    \\precision highp sampler2D;
    \\precision highp samplerCube;
    \\precision highp sampler3D;
    \\precision highp sampler2DArray;
    \\precision highp sampler2DShadow;
    \\precision highp isampler2D;
    \\precision highp usampler2D;
    \\
;

const HeaderTboPrecision =
    \\precision highp samplerBuffer;
    \\precision highp isamplerBuffer;
    \\precision highp usamplerBuffer;
    \\
;

fn isIdentStart(c: u8) bool {
    return (c >= 'a' and c <= 'z') or (c >= 'A' and c <= 'Z') or c == '_';
}

fn isIdentChar(c: u8) bool {
    return isIdentStart(c) or (c >= '0' and c <= '9');
}

fn isSpace(c: u8) bool {
    return c == ' ' or c == '\t' or c == '\r' or c == '\n' or c == 0x0b or c == 0x0c;
}

/// Strip `#version ...` preprocessor lines outside comments, keeping line breaks so
/// subsequent line numbers stay intact. Everything else is copied verbatim.
fn stripVersionDirectives(allocator: std.mem.Allocator, src: []const u8) ![]u8 {
    var out: std.ArrayListUnmanaged(u8) = .empty;
    errdefer out.deinit(allocator);

    var i: usize = 0;
    var line_start = true; // only whitespace (or nothing) seen so far on this line
    var in_block_comment = false;

    while (i < src.len) {
        const ch = src[i];
        if (in_block_comment) {
            if (ch == '*' and i + 1 < src.len and src[i + 1] == '/') {
                try out.appendSlice(allocator, "*/");
                i += 2;
                in_block_comment = false;
            } else {
                try out.append(allocator, ch);
                if (ch == '\n') line_start = true;
                i += 1;
            }
            continue;
        }

        if (ch == '/' and i + 1 < src.len and src[i + 1] == '/') {
            // Line comment: copy through newline (cannot start a #version directive).
            while (i < src.len and src[i] != '\n') : (i += 1) {
                try out.append(allocator, src[i]);
            }
            continue;
        }
        if (ch == '/' and i + 1 < src.len and src[i + 1] == '*') {
            try out.appendSlice(allocator, "/*");
            i += 2;
            in_block_comment = true;
            line_start = false;
            continue;
        }

        if (line_start and ch == '#') {
            // Find end of this directive line and check whether keyword is `version`.
            var j = i + 1;
            while (j < src.len and (src[j] == ' ' or src[j] == '\t')) : (j += 1) {}
            const kw_start = j;
            while (j < src.len and isIdentChar(src[j])) : (j += 1) {}
            if (std.mem.eql(u8, src[kw_start..j], "version")) {
                // Replace directive body with spaces (preserve column positions roughly), stop at '\n'.
                while (i < src.len and src[i] != '\n') : (i += 1) {
                    try out.append(allocator, ' ');
                }
                line_start = false;
                continue;
            }
        }

        try out.append(allocator, ch);
        if (ch == '\n') {
            line_start = true;
        } else if (line_start and (ch == ' ' or ch == '\t' or ch == '\r')) {
            // still at line start
        } else {
            line_start = false;
        }
        i += 1;
    }
    return out.toOwnedSlice(allocator);
}

/// Single-pass token-aware replacement of sampler buffer types (es300 only) and
/// legacy `texture2D(` / `textureCube(` convenience spellings (outside comments).
fn rewriteTokens(allocator: std.mem.Allocator, src: []const u8, target: Target) ![]u8 {
    var out: std.ArrayListUnmanaged(u8) = .empty;
    errdefer out.deinit(allocator);

    var i: usize = 0;
    var in_block_comment = false;
    while (i < src.len) {
        if (in_block_comment) {
            if (src[i] == '*' and i + 1 < src.len and src[i + 1] == '/') {
                try out.appendSlice(allocator, "*/");
                i += 2;
                in_block_comment = false;
            } else {
                try out.append(allocator, src[i]);
                i += 1;
            }
            continue;
        }
        if (src[i] == '/' and i + 1 < src.len and src[i + 1] == '/') {
            while (i < src.len and src[i] != '\n') : (i += 1) {
                try out.append(allocator, src[i]);
            }
            continue;
        }
        if (src[i] == '/' and i + 1 < src.len and src[i + 1] == '*') {
            try out.appendSlice(allocator, "/*");
            i += 2;
            in_block_comment = true;
            continue;
        }
        if (isIdentStart(src[i])) {
            const start = i;
            while (i < src.len and isIdentChar(src[i])) : (i += 1) {}
            const tok = src[start..i];
            if (!usesNativeTbo(target)) {
                if (std.mem.eql(u8, tok, "isamplerBuffer")) {
                    try out.appendSlice(allocator, "isampler2D");
                    continue;
                } else if (std.mem.eql(u8, tok, "usamplerBuffer")) {
                    try out.appendSlice(allocator, "usampler2D");
                    continue;
                } else if (std.mem.eql(u8, tok, "samplerBuffer")) {
                    try out.appendSlice(allocator, "sampler2D");
                    continue;
                }
            }
            if (std.mem.eql(u8, tok, "texture2D")) {
                try out.appendSlice(allocator, "texture");
                continue;
            } else if (std.mem.eql(u8, tok, "textureCube")) {
                try out.appendSlice(allocator, "texture");
                continue;
            }
            try out.appendSlice(allocator, tok);
            continue;
        }
        try out.append(allocator, src[i]);
        i += 1;
    }
    return out.toOwnedSlice(allocator);
}

const ParamSpan = struct { start: usize, end: usize };

/// Rewrite 2-argument `texelFetch(s, idx)` calls (only produced by TBO usage in ES 3.0)
/// into `texelFetch(s, ivec2((idx) & 255, (idx) >> 8), 0)` over a 256-wide shadow 2D texture.
/// Skips comments and respects nested brackets/parentheses. Never emits newlines.
fn rewriteTexelFetch(allocator: std.mem.Allocator, src: []const u8, target: Target) ![]u8 {
    if (usesNativeTbo(target)) return allocator.dupe(u8, src);

    var out: std.ArrayListUnmanaged(u8) = .empty;
    errdefer out.deinit(allocator);

    var i: usize = 0;
    var in_block_comment = false;
    while (i < src.len) {
        if (in_block_comment) {
            if (src[i] == '*' and i + 1 < src.len and src[i + 1] == '/') {
                try out.appendSlice(allocator, "*/");
                i += 2;
                in_block_comment = false;
            } else {
                try out.append(allocator, src[i]);
                i += 1;
            }
            continue;
        }
        if (src[i] == '/' and i + 1 < src.len and src[i + 1] == '/') {
            while (i < src.len and src[i] != '\n') : (i += 1) {
                try out.append(allocator, src[i]);
            }
            continue;
        }
        if (src[i] == '/' and i + 1 < src.len and src[i + 1] == '*') {
            try out.appendSlice(allocator, "/*");
            i += 2;
            in_block_comment = true;
            continue;
        }
        if (isIdentStart(src[i])) {
            const start = i;
            while (i < src.len and isIdentChar(src[i])) : (i += 1) {}
            const tok = src[start..i];
            if (std.mem.eql(u8, tok, "texelFetch")) {
                // Look ahead (skipping whitespace/comments) for '('.
                var p = i;
                skip_ws_comments(src, &p);
                if (p < src.len and src[p] == '(') {
                    // Parse argument spans up to matching ')'.
                    var params: [8]ParamSpan = undefined;
                    var nparams: usize = 0;
                    var overflow_params = false;
                    var arg_start = p + 1;
                    var depth: usize = 0;
                    var q = p + 1;
                    var in_c = false;
                    var closed = false;
                    var close_paren_pos: usize = 0;
                    while (q < src.len) {
                        if (in_c) {
                            if (src[q] == '*' and q + 1 < src.len and src[q + 1] == '/') {
                                in_c = false;
                                q += 2;
                            } else {
                                if (src[q] == '\n') {
                                    // keep line breaks verbatim later via slice copy; newline here is fine (rare in args)
                                }
                                q += 1;
                            }
                            continue;
                        }
                        if (src[q] == '/' and q + 1 < src.len and src[q + 1] == '/') {
                            while (q < src.len and src[q] != '\n') : (q += 1) {}
                            continue;
                        }
                        if (src[q] == '/' and q + 1 < src.len and src[q + 1] == '*') {
                            in_c = true;
                            q += 2;
                            continue;
                        }
                        const c = src[q];
                        if (c == '(' or c == '[' or c == '{') {
                            depth += 1;
                        } else if (c == ')' or c == ']' or c == '}') {
                            if (c == ')' and depth == 0) {
                                // last argument span [arg_start, q)
                                const a = trimSpan(src, arg_start, q);
                                if (a.end > a.start) {
                                    if (nparams < params.len) {
                                        params[nparams] = a;
                                        nparams += 1;
                                    } else overflow_params = true;
                                }
                                closed = true;
                                close_paren_pos = q + 1;
                                q += 1;
                                break;
                            }
                            if (depth > 0) depth -= 1;
                        } else if (c == ',' and depth == 0) {
                            const a = trimSpan(src, arg_start, q);
                            if (nparams < params.len) {
                                params[nparams] = a;
                                nparams += 1;
                            } else overflow_params = true;
                            arg_start = q + 1;
                        }
                        q += 1;
                    }

                    if (closed and nparams == 2 and !overflow_params) {
                        const p0 = src[params[0].start..params[0].end];
                        const p1 = src[params[1].start..params[1].end];
                        try out.appendSlice(allocator, "texelFetch(");
                        try out.appendSlice(allocator, p0);
                        try out.appendSlice(allocator, ", ivec2((");
                        try out.appendSlice(allocator, p1);
                        try out.appendSlice(allocator, ") & 255, (");
                        try out.appendSlice(allocator, p1);
                        try out.appendSlice(allocator, ") >> 8), 0)");
                        i = close_paren_pos;
                        continue;
                    } else if (closed) {
                        // Copy original text verbatim (preserves comments/line breaks).
                        try out.appendSlice(allocator, src[start..close_paren_pos]);
                        i = close_paren_pos;
                        continue;
                    }
                }
            }
            try out.appendSlice(allocator, tok);
            continue;
        }
        try out.append(allocator, src[i]);
        i += 1;
    }
    return out.toOwnedSlice(allocator);
}

fn trimSpan(src: []const u8, start_in: usize, end_in: usize) ParamSpan {
    var s = start_in;
    var e = end_in;
    while (s < e and isSpace(src[s])) : (s += 1) {}
    while (e > s and isSpace(src[e - 1])) : (e -= 1) {}
    return .{ .start = s, .end = e };
}

fn skip_ws_comments(src: []const u8, pos: *usize) void {
    var i = pos.*;
    while (i < src.len) {
        if (isSpace(src[i])) {
            i += 1;
        } else if (src[i] == '/' and i + 1 < src.len and src[i + 1] == '/') {
            while (i < src.len and src[i] != '\n') : (i += 1) {}
        } else if (src[i] == '/' and i + 1 < src.len and src[i + 1] == '*') {
            i += 2;
            while (i + 1 < src.len and !(src[i] == '*' and src[i + 1] == '/')) : (i += 1) {}
            if (i + 1 < src.len) i += 2;
        } else {
            break;
        }
    }
    pos.* = i;
}

// ==================== Implicit int -> float conversion (GLSL 330 -> GLSL ES) ====================
//
// Desktop GLSL 330 implicitly converts int/ivecN/uint/uvecN to float/vecN in binary arithmetic,
// assignments, initializers, return values, function arguments and ternary branches. GLSL ES
// (both 3.00 and 3.10) forbids these implicit conversions.
//
// This pass lexes GLSL into tokens (keeping preprocessor directive lines atomic and untouched),
// collects global/uniform/struct field types and user function overload signatures in a first
// pass, then walks statements with a scope stack and a Pratt expression parser. Types are
// resolved bottom-up over the arena AST (child indices always precede parent indices), and
// int-like subexpressions are wrapped in `float(...)`/`vecN(...)` (or `.0` appended to simple
// decimal integer literals) ONLY when the GLSL 330 rules above require it. Never converts
// unknown-typed nodes, never touches integer-only operators (`%`, `&`, `|`, `^`, `<<`, `>>`),
// never alters `out`/`inout` actual arguments, and never inserts newlines.

const BaseType = enum {
    int,
    uint,
    ivec2,
    ivec3,
    ivec4,
    uvec2,
    uvec3,
    uvec4,
    float,
    vec2,
    vec3,
    vec4,
    boolean,
    bvec2,
    bvec3,
    bvec4,
    mat2,
    mat3,
    mat4,
    mat2x3,
    mat2x4,
    mat3x2,
    mat3x4,
    mat4x2,
    mat4x3,
    sampler2d,
    sampler3d,
    samplercube,
    sampler2darray,
    samplershadow,
    samplerother,
    isampler,
    usampler,
    isamplerbuffer,
    usamplerbuffer,
    void_t,
    structure,
    unknown,
};

const Type = struct {
    base: BaseType = .unknown,
    is_array: bool = false,
};

fn floatWidth(t: Type) u8 {
    if (t.is_array) return 0;
    return switch (t.base) {
        .float => 1,
        .vec2 => 2,
        .vec3 => 3,
        .vec4 => 4,
        else => 0,
    };
}

fn intWidth(t: Type) u8 {
    if (t.is_array) return 0;
    return switch (t.base) {
        .int, .uint => 1,
        .ivec2, .uvec2 => 2,
        .ivec3, .uvec3 => 3,
        .ivec4, .uvec4 => 4,
        else => 0,
    };
}

fn floatTypeOfWidth(w: u8) Type {
    return .{ .base = switch (w) {
        2 => .vec2,
        3 => .vec3,
        4 => .vec4,
        else => .float,
    } };
}

fn intVecTypeOfWidth(w: u8) Type {
    return .{ .base = switch (w) {
        2 => .ivec2,
        3 => .ivec3,
        4 => .ivec4,
        else => .int,
    } };
}

fn typeFromName(name: []const u8) ?BaseType {
    const Entry = struct { n: []const u8, b: BaseType };
    const entries = [_]Entry{
        .{ .n = "float", .b = .float },
        .{ .n = "vec2", .b = .vec2 },
        .{ .n = "vec3", .b = .vec3 },
        .{ .n = "vec4", .b = .vec4 },
        .{ .n = "int", .b = .int },
        .{ .n = "ivec2", .b = .ivec2 },
        .{ .n = "ivec3", .b = .ivec3 },
        .{ .n = "ivec4", .b = .ivec4 },
        .{ .n = "uint", .b = .uint },
        .{ .n = "uvec2", .b = .uvec2 },
        .{ .n = "uvec3", .b = .uvec3 },
        .{ .n = "uvec4", .b = .uvec4 },
        .{ .n = "bool", .b = .boolean },
        .{ .n = "bvec2", .b = .bvec2 },
        .{ .n = "bvec3", .b = .bvec3 },
        .{ .n = "bvec4", .b = .bvec4 },
        .{ .n = "mat2", .b = .mat2 },
        .{ .n = "mat2x2", .b = .mat2 },
        .{ .n = "mat3", .b = .mat3 },
        .{ .n = "mat3x3", .b = .mat3 },
        .{ .n = "mat4", .b = .mat4 },
        .{ .n = "mat4x4", .b = .mat4 },
        .{ .n = "mat2x3", .b = .mat2x3 },
        .{ .n = "mat2x4", .b = .mat2x4 },
        .{ .n = "mat3x2", .b = .mat3x2 },
        .{ .n = "mat3x4", .b = .mat3x4 },
        .{ .n = "mat4x2", .b = .mat4x2 },
        .{ .n = "mat4x3", .b = .mat4x3 },
        .{ .n = "sampler2D", .b = .sampler2d },
        .{ .n = "sampler3D", .b = .sampler3d },
        .{ .n = "samplerCube", .b = .samplercube },
        .{ .n = "sampler2DArray", .b = .sampler2darray },
        .{ .n = "sampler2DShadow", .b = .samplershadow },
        .{ .n = "samplerCubeShadow", .b = .samplershadow },
        .{ .n = "sampler2DArrayShadow", .b = .samplershadow },
        .{ .n = "samplerBuffer", .b = .samplerother },
        .{ .n = "isampler2D", .b = .isampler },
        .{ .n = "isampler3D", .b = .isampler },
        .{ .n = "isamplerCube", .b = .isampler },
        .{ .n = "isampler2DArray", .b = .isampler },
        .{ .n = "isamplerBuffer", .b = .isamplerbuffer },
        .{ .n = "usampler2D", .b = .usampler },
        .{ .n = "usampler3D", .b = .usampler },
        .{ .n = "usamplerCube", .b = .usampler },
        .{ .n = "usampler2DArray", .b = .usampler },
        .{ .n = "usamplerBuffer", .b = .usamplerbuffer },
    };
    for (entries) |e| {
        if (std.mem.eql(u8, name, e.n)) return e.b;
    }
    return null;
}

fn eqAny(s: []const u8, comptime options: []const []const u8) bool {
    for (options) |o| {
        if (std.mem.eql(u8, s, o)) return true;
    }
    return false;
}

fn isQualifierWord(s: []const u8) bool {
    return eqAny(s, &.{
        "const",       "uniform",  "in",       "out",     "inout",     "varying",
        "attribute",   "flat",     "smooth",   "centroid", "highp",     "mediump",
        "lowp",        "invariant", "precise", "readonly", "writeonly", "coherent",
        "volatile",    "restrict", "shared",   "patch",   "sample",
    });
}

const TokKind = enum { ident, int_lit, float_lit, punct };

const Tok = struct {
    start: usize,
    end: usize,
    kind: TokKind,
};

fn tokenizeGlsl(allocator: std.mem.Allocator, src: []const u8) ![]Tok {
    var list: std.ArrayListUnmanaged(Tok) = .empty;
    errdefer list.deinit(allocator);

    var i: usize = 0;
    var line_start = true;
    while (i < src.len) {
        const ch = src[i];
        if (ch == '\n') {
            line_start = true;
            i += 1;
            continue;
        }
        if (isSpace(ch)) {
            i += 1;
            continue;
        }
        if (ch == '/' and i + 1 < src.len and src[i + 1] == '/') {
            while (i < src.len and src[i] != '\n') : (i += 1) {}
            continue;
        }
        if (ch == '/' and i + 1 < src.len and src[i + 1] == '*') {
            i += 2;
            while (i + 1 < src.len and !(src[i] == '*' and src[i + 1] == '/')) : (i += 1) {
                if (src[i] == '\n') line_start = true;
            }
            if (i + 1 < src.len) i += 2;
            continue;
        }
        if (line_start and ch == '#') {
            // Skip entire preprocessor directive line (including backslash continuations).
            line_start = true;
            while (i < src.len) {
                if (src[i] == '\n') {
                    // Count preceding backslashes (ignoring \r) to detect line continuation.
                    var k = i;
                    while (k > 0 and src[k - 1] == '\r') : (k -= 1) {}
                    var bs = false;
                    if (k > 0 and src[k - 1] == '\\') bs = true;
                    i += 1;
                    if (!bs) break;
                    continue;
                }
                i += 1;
            }
            line_start = true;
            continue;
        }
        line_start = false;

        if (isIdentStart(ch)) {
            const s = i;
            while (i < src.len and isIdentChar(src[i])) : (i += 1) {}
            try list.append(allocator, .{ .start = s, .end = i, .kind = .ident });
            continue;
        }
        if ((ch >= '0' and ch <= '9') or (ch == '.' and i + 1 < src.len and src[i + 1] >= '0' and src[i + 1] <= '9')) {
            const s = i;
            var is_float = false;
            if (ch == '0' and i + 1 < src.len and (src[i + 1] == 'x' or src[i + 1] == 'X')) {
                i += 2;
                while (i < src.len and std.ascii.isHex(src[i])) : (i += 1) {}
            } else {
                while (i < src.len and src[i] >= '0' and src[i] <= '9') : (i += 1) {}
                if (i < src.len and src[i] == '.') {
                    is_float = true;
                    i += 1;
                    while (i < src.len and src[i] >= '0' and src[i] <= '9') : (i += 1) {}
                }
                if (i < src.len and (src[i] == 'e' or src[i] == 'E')) {
                    var p = i + 1;
                    if (p < src.len and (src[p] == '+' or src[p] == '-')) p += 1;
                    if (p < src.len and src[p] >= '0' and src[p] <= '9') {
                        is_float = true;
                        i = p + 1;
                        while (i < src.len and src[i] >= '0' and src[i] <= '9') : (i += 1) {}
                    }
                }
            }
            if (i < src.len and (src[i] == 'u' or src[i] == 'U')) {
                i += 1;
            } else if (i < src.len and (src[i] == 'f' or src[i] == 'F')) {
                is_float = true;
                i += 1;
            } else if (is_float and i + 1 < src.len and src[i] == 'l' and (src[i + 1] == 'f' or src[i + 1] == 'F')) {
                i += 2;
            }
            try list.append(allocator, .{ .start = s, .end = i, .kind = if (is_float) .float_lit else .int_lit });
            continue;
        }

        // Multi-char punctuation (longest first).
        const two: []const u8 = src[i .. i + @min(@as(usize, 2), src.len - i)];
        const three: []const u8 = src[i .. i + @min(@as(usize, 3), src.len - i)];
        if (std.mem.eql(u8, three, "<<=") or std.mem.eql(u8, three, ">>=")) {
            try list.append(allocator, .{ .start = i, .end = i + 3, .kind = .punct });
            i += 3;
            continue;
        }
        if (eqAny(two, &.{ "<<", ">>", "<=", ">=", "==", "!=", "&&", "||", "++", "--", "+=", "-=", "*=", "/=", "&=", "|=", "^=", "%=" })) {
            try list.append(allocator, .{ .start = i, .end = i + 2, .kind = .punct });
            i += 2;
            continue;
        }
        try list.append(allocator, .{ .start = i, .end = i + 1, .kind = .punct });
        i += 1;
    }
    return list.toOwnedSlice(allocator);
}

/// Precompute matching bracket indices for (), [] and {}.
fn computeBracketMatches(allocator: std.mem.Allocator, src: []const u8, toks: []const Tok) ![]usize {
    const m = try allocator.alloc(usize, toks.len);
    for (m, 0..) |*slot, idx| slot.* = idx;
    var stack: std.ArrayListUnmanaged(usize) = .empty;
    defer stack.deinit(allocator);
    for (toks, 0..) |t, idx| {
        if (t.kind != .punct) continue;
        const txt = src[t.start..t.end];
        if (txt.len == 1 and (txt[0] == '(' or txt[0] == '[' or txt[0] == '{')) {
            try stack.append(allocator, idx);
        } else if (txt.len == 1 and (txt[0] == ')' or txt[0] == ']' or txt[0] == '}')) {
            if (stack.items.len > 0) {
                const open = stack.items[stack.items.len - 1];
                const otxt = src[toks[open].start..toks[open].end];
                const ok = (otxt[0] == '(' and txt[0] == ')') or
                    (otxt[0] == '[' and txt[0] == ']') or
                    (otxt[0] == '{' and txt[0] == '}');
                if (ok) {
                    _ = stack.pop();
                    m[open] = idx;
                    m[idx] = open;
                }
            }
        }
    }
    return m;
}

fn tokText(src: []const u8, toks: []const Tok, idx: usize) []const u8 {
    const t = toks[idx];
    return src[t.start..t.end];
}

fn isPunctAt(src: []const u8, toks: []const Tok, idx: usize, s: []const u8) bool {
    const t = toks[idx];
    if (t.kind != .punct) return false;
    return std.mem.eql(u8, src[t.start..t.end], s);
}

const Cursor = struct { i: usize, end: usize };

fn skipQualifiers(src: []const u8, toks: []const Tok, match_idx: []const usize, c: *Cursor) void {
    while (c.i < c.end) {
        const t = toks[c.i];
        if (t.kind != .ident) break;
        const txt = src[t.start..t.end];
        if (std.mem.eql(u8, txt, "layout") and c.i + 1 < c.end and isPunctAt(src, toks, c.i + 1, "(")) {
            const close = match_idx[c.i + 1];
            if (close > c.i + 1 and close < c.end) {
                c.i = close + 1;
                continue;
            }
            break;
        }
        if (isQualifierWord(txt)) {
            c.i += 1;
            continue;
        }
        break;
    }
}

fn parseTypeAt(src: []const u8, toks: []const Tok, c: *Cursor, struct_names: *const std.StringHashMapUnmanaged(void)) ?Type {
    if (c.i >= c.end) return null;
    const t = toks[c.i];
    if (t.kind != .ident) return null;
    const txt = src[t.start..t.end];
    if (typeFromName(txt)) |bt| {
        c.i += 1;
        return .{ .base = bt };
    }
    if (struct_names.contains(txt)) {
        c.i += 1;
        return .{ .base = .structure };
    }
    return null;
}

const ParamInfo = struct {
    ty: Type,
    is_out: bool,
    name: []const u8,
};

/// Parse a comma-separated parameter list in token range [start, end) (inside parens).
/// Writes up to 64 params into `out_buf` and returns count.
fn parseParamList(
    src: []const u8,
    toks: []const Tok,
    match_idx: []const usize,
    start: usize,
    end: usize,
    struct_names: *const std.StringHashMapUnmanaged(void),
    out_buf: []ParamInfo,
) usize {
    var n: usize = 0;
    var seg_start = start;
    var j = start;
    while (j <= end) {
        var is_sep = (j == end);
        if (!is_sep) {
            if (isPunctAt(src, toks, j, ",")) is_sep = true;
        }
        if (is_sep) {
            if (seg_start < j and n < out_buf.len) {
                var pc = Cursor{ .i = seg_start, .end = j };
                var is_out = false;
                // Scan qualifiers manually to track out/inout.
                while (pc.i < pc.end) {
                    const t = toks[pc.i];
                    if (t.kind != .ident) break;
                    const txt = src[t.start..t.end];
                    if (std.mem.eql(u8, txt, "layout") and pc.i + 1 < pc.end and isPunctAt(src, toks, pc.i + 1, "(")) {
                        const close = match_idx[pc.i + 1];
                        if (close > pc.i + 1 and close < pc.end) {
                            pc.i = close + 1;
                            continue;
                        }
                        break;
                    }
                    if (std.mem.eql(u8, txt, "out") or std.mem.eql(u8, txt, "inout")) is_out = true;
                    if (isQualifierWord(txt)) {
                        pc.i += 1;
                        continue;
                    }
                    break;
                }
                if (parseTypeAt(src, toks, &pc, struct_names)) |base_ty| {
                    var pty = base_ty;
                    while (pc.i < pc.end and isPunctAt(src, toks, pc.i, "[")) {
                        pty.is_array = true;
                        const close = match_idx[pc.i];
                        if (close > pc.i and close < pc.end) pc.i = close + 1 else pc.i += 1;
                    }
                    var pname: []const u8 = "";
                    if (pc.i < pc.end and toks[pc.i].kind == .ident) {
                        pname = tokText(src, toks, pc.i);
                    }
                    out_buf[n] = .{ .ty = pty, .is_out = is_out, .name = pname };
                    n += 1;
                }
            }
            seg_start = j + 1;
        } else {
            // Skip nested brackets so commas inside them are not separators.
            if (toks[j].kind == .punct) {
                const ch = src[toks[j].start];
                if (ch == '(' or ch == '[' or ch == '{') {
                    const close = match_idx[j];
                    if (close > j and close < end) {
                        j = close + 1;
                        continue;
                    }
                }
            }
        }
        j += 1;
    }
    return n;
}

const NodeTag = enum {
    int_lit,
    float_lit,
    ident,
    paren,
    unary,
    binary,
    ternary,
    call,
    ctor,
    field,
    index,
};

const Node = struct {
    tag: NodeTag,
    start: usize,
    end: usize,
    scope: usize = 0,
    ty: Type = .{},
    op: []const u8 = "",
    a: usize = 0,
    b: usize = 0,
    c: usize = 0,
    kids_start: usize = 0,
    kids_len: usize = 0,
    base_type: BaseType = .unknown,
    is_array_ctor: bool = false,
    lit_simple_dec: bool = false,
};

const FuncSig = struct {
    ret: Type,
    params: []ParamInfo, // owned slice (ParamInfo contains only borrowed slices + value types)
};

const ScopeInfo = struct {
    parent: usize,
    map: std.StringHashMapUnmanaged(Type),
};

const EditKind = enum { open_float, open_vec2, open_vec3, open_vec4, close_paren, dot_zero };
const Edit = struct { pos: usize, kind: EditKind, seq: usize };

fn editLess(_: void, a: Edit, b: Edit) bool {
    if (a.pos != b.pos) return a.pos < b.pos;
    const a_open = switch (a.kind) {
        .open_float, .open_vec2, .open_vec3, .open_vec4 => true,
        else => false,
    };
    const b_open = switch (b.kind) {
        .open_float, .open_vec2, .open_vec3, .open_vec4 => true,
        else => false,
    };
    if (a_open != b_open) return a_open; // prefixes before suffixes at same byte offset
    if (a_open and b_open) return a.seq > b.seq; // outer open before inner open
    return a.seq < b.seq; // inner close before outer close
}

const KidSlice = struct { start: usize, len: usize };

const Pass = struct {
    allocator: std.mem.Allocator,
    src: []const u8,
    toks: []const Tok,
    match_idx: []const usize,

    struct_names: std.StringHashMapUnmanaged(void) = .empty,
    globals: std.StringHashMapUnmanaged(Type) = .empty,
    field_types: std.StringHashMapUnmanaged(Type) = .empty,
    func_sigs: std.StringHashMapUnmanaged(std.ArrayListUnmanaged(FuncSig)) = .empty,

    all_scopes: std.ArrayListUnmanaged(ScopeInfo) = .empty,
    nodes: std.ArrayListUnmanaged(Node) = .empty,
    kids: std.ArrayListUnmanaged(usize) = .empty,
    edits: std.ArrayListUnmanaged(Edit) = .empty,

    resolved_upto: usize = 0,
    next_seq: usize = 0,

    fn deinit(self: *Pass) void {
        self.struct_names.deinit(self.allocator);
        self.globals.deinit(self.allocator);
        self.field_types.deinit(self.allocator);
        var it = self.func_sigs.valueIterator();
        while (it.next()) |sigs| {
            for (sigs.items) |sig| self.allocator.free(sig.params);
            sigs.deinit(self.allocator);
        }
        self.func_sigs.deinit(self.allocator);
        for (self.all_scopes.items) |*s| s.map.deinit(self.allocator);
        self.all_scopes.deinit(self.allocator);
        self.nodes.deinit(self.allocator);
        self.kids.deinit(self.allocator);
        self.edits.deinit(self.allocator);
    }

    fn lookupVar(self: *const Pass, scope_id: usize, name: []const u8) Type {
        var sid = scope_id;
        while (true) {
            if (self.all_scopes.items[sid].map.get(name)) |t| return t;
            const parent = self.all_scopes.items[sid].parent;
            if (sid == 0 or parent == sid) break;
            sid = parent;
        }
        return .{};
    }

    fn addEdit(self: *Pass, e: Edit) !void {
        try self.edits.append(self.allocator, e);
    }

    fn addNode(self: *Pass, n: Node) !usize {
        const idx = self.nodes.items.len;
        try self.nodes.append(self.allocator, n);
        return idx;
    }

    fn appendKids(self: *Pass, list: []const usize) std.mem.Allocator.Error!KidSlice {
        const s = self.kids.items.len;
        try self.kids.appendSlice(self.allocator, list);
        return .{ .start = s, .len = list.len };
    }

    fn convertNodeTo(self: *Pass, child_idx: usize, target_ty: Type) !void {
        const w = floatWidth(target_ty);
        if (w == 0) return;
        const child = self.nodes.items[child_idx];
        if (child.tag == .int_lit and child.lit_simple_dec and w == 1) {
            try self.addEdit(.{ .pos = child.end, .kind = .dot_zero, .seq = self.next_seq });
            self.next_seq += 1;
            return;
        }
        const open_kind: EditKind = switch (w) {
            1 => .open_float,
            2 => .open_vec2,
            3 => .open_vec3,
            else => .open_vec4,
        };
        try self.addEdit(.{ .pos = child.start, .kind = open_kind, .seq = self.next_seq });
        self.next_seq += 1;
        try self.addEdit(.{ .pos = child.end, .kind = .close_paren, .seq = self.next_seq });
        self.next_seq += 1;
    }

    fn resolveNewNodes(self: *Pass) !void {
        while (self.resolved_upto < self.nodes.items.len) {
            const ni = self.resolved_upto;
            self.resolved_upto += 1;
            try self.resolveNode(ni);
        }
    }

    fn resolveNode(self: *Pass, ni: usize) !void {
        const n = self.nodes.items[ni];
        var ty: Type = .{};
        switch (n.tag) {
            .int_lit => {
                if (n.op.len > 0 and (n.op[n.op.len - 1] == 'u' or n.op[n.op.len - 1] == 'U')) {
                    ty = .{ .base = .uint };
                } else ty = .{ .base = .int };
            },
            .float_lit => ty = .{ .base = .float },
            .ident => ty = self.lookupVar(n.scope, n.op),
            .paren => ty = self.nodes.items[n.a].ty,
            .field => {
                const bt = self.nodes.items[n.a].ty;
                ty = self.fieldTypeOf(bt, n.op);
            },
            .index => {
                const bt = self.nodes.items[n.a].ty;
                if (bt.is_array) {
                    ty = .{ .base = bt.base, .is_array = false };
                } else {
                    const fw = floatWidth(bt);
                    const iw = intWidth(bt);
                    if (fw == 2 or fw == 3 or fw == 4) ty = .{ .base = .float } else if (iw == 2 or iw == 3 or iw == 4) {
                        ty = .{ .base = switch (bt.base) {
                            .uvec2, .uvec3, .uvec4 => .uint,
                            else => .int,
                        } };
                    } else switch (bt.base) {
                        .mat2 => ty = .{ .base = .vec2 },
                        .mat3 => ty = .{ .base = .vec3 },
                        .mat4 => ty = .{ .base = .vec4 },
                        .bvec2, .bvec3, .bvec4 => ty = .{ .base = .boolean },
                        else => {},
                    }
                }
            },
            .unary => {
                if (std.mem.eql(u8, n.op, "!")) ty = .{ .base = .boolean } else ty = self.nodes.items[n.a].ty;
            },
            .binary => {
                ty = try self.resolveBinary(ni, n);
            },
            .ternary => {
                const bt = self.nodes.items[n.b].ty;
                const ct = self.nodes.items[n.c].ty;
                if (floatWidth(bt) > 0 and intWidth(ct) > 0) {
                    try self.convertNodeTo(n.c, bt);
                    ty = bt;
                } else if (floatWidth(ct) > 0 and intWidth(bt) > 0) {
                    try self.convertNodeTo(n.b, ct);
                    ty = ct;
                } else {
                    ty = if (bt.base != .unknown) bt else ct;
                }
            },
            .ctor => {
                if (n.is_array_ctor) {
                    ty = .{ .base = n.base_type, .is_array = true };
                    const elem_ty = Type{ .base = n.base_type, .is_array = false };
                    if (floatWidth(elem_ty) > 0) {
                        var k: usize = 0;
                        while (k < n.kids_len) : (k += 1) {
                            const kid = self.kids.items[n.kids_start + k];
                            if (intWidth(self.nodes.items[kid].ty) > 0) {
                                try self.convertNodeTo(kid, elem_ty);
                            }
                        }
                    }
                } else {
                    ty = .{ .base = n.base_type, .is_array = false };
                    // Non-array GLSL constructors already perform per-component int->float casts.
                }
            },
            .call => {
                ty = try self.resolveCall(ni, n);
            },
        }
        self.nodes.items[ni].ty = ty;
    }

    fn fieldTypeOf(self: *const Pass, base_ty: Type, field: []const u8) Type {
        // Swizzles (xyzw / rgba / stpq, all chars from a single set, len 1..4).
        if (field.len >= 1 and field.len <= 4 and !base_ty.is_array) {
            var set_id: u8 = 0;
            var ok = true;
            for (field) |ch| {
                const s: u8 = if (ch == 'x' or ch == 'y' or ch == 'z' or ch == 'w')
                    1
                else if (ch == 'r' or ch == 'g' or ch == 'b' or ch == 'a')
                    2
                else if (ch == 's' or ch == 't' or ch == 'p' or ch == 'q')
                    3
                else
                    0;
                if (s == 0 or (set_id != 0 and set_id != s)) {
                    ok = false;
                    break;
                }
                set_id = s;
            }
            if (ok) {
                const is_float_vec = switch (base_ty.base) {
                    .vec2, .vec3, .vec4 => true,
                    else => false,
                };
                const is_int_vec = switch (base_ty.base) {
                    .ivec2, .ivec3, .ivec4 => true,
                    else => false,
                };
                const is_uint_vec = switch (base_ty.base) {
                    .uvec2, .uvec3, .uvec4 => true,
                    else => false,
                };
                const is_bool_vec = switch (base_ty.base) {
                    .bvec2, .bvec3, .bvec4 => true,
                    else => false,
                };
                if (is_float_vec or is_int_vec or is_uint_vec or is_bool_vec) {
                    if (field.len == 1) {
                        return .{ .base = if (is_float_vec) .float else if (is_int_vec) .int else if (is_uint_vec) .uint else .boolean };
                    }
                    const b: BaseType = if (is_float_vec)
                        (switch (field.len) {
                            2 => BaseType.vec2,
                            3 => BaseType.vec3,
                            else => BaseType.vec4,
                        })
                    else if (is_int_vec)
                        (switch (field.len) {
                            2 => BaseType.ivec2,
                            3 => BaseType.ivec3,
                            else => BaseType.ivec4,
                        })
                    else if (is_uint_vec)
                        (switch (field.len) {
                            2 => BaseType.uvec2,
                            3 => BaseType.uvec3,
                            else => BaseType.uvec4,
                        })
                    else
                        (switch (field.len) {
                            2 => BaseType.bvec2,
                            3 => BaseType.bvec3,
                            else => BaseType.bvec4,
                        });
                    return .{ .base = b };
                }
            }
        }
        if (self.field_types.get(field)) |ft| return ft;
        return .{};
    }

    fn resolveBinary(self: *Pass, ni: usize, n: Node) !Type {
        _ = ni;
        const lt = self.nodes.items[n.a].ty;
        const rt = self.nodes.items[n.b].ty;
        const op = n.op;

        if (eqAny(op, &.{ "+", "-", "*", "/" })) {
            const lw = floatWidth(lt);
            const rw = floatWidth(rt);
            const liw = intWidth(lt);
            const riw = intWidth(rt);
            if ((lw > 0 or rw > 0) and (liw > 0 or riw > 0)) {
                // Common result width = max vector width among both operands.
                const ltotal_w = @max(lw, liw);
                const rtotal_w = @max(rw, riw);
                const target_w = @max(ltotal_w, rtotal_w);
                // Avoid converting mismatched non-scalar vector sizes (invalid in GLSL too).
                const vec_compat = (ltotal_w == 1 or rtotal_w == 1 or ltotal_w == rtotal_w);
                if (vec_compat and target_w >= 1 and target_w <= 4) {
                    const target_ty = floatTypeOfWidth(target_w);
                    if (lw == 0) try self.convertNodeTo(n.a, target_ty);
                    if (rw == 0) try self.convertNodeTo(n.b, target_ty);
                    return target_ty;
                }
                return .{};
            }
            // Same-family arithmetic: result is float type if either is float-family.
            if (lw > 0 or rw > 0) {
                const w = @max(lw, rw);
                if (w == 1) return .{ .base = .float };
                if (w >= 2 and w <= 4) return floatTypeOfWidth(w);
                // Matrix arithmetic e.g. mat4 * float or mat4 * mat4.
                if (lw == 0) return rt;
                return lt;
            }
            if (intWidth(lt) > 0 and intWidth(rt) > 0) {
                // Integer arithmetic: width of result (int vs ivec).
                const tw = @max(intWidth(lt), intWidth(rt));
                return intVecTypeOfWidth(tw);
            }
            if (lt.base != .unknown) return lt;
            return rt;
        }

        if (eqAny(op, &.{ "<", "<=", ">", ">=", "==", "!=" })) {
            const lw = floatWidth(lt);
            const rw = floatWidth(rt);
            if (lw == 1 and intWidth(rt) == 1) try self.convertNodeTo(n.b, .{ .base = .float }) else if (rw == 1 and intWidth(lt) == 1) try self.convertNodeTo(n.a, .{ .base = .float });
            return .{ .base = .boolean };
        }

        if (eqAny(op, &.{ "&&", "||" })) return .{ .base = .boolean };

        if (eqAny(op, &.{ "&", "|", "^", "<<", ">>", "%" })) {
            return if (lt.base != .unknown) lt else rt;
        }

        if (eqAny(op, &.{ "=", "+=", "-=", "*=", "/=" })) {
            if (!lt.is_array) {
                const lw = floatWidth(lt);
                if (lw > 0 and intWidth(rt) > 0) {
                    try self.convertNodeTo(n.b, floatTypeOfWidth(lw));
                }
            }
            return lt;
        }

        if (std.mem.eql(u8, op, ",")) return rt;

        return .{};
    }

    fn resolveCall(self: *Pass, ni: usize, n: Node) !Type {
        _ = ni;
        const arg_count = n.kids_len;
        const arg_node = struct {
            fn at(p: *Pass, node: Node, idx: usize) usize {
                return p.kids.items[node.kids_start + idx];
            }
        }.at;

        // 1. User-defined functions (also handles overloads shadowing builtins).
        if (self.func_sigs.get(n.op)) |sigs| {
            var best_idx: ?usize = null;
            var best_score: i32 = -1_000_000;
            for (sigs.items, 0..) |sig, si| {
                if (sig.params.len != arg_count) continue;
                var score: i32 = 0;
                for (sig.params, 0..) |prm, j| {
                    const at = self.nodes.items[arg_node(self, n, j)].ty;
                    if (prm.ty.base == at.base and prm.ty.is_array == at.is_array) {
                        score += 4;
                    } else if (!prm.is_out and floatWidth(prm.ty) > 0 and intWidth(at) > 0) {
                        score += 2;
                    }
                }
                if (score > best_score) {
                    best_score = score;
                    best_idx = si;
                }
            }
            if (best_idx) |bi| {
                const sig = sigs.items[bi];
                for (sig.params, 0..) |prm, j| {
                    if (prm.is_out or prm.ty.is_array) continue;
                    const aj = arg_node(self, n, j);
                    if (floatWidth(prm.ty) > 0 and intWidth(self.nodes.items[aj].ty) > 0) {
                        try self.convertNodeTo(aj, prm.ty);
                    }
                }
                return sig.ret;
            }
        }

        const a0_ty: Type = if (arg_count > 0) self.nodes.items[arg_node(self, n, 0)].ty else Type{};

        // Sampler fetch return helpers.
        const samplerRet = struct {
            fn f(st: Type, is_texture: bool) Type {
                return switch (st.base) {
                    .isampler, .isamplerbuffer => .{ .base = .ivec4 },
                    .usampler, .usamplerbuffer => .{ .base = .uvec4 },
                    .samplershadow => if (is_texture) Type{ .base = .float } else Type{ .base = .float },
                    else => .{ .base = .vec4 },
                };
            }
        }.f;

        if (std.mem.eql(u8, n.op, "textureLod")) {
            // textureLod(sampler, P, float lod [, float bias])
            if (arg_count >= 3) {
                const l_node = arg_node(self, n, 2);
                if (intWidth(self.nodes.items[l_node].ty) > 0) try self.convertNodeTo(l_node, .{ .base = .float });
            }
            if (arg_count >= 4) {
                const b_node = arg_node(self, n, 3);
                if (intWidth(self.nodes.items[b_node].ty) > 0) try self.convertNodeTo(b_node, .{ .base = .float });
            }
            return samplerRet(a0_ty, false);
        }
        if (std.mem.eql(u8, n.op, "textureLodOffset")) {
            // textureLodOffset(sampler, P, float lod, ivec offset) — arg 3 is offset (integer)!
            if (arg_count >= 3) {
                const l_node = arg_node(self, n, 2);
                if (intWidth(self.nodes.items[l_node].ty) > 0) try self.convertNodeTo(l_node, .{ .base = .float });
            }
            return samplerRet(a0_ty, false);
        }
        if (std.mem.eql(u8, n.op, "texture")) {
            // texture(sampler, P [, float bias]) — arg 2 (if present) is bias.
            if (arg_count >= 3) {
                const b_node = arg_node(self, n, 2);
                if (intWidth(self.nodes.items[b_node].ty) > 0) try self.convertNodeTo(b_node, .{ .base = .float });
            }
            return samplerRet(a0_ty, true);
        }
        if (std.mem.eql(u8, n.op, "textureOffset")) {
            // textureOffset(sampler, P, ivec offset [, float bias]) — arg 3 is bias.
            if (arg_count >= 4) {
                const b_node = arg_node(self, n, 3);
                if (intWidth(self.nodes.items[b_node].ty) > 0) try self.convertNodeTo(b_node, .{ .base = .float });
            }
            return samplerRet(a0_ty, true);
        }
        if (eqAny(n.op, &.{ "texelFetch", "texelFetchOffset" })) {
            // texelFetch(sampler, ivec P, int lod ...) — never convert its args!
            return samplerRet(a0_ty, false);
        }
        if (std.mem.eql(u8, n.op, "textureSize")) {
            return switch (a0_ty.base) {
                .sampler3d, .sampler2darray => .{ .base = .ivec3 },
                .samplerother, .isamplerbuffer, .usamplerbuffer => .{ .base = .int }, // samplerBuffer: textureSize returns scalar int
                else => .{ .base = .ivec2 },
            };
        }

        if (std.mem.eql(u8, n.op, "length")) {
            if (arg_count >= 1 and intWidth(a0_ty) > 0) {
                const w = intWidth(a0_ty);
                try self.convertNodeTo(arg_node(self, n, 0), floatTypeOfWidth(w));
            }
            return .{ .base = .float };
        }

        if (eqAny(n.op, &.{ "dot", "distance", "cross", "normalize", "reflect", "refract", "faceforward" })) {
            var w: u8 = 1;
            var j: usize = 0;
            while (j < arg_count) : (j += 1) {
                const at = self.nodes.items[arg_node(self, n, j)].ty;
                w = @max(w, @max(floatWidth(at), intWidth(at)));
            }
            const target_ty = floatTypeOfWidth(w);
            j = 0;
            while (j < arg_count) : (j += 1) {
                const aj = arg_node(self, n, j);
                if (intWidth(self.nodes.items[aj].ty) > 0) try self.convertNodeTo(aj, target_ty);
            }
            if (eqAny(n.op, &.{ "dot", "distance" })) return .{ .base = .float };
            return target_ty;
        }

        if (eqAny(n.op, &.{
            "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
            "exp", "exp2", "log", "log2", "sqrt", "inversesqrt", "floor", "ceil", "fract", "round",
            "roundEven", "trunc", "mod", "pow", "dFdx", "dFdy", "fwidth",
        })) {
            var w: u8 = 1;
            var j: usize = 0;
            while (j < arg_count) : (j += 1) {
                const at = self.nodes.items[arg_node(self, n, j)].ty;
                w = @max(w, @max(floatWidth(at), intWidth(at)));
            }
            const target_ty = floatTypeOfWidth(w);
            j = 0;
            while (j < arg_count) : (j += 1) {
                const aj = arg_node(self, n, j);
                if (intWidth(self.nodes.items[aj].ty) > 0) try self.convertNodeTo(aj, target_ty);
            }
            return target_ty;
        }

        if (eqAny(n.op, &.{ "abs", "sign", "min", "max", "clamp", "step", "smoothstep" })) {
            var fw: u8 = 0;
            var j: usize = 0;
            while (j < arg_count) : (j += 1) {
                fw = @max(fw, floatWidth(self.nodes.items[arg_node(self, n, j)].ty));
            }
            if (fw > 0) {
                const target_ty = floatTypeOfWidth(fw);
                j = 0;
                while (j < arg_count) : (j += 1) {
                    const aj = arg_node(self, n, j);
                    if (intWidth(self.nodes.items[aj].ty) > 0) try self.convertNodeTo(aj, target_ty);
                }
                return target_ty;
            }
            return a0_ty;
        }

        if (std.mem.eql(u8, n.op, "mix")) {
            if (arg_count >= 2) {
                const t0 = self.nodes.items[arg_node(self, n, 0)].ty;
                const t1 = self.nodes.items[arg_node(self, n, 1)].ty;
                const fw = @max(floatWidth(t0), floatWidth(t1));
                if (fw > 0) {
                    const target_ty = floatTypeOfWidth(fw);
                    if (intWidth(t0) > 0) try self.convertNodeTo(arg_node(self, n, 0), target_ty);
                    if (intWidth(t1) > 0) try self.convertNodeTo(arg_node(self, n, 1), target_ty);
                }
            }
            if (arg_count >= 3) {
                const a2 = arg_node(self, n, 2);
                const t2 = self.nodes.items[a2].ty;
                const tw = intWidth(t2);
                if (tw > 0) try self.convertNodeTo(a2, floatTypeOfWidth(tw));
            }
            return if (arg_count > 0) floatTypeOrSelf(self.nodes.items[arg_node(self, n, 0)].ty) else .{};
        }

        if (eqAny(n.op, &.{ "intBitsToFloat", "uintBitsToFloat" })) return .{ .base = .float };
        if (std.mem.eql(u8, n.op, "floatBitsToInt")) return .{ .base = .int };
        if (std.mem.eql(u8, n.op, "floatBitsToUint")) return .{ .base = .uint };
        if (eqAny(n.op, &.{ "isnan", "isinf", "all", "any" })) return .{ .base = .boolean };
        if (eqAny(n.op, &.{ "transpose", "inverse", "matrixCompMult" })) return a0_ty;
        if (std.mem.eql(u8, n.op, "determinant")) return .{ .base = .float };

        return .{};
    }

    fn floatTypeOrSelf(t: Type) Type {
        const w = floatWidth(t);
        if (w > 0) return floatTypeOfWidth(w);
        return t;
    }
};

const Parser = struct {
    pass: *Pass,
    pos: usize,
    cur_scope: usize = 0,

    fn scopeHere(self: *const Parser) usize {
        return self.cur_scope;
    }

    fn parseExpr(self: *Parser, min_prec: u8, stop_comma: bool, limit: usize) std.mem.Allocator.Error!?usize {
        const p = self.pass;
        var lhs = try self.parsePrimary(stop_comma, limit);
        if (lhs == null) return null;

        while (self.pos < limit) {
            const t = p.toks[self.pos];
            if (t.kind == .punct) {
                const txt = tokText(p.src, p.toks, self.pos);
                if (eqAny(txt, &.{ ";", "{", "}", ")", "]", ":" })) break;
                if (std.mem.eql(u8, txt, ",")) {
                    if (stop_comma) break;
                    if (0 < min_prec) break;
                    self.pos += 1;
                    const rhs = try self.parseExpr(1, false, limit) orelse return lhs;
                    const a_idx = lhs.?;
                    const end_b = p.nodes.items[rhs].end;
                    lhs = try p.addNode(.{
                        .tag = .binary,
                        .start = p.nodes.items[a_idx].start,
                        .end = end_b,
                        .scope = self.scopeHere(),
                        .op = ",",
                        .a = a_idx,
                        .b = rhs,
                    });
                    continue;
                }
            }

            // Ternary `?:` (prec 2, right-assoc).
            if (isPunctAt(p.src, p.toks, self.pos, "?")) {
                if (2 < min_prec) break;
                self.pos += 1;
                const then_n = try self.parseExpr(0, true, limit) orelse return lhs;
                if (self.pos >= limit or !isPunctAt(p.src, p.toks, self.pos, ":")) {
                    return lhs;
                }
                self.pos += 1; // consume ':'
                const else_n = try self.parseExpr(2, stop_comma, limit) orelse then_n;
                const cond_idx = lhs.?;
                lhs = try p.addNode(.{
                    .tag = .ternary,
                    .start = p.nodes.items[cond_idx].start,
                    .end = p.nodes.items[else_n].end,
                    .scope = self.scopeHere(),
                    .a = cond_idx,
                    .b = then_n,
                    .c = else_n,
                });
                continue;
            }

            if (t.kind != .punct) break;
            const op_txt = tokText(p.src, p.toks, self.pos);
            const prec: u8 = binaryPrec(op_txt) orelse break;
            if (prec < min_prec) break;

            const is_right_assoc = eqAny(op_txt, &.{ "=", "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=" });
            self.pos += 1;
            const rhs_min = if (is_right_assoc) prec else prec + 1;
            const rhs_opt = try self.parseExpr(rhs_min, stop_comma, limit);
            const a_idx = lhs.?;
            const end_b: usize = if (rhs_opt) |r| p.nodes.items[r].end else p.toks[self.pos - 1].end;
            const b_idx: usize = rhs_opt orelse a_idx;
            lhs = try p.addNode(.{
                .tag = .binary,
                .start = p.nodes.items[a_idx].start,
                .end = end_b,
                .scope = self.scopeHere(),
                .op = op_txt,
                .a = a_idx,
                .b = b_idx,
            });
            if (rhs_opt == null) return lhs;
        }
        return lhs;
    }

    fn parsePrimary(self: *Parser, stop_comma: bool, limit: usize) std.mem.Allocator.Error!?usize {
        const p = self.pass;
        if (self.pos >= limit) return null;
        const t = p.toks[self.pos];
        const scope_id = self.cur_scope;

        // Prefix unary operators: + - ! ~ ++ -- (prec 14).
        if (t.kind == .punct) {
            const txt = tokText(p.src, p.toks, self.pos);
            if (eqAny(txt, &.{ "+", "-", "!", "~", "++", "--" })) {
                const start_b = t.start;
                self.pos += 1;
                const operand = try self.parseExpr(14, stop_comma, limit) orelse return null;
                return try p.addNode(.{
                    .tag = .unary,
                    .start = start_b,
                    .end = p.nodes.items[operand].end,
                    .scope = scope_id,
                    .op = txt,
                    .a = operand,
                });
            }
            if (std.mem.eql(u8, txt, "(")) {
                const close = p.match_idx[self.pos];
                if (close <= self.pos or close > limit) return null;
                const open_tok = self.pos;
                self.pos += 1;
                const inner = try self.parseExpr(0, false, close);
                self.pos = close + 1;
                const ni = try p.addNode(.{
                    .tag = .paren,
                    .start = p.toks[open_tok].start,
                    .end = p.toks[close].end,
                    .scope = scope_id,
                    .a = inner orelse 0,
                });
                return try self.parsePostfix(ni, scope_id, limit);
            }
            return null;
        }

        if (t.kind == .int_lit or t.kind == .float_lit) {
            const txt = tokText(p.src, p.toks, self.pos);
            var simple_dec = t.kind == .int_lit and txt.len > 0;
            if (simple_dec) {
                for (txt) |ch| {
                    if (ch < '0' or ch > '9') {
                        simple_dec = false;
                        break;
                    }
                }
                if (txt.len > 1 and txt[0] == '0') simple_dec = false;
            }
            const ni = try p.addNode(.{
                .tag = if (t.kind == .int_lit) .int_lit else .float_lit,
                .start = t.start,
                .end = t.end,
                .scope = scope_id,
                .op = txt,
                .lit_simple_dec = simple_dec,
            });
            self.pos += 1;
            return try self.parsePostfix(ni, scope_id, limit);
        }

        if (t.kind != .ident) return null;
        const name = tokText(p.src, p.toks, self.pos);
        if (eqAny(name, &.{ "return", "if", "else", "for", "while", "do", "switch", "case", "default", "break", "continue", "discard", "struct", "uniform", "precision" })) {
            return null;
        }

        // Type constructor or array-type constructor: `vec2(...)` or `float[](...)` / `float[6](...)`.
        if (typeFromName(name)) |bt| {
            // Optional `[ ... ]` array constructor dimension(s) followed by `(`.
            var look = self.pos + 1;
            var is_arr_ctor = false;
            if (look < limit and isPunctAt(p.src, p.toks, look, "[")) {
                const close_b = p.match_idx[look];
                if (close_b > look and close_b < limit) {
                    is_arr_ctor = true;
                    look = close_b + 1;
                }
            }
            if (look < limit and isPunctAt(p.src, p.toks, look, "(")) {
                const cp = p.match_idx[look];
                if (cp > look and cp <= limit) {
                    const start_b = t.start;
                    self.pos = look + 1;
                    const args = try self.parseArgList(look, cp, scope_id);
                    self.pos = cp + 1;
                    return try p.addNode(.{
                        .tag = .ctor,
                        .start = start_b,
                        .end = p.toks[cp].end,
                        .scope = scope_id,
                        .kids_start = args.start,
                        .kids_len = args.len,
                        .base_type = bt,
                        .is_array_ctor = is_arr_ctor,
                    });
                }
            }
        }

        // Regular identifier (variable, built-in, or function name).
        const ni = try p.addNode(.{
            .tag = .ident,
            .start = t.start,
            .end = t.end,
            .scope = scope_id,
            .op = name,
        });
        self.pos += 1;
        return try self.parsePostfix(ni, scope_id, limit);
    }

    fn parseArgList(self: *Parser, open_paren: usize, close_paren: usize, scope_id: usize) std.mem.Allocator.Error!KidSlice {
        const p = self.pass;
        var kids_buf: [64]usize = undefined;
        var count: usize = 0;
        var j = open_paren + 1;
        while (j < close_paren) {
            if (isPunctAt(p.src, p.toks, j, ",")) {
                j += 1;
                continue;
            }
            self.pos = j;
            const before = self.pos;
            const arg = try self.parseExpr(0, true, close_paren);
            if (arg) |ai| {
                if (count < kids_buf.len) {
                    kids_buf[count] = ai;
                    count += 1;
                }
            }
            j = self.pos;
            if (j <= before) {
                j = before + 1;
            }
            if (j < close_paren and isPunctAt(p.src, p.toks, j, ",")) j += 1;
            _ = scope_id;
        }
        return try p.appendKids(kids_buf[0..count]);
    }

    fn parsePostfix(self: *Parser, start_node: usize, scope_id: usize, limit: usize) !usize {
        const p = self.pass;
        var cur = start_node;
        while (self.pos < limit) {
            if (isPunctAt(p.src, p.toks, self.pos, "(")) {
                const cp = p.match_idx[self.pos];
                if (cp <= self.pos or cp > limit) break;
                const call_name = if (p.nodes.items[cur].tag == .ident) p.nodes.items[cur].op else "";
                if (call_name.len == 0) break; // only ident calls supported
                const start_b = p.nodes.items[cur].start;
                self.pos += 1;
                const args = try self.parseArgList(self.pos - 1, cp, scope_id);
                self.pos = cp + 1;
                cur = try p.addNode(.{
                    .tag = .call,
                    .start = start_b,
                    .end = p.toks[cp].end,
                    .scope = scope_id,
                    .op = call_name,
                    .kids_start = args.start,
                    .kids_len = args.len,
                });
                continue;
            }
            if (isPunctAt(p.src, p.toks, self.pos, "[")) {
                const cb = p.match_idx[self.pos];
                if (cb <= self.pos or cb > limit) break;
                const start_b = p.nodes.items[cur].start;
                self.pos += 1;
                const idx_opt = try self.parseExpr(0, true, cb);
                self.pos = cb + 1;
                cur = try p.addNode(.{
                    .tag = .index,
                    .start = start_b,
                    .end = p.toks[cb].end,
                    .scope = scope_id,
                    .a = cur,
                    .b = idx_opt orelse cur,
                });
                continue;
            }
            if (isPunctAt(p.src, p.toks, self.pos, ".")) {
                if (self.pos + 1 >= limit or p.toks[self.pos + 1].kind != .ident) break;
                const ftxt = tokText(p.src, p.toks, self.pos + 1);
                const start_b = p.nodes.items[cur].start;
                const end_b = p.toks[self.pos + 1].end;
                self.pos += 2;
                cur = try p.addNode(.{
                    .tag = .field,
                    .start = start_b,
                    .end = end_b,
                    .scope = scope_id,
                    .op = ftxt,
                    .a = cur,
                });
                continue;
            }
            if (isPunctAt(p.src, p.toks, self.pos, "++") or isPunctAt(p.src, p.toks, self.pos, "--")) {
                const start_b = p.nodes.items[cur].start;
                const end_b = p.toks[self.pos].end;
                self.pos += 1;
                cur = try p.addNode(.{
                    .tag = .unary,
                    .start = start_b,
                    .end = end_b,
                    .scope = scope_id,
                    .op = "",
                    .a = cur,
                });
                continue;
            }
            break;
        }
        return cur;
    }
};

fn binaryPrec(op: []const u8) ?u8 {
    if (std.mem.eql(u8, op, "=") or eqAny(op, &.{ "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=" })) return 1;
    if (std.mem.eql(u8, op, "||")) return 4;
    if (std.mem.eql(u8, op, "&&")) return 5;
    if (std.mem.eql(u8, op, "|")) return 6;
    if (std.mem.eql(u8, op, "^")) return 7;
    if (std.mem.eql(u8, op, "&")) return 8;
    if (eqAny(op, &.{ "==", "!=" })) return 9;
    if (eqAny(op, &.{ "<", "<=", ">", ">=" })) return 10;
    if (eqAny(op, &.{ "<<", ">>" })) return 11;
    if (eqAny(op, &.{ "+", "-" })) return 12;
    if (eqAny(op, &.{ "*", "/", "%" })) return 13;
    return null;
}

/// Run an expression in token range [start_tok, end_tok), resolve newly created AST nodes,
/// and return root node index + parser end position.
fn runExprRange(p: *Pass, start_tok: usize, end_tok: usize, stop_comma: bool, scope_id: usize) !struct { root: ?usize, end_pos: usize } {
    var pr = Parser{ .pass = p, .pos = start_tok, .cur_scope = scope_id };
    const root = try pr.parseExpr(0, stop_comma, end_tok);
    try p.resolveNewNodes();
    return .{ .root = root, .end_pos = pr.pos };
}

fn findTopLevelSemi(p: *Pass, from_tok: usize, limit: usize) usize {
    var j = from_tok;
    while (j < limit) {
        if (isPunctAt(p.src, p.toks, j, ";")) return j;
        if (isPunctAt(p.src, p.toks, j, "(") or isPunctAt(p.src, p.toks, j, "[") or isPunctAt(p.src, p.toks, j, "{")) {
            const close = p.match_idx[j];
            if (close > j and close < limit) {
                j = close + 1;
                continue;
            }
        }
        j += 1;
    }
    return limit;
}

fn pushScope(p: *Pass, parent: usize) !usize {
    const id = p.all_scopes.items.len;
    try p.all_scopes.append(p.allocator, .{ .parent = parent, .map = .empty });
    return id;
}

/// Pass 1: collect struct names, global/uniform variable types, struct/uniform field types,
/// and all user function signatures (prototypes and definitions) into `p`.
fn collectGlobals(p: *Pass) !void {
    const src = p.src;
    const toks = p.toks;
    const m = p.match_idx;

    // Pre-scan struct names.
    for (toks, 0..) |t, idx| {
        if (t.kind == .ident and std.mem.eql(u8, src[t.start..t.end], "struct")) {
            if (idx + 2 < toks.len and toks[idx + 1].kind == .ident and isPunctAt(src, toks, idx + 2, "{")) {
                try p.struct_names.put(p.allocator, src[toks[idx + 1].start..toks[idx + 1].end], {});
            }
        }
    }

    var i: usize = 0;
    while (i < toks.len) {
        if (isPunctAt(src, toks, i, "{")) {
            i = if (m[i] > i and m[i] < toks.len) m[i] + 1 else i + 1;
            continue;
        }
        if (isPunctAt(src, toks, i, ";")) {
            i += 1;
            continue;
        }

        // Struct definition `struct Name { ... } [instance];`
        if (toks[i].kind == .ident and std.mem.eql(u8, src[toks[i].start..toks[i].end], "struct")) {
            if (i + 2 < toks.len and toks[i + 1].kind == .ident and isPunctAt(src, toks, i + 2, "{")) {
                const close = m[i + 2];
                if (close > i + 2) {
                    try collectBlockFields(p, i + 3, close, false);
                    var j = close + 1;
                    while (j < toks.len and !isPunctAt(src, toks, j, ";")) {
                        if (toks[j].kind == .ident) {
                            const iname = tokText(src, toks, j);
                            if (!isQualifierWord(iname)) {
                                try p.globals.put(p.allocator, iname, .{ .base = .structure });
                            }
                        }
                        j += 1;
                    }
                    i = if (j < toks.len) j + 1 else j;
                    continue;
                }
            }
        }

        // Interface block `uniform Foo { ... } [instance];` / `in ... { }` / `out ... { }`
        if (toks[i].kind == .ident and eqAny(tokText(src, toks, i), &.{ "uniform", "in", "out" })) {
            // Check whether this is an interface block (an identifier followed by `{` before `;`).
            var j = i + 1;
            var found_open: ?usize = null;
            while (j < toks.len and j < i + 6) {
                if (isPunctAt(src, toks, j, "{")) {
                    found_open = j;
                    break;
                }
                if (isPunctAt(src, toks, j, ";") or isPunctAt(src, toks, j, "=") or isPunctAt(src, toks, j, "(")) break;
                j += 1;
            }
            if (found_open) |open_b| {
                const close = m[open_b];
                if (close > open_b and close < toks.len) {
                    try collectBlockFields(p, open_b + 1, close, true);
                    var k = close + 1;
                    while (k < toks.len and !isPunctAt(src, toks, k, ";")) {
                        if (toks[k].kind == .ident) {
                            try p.globals.put(p.allocator, tokText(src, toks, k), .{ .base = .structure });
                        }
                        k += 1;
                    }
                    i = if (k < toks.len) k + 1 else k;
                    continue;
                }
            }
        }

        // Try function header.
        var c = Cursor{ .i = i, .end = toks.len };
        skipQualifiers(src, toks, m, &c);
        var ret_ty: Type = .{};
        var have_ret = false;
        if (c.i < toks.len and toks[c.i].kind == .ident and std.mem.eql(u8, tokText(src, toks, c.i), "void")) {
            ret_ty = .{ .base = .void_t };
            c.i += 1;
            have_ret = true;
        } else if (parseTypeAt(src, toks, &c, &p.struct_names)) |rt| {
            ret_ty = rt;
            have_ret = true;
        }
        if (have_ret and c.i + 1 < toks.len and toks[c.i].kind == .ident and isPunctAt(src, toks, c.i + 1, "(")) {
            const fname = tokText(src, toks, c.i);
            const cp = m[c.i + 1];
            if (cp > c.i + 1 and cp + 1 < toks.len and (isPunctAt(src, toks, cp + 1, "{") or isPunctAt(src, toks, cp + 1, ";"))) {
                var pbuf: [64]ParamInfo = undefined;
                const pn = parseParamList(src, toks, m, c.i + 2, cp, &p.struct_names, &pbuf);
                const params_slice = try p.allocator.alloc(ParamInfo, pn);
                @memcpy(params_slice, pbuf[0..pn]);
                const sig = FuncSig{ .ret = ret_ty, .params = params_slice };
                const gop = try p.func_sigs.getOrPut(p.allocator, fname);
                if (!gop.found_existing) gop.value_ptr.* = .empty;
                try gop.value_ptr.append(p.allocator, sig);

                if (isPunctAt(src, toks, cp + 1, "{")) {
                    const body_close = m[cp + 1];
                    i = if (body_close > cp + 1) body_close + 1 else cp + 2;
                } else {
                    i = cp + 2;
                }
                continue;
            }
        }

        // Try global variable declaration.
        c = Cursor{ .i = i, .end = toks.len };
        skipQualifiers(src, toks, m, &c);
        if (parseTypeAt(src, toks, &c, &p.struct_names)) |base_ty| {
            if (c.i < toks.len and toks[c.i].kind == .ident) {
                if (try collectVarDeclInto(p, &c, base_ty, &p.globals)) {
                    i = c.i;
                    continue;
                }
            }
        }

        i += 1;
    }
}

fn collectBlockFields(p: *Pass, start: usize, end: usize, also_globals: bool) !void {
    var j = start;
    while (j < end) {
        if (isPunctAt(p.src, p.toks, j, ";") or isPunctAt(p.src, p.toks, j, "}")) {
            j += 1;
            continue;
        }
        var c = Cursor{ .i = j, .end = end };
        skipQualifiers(p.src, p.toks, p.match_idx, &c);
        if (parseTypeAt(p.src, p.toks, &c, &p.struct_names)) |base_ty| {
            if (c.i < end and p.toks[c.i].kind == .ident) {
                const semi_before = findTopLevelSemi(p, c.i, end);
                var save_c = Cursor{ .i = c.i, .end = semi_before };
                var local_fields: std.StringHashMapUnmanaged(Type) = .empty;
                defer local_fields.deinit(p.allocator);
                if (try collectVarDeclInto(p, &save_c, base_ty, &local_fields)) {
                    var fit = local_fields.iterator();
                    while (fit.next()) |e| {
                        try p.field_types.put(p.allocator, e.key_ptr.*, e.value_ptr.*);
                        if (also_globals) {
                            try p.globals.put(p.allocator, e.key_ptr.*, e.value_ptr.*);
                        }
                    }
                    j = if (save_c.i < end and isPunctAt(p.src, p.toks, save_c.i, ";")) save_c.i + 1 else save_c.i;
                    if (j <= c.i) j = semi_before + 1;
                    continue;
                }
            }
        }
        // Skip to next `;` in block.
        j = findTopLevelSemi(p, j, end) + 1;
    }
}

/// Parse declarator list starting at `c.i` (positioned at first declarator name) given `base_ty`.
/// Records names -> types into `map`. Advances `c.i` to `;` (or after last declarator).
fn collectVarDeclInto(p: *Pass, c: *Cursor, base_ty: Type, map: *std.StringHashMapUnmanaged(Type)) !bool {
    const src = p.src;
    const toks = p.toks;
    const m = p.match_idx;
    var count: usize = 0;
    while (c.i < c.end) {
        if (toks[c.i].kind != .ident) break;
        const vname = tokText(src, toks, c.i);
        var dt = base_ty;
        c.i += 1;
        while (c.i < c.end and isPunctAt(src, toks, c.i, "[")) {
            dt.is_array = true;
            const close = m[c.i];
            if (close > c.i and close < c.end) c.i = close + 1 else c.i += 1;
        }
        try map.put(p.allocator, vname, dt);
        count += 1;
        if (c.i < c.end and isPunctAt(src, toks, c.i, "=")) {
            c.i += 1;
            // Skip initializer expression up to top-level `,` or `;`.
            while (c.i < c.end) {
                if (isPunctAt(src, toks, c.i, ",") or isPunctAt(src, toks, c.i, ";")) break;
                if (isPunctAt(src, toks, c.i, "(") or isPunctAt(src, toks, c.i, "[") or isPunctAt(src, toks, c.i, "{")) {
                    const close = m[c.i];
                    if (close > c.i and close < c.end) {
                        c.i = close + 1;
                        continue;
                    }
                }
                c.i += 1;
            }
        }
        if (c.i < c.end and isPunctAt(src, toks, c.i, ",")) {
            c.i += 1;
            continue;
        }
        break;
    }
    return count > 0;
}

/// Seed built-in global variables into global scope map.
fn seedBuiltins(g: *std.StringHashMapUnmanaged(Type), allocator: std.mem.Allocator) !void {
    const Entry = struct { n: []const u8, b: BaseType };
    const list = [_]Entry{
        .{ .n = "gl_VertexID", .b = .int },
        .{ .n = "gl_InstanceID", .b = .int },
        .{ .n = "gl_Position", .b = .vec4 },
        .{ .n = "gl_PointSize", .b = .float },
        .{ .n = "gl_FragCoord", .b = .vec4 },
        .{ .n = "gl_FragDepth", .b = .float },
        .{ .n = "gl_FrontFacing", .b = .boolean },
        .{ .n = "gl_PointCoord", .b = .vec2 },
        .{ .n = "gl_BaseInstance", .b = .int },
        .{ .n = "gl_BaseVertex", .b = .int },
        .{ .n = "gl_DrawID", .b = .int },
        .{ .n = "gl_PrimitiveID", .b = .int },
        .{ .n = "gl_Layer", .b = .int },
        .{ .n = "gl_ViewportIndex", .b = .int },
        .{ .n = "gl_NumWorkGroups", .b = .ivec3 },
        .{ .n = "gl_WorkGroupID", .b = .ivec3 },
        .{ .n = "gl_LocalInvocationID", .b = .ivec3 },
        .{ .n = "gl_GlobalInvocationID", .b = .ivec3 },
        .{ .n = "gl_WorkGroupSize", .b = .ivec3 },
        .{ .n = "gl_LocalInvocationIndex", .b = .int },
    };
    for (list) |e| try g.put(allocator, e.n, .{ .base = e.b });
}

/// Pass 2 single-step statement processor. Returns next token index (> i on success).
fn stepStatement(p: *Pass, start_i: usize, limit: usize, cur_scope: *usize, cur_ret: *Type) !usize {
    const src = p.src;
    const toks = p.toks;
    const m = p.match_idx;
    if (start_i >= limit) return start_i;
    var i = start_i;
    const t = toks[i];

    if (t.kind == .punct) {
        if (isPunctAt(src, toks, i, "}")) {
            if (cur_scope.* != 0) cur_scope.* = p.all_scopes.items[cur_scope.*].parent;
            if (cur_scope.* == 0) cur_ret.* = .{};
            return i + 1;
        }
        if (isPunctAt(src, toks, i, "{")) {
            cur_scope.* = try pushScope(p, cur_scope.*);
            return i + 1;
        }
        if (isPunctAt(src, toks, i, ";")) return i + 1;
    }

    if (t.kind == .ident) {
        const kw = tokText(src, toks, i);
        if (std.mem.eql(u8, kw, "precision")) {
            const semi = findTopLevelSemi(p, i, limit);
            return if (semi < limit) semi + 1 else limit;
        }
        if (std.mem.eql(u8, kw, "return")) {
            if (i + 1 < limit and isPunctAt(src, toks, i + 1, ";")) return i + 2;
            const semi = findTopLevelSemi(p, i + 1, limit);
            const r = try runExprRange(p, i + 1, semi, false, cur_scope.*);
            if (r.root) |root| {
                if (floatWidth(cur_ret.*) > 0 and intWidth(p.nodes.items[root].ty) > 0) {
                    try p.convertNodeTo(root, cur_ret.*);
                }
            }
            return if (semi < limit) semi + 1 else semi;
        }
        if (eqAny(kw, &.{ "if", "while", "switch" })) {
            if (i + 1 < limit and isPunctAt(src, toks, i + 1, "(")) {
                const close = m[i + 1];
                if (close > i + 1 and close <= limit) {
                    _ = try runExprRange(p, i + 2, close, false, cur_scope.*);
                    return close + 1;
                }
            }
            return i + 1;
        }
        if (std.mem.eql(u8, kw, "for")) {
            if (i + 1 < limit and isPunctAt(src, toks, i + 1, "(")) {
                const close = m[i + 1];
                if (close > i + 1 and close <= limit) {
                    // Split header into 3 segments by top-level `;`.
                    var seps: [2]usize = .{ close, close };
                    var nsep: usize = 0;
                    var j = i + 2;
                    while (j < close) {
                        if (isPunctAt(src, toks, j, ";")) {
                            if (nsep < 2) {
                                seps[nsep] = j;
                                nsep += 1;
                            }
                        } else if (isPunctAt(src, toks, j, "(") or isPunctAt(src, toks, j, "[") or isPunctAt(src, toks, j, "{")) {
                            const c2 = m[j];
                            if (c2 > j and c2 < close) {
                                j = c2 + 1;
                                continue;
                            }
                        }
                        j += 1;
                    }
                    if (nsep == 2) {
                        const bounds = [_][2]usize{
                            .{ i + 2, seps[0] },
                            .{ seps[0] + 1, seps[1] },
                            .{ seps[1] + 1, close },
                        };
                        for (bounds) |seg| {
                            var si = seg[0];
                            while (si < seg[1]) {
                                const next_si = try stepStatement(p, si, seg[1], cur_scope, cur_ret);
                                si = if (next_si > si) next_si else si + 1;
                            }
                        }
                    } else {
                        _ = try runExprRange(p, i + 2, close, false, cur_scope.*);
                    }
                    return close + 1;
                }
            }
            return i + 1;
        }
        if (std.mem.eql(u8, kw, "case")) {
            var j = i + 1;
            while (j < limit and !isPunctAt(src, toks, j, ":")) : (j += 1) {}
            return if (j < limit) j + 1 else j;
        }
        if (std.mem.eql(u8, kw, "default")) {
            if (i + 1 < limit and isPunctAt(src, toks, i + 1, ":")) return i + 2;
            return i + 1;
        }
        if (eqAny(kw, &.{ "break", "continue", "discard" })) {
            if (i + 1 < limit and isPunctAt(src, toks, i + 1, ";")) return i + 2;
            return i + 1;
        }
        if (eqAny(kw, &.{ "do", "else" })) return i + 1;

        if (std.mem.eql(u8, kw, "struct")) {
            if (i + 2 < limit and toks[i + 1].kind == .ident and isPunctAt(src, toks, i + 2, "{")) {
                const close = m[i + 2];
                if (close > i + 2 and close < limit) {
                    var k = close + 1;
                    while (k < limit and !isPunctAt(src, toks, k, ";")) {
                        if (toks[k].kind == .ident) {
                            const nm = tokText(src, toks, k);
                            if (!isQualifierWord(nm)) {
                                var dt = Type{ .base = .structure };
                                _ = &dt;
                                try p.all_scopes.items[cur_scope.*].map.put(p.allocator, nm, dt);
                            }
                        }
                        k += 1;
                    }
                    return if (k < limit) k + 1 else k;
                }
            }
        }

        // Interface block jump (fields already in globals/field_types from Pass 1).
        if (eqAny(kw, &.{ "uniform", "in", "out" })) {
            var j = i + 1;
            var found_open: ?usize = null;
            while (j < limit and j < i + 6) {
                if (isPunctAt(src, toks, j, "{")) {
                    found_open = j;
                    break;
                }
                if (isPunctAt(src, toks, j, ";") or isPunctAt(src, toks, j, "=") or isPunctAt(src, toks, j, "(")) break;
                j += 1;
            }
            if (found_open) |open_b| {
                const close = m[open_b];
                if (close > open_b and close < limit) {
                    var k = close + 1;
                    while (k < limit and !isPunctAt(src, toks, k, ";")) {
                        if (toks[k].kind == .ident) {
                            const nm = tokText(src, toks, k);
                            if (!isQualifierWord(nm)) {
                                try p.all_scopes.items[cur_scope.*].map.put(p.allocator, nm, .{ .base = .structure });
                            }
                        }
                        k += 1;
                    }
                    return if (k < limit) k + 1 else k;
                }
            }
        }

        // Function header at global scope (outside blocks).
        if (cur_scope.* == 0) {
            var c = Cursor{ .i = i, .end = limit };
            skipQualifiers(src, toks, m, &c);
            var ret_ty: Type = .{};
            var have_ret = false;
            if (c.i < limit and toks[c.i].kind == .ident and std.mem.eql(u8, tokText(src, toks, c.i), "void")) {
                ret_ty = .{ .base = .void_t };
                c.i += 1;
                have_ret = true;
            } else if (parseTypeAt(src, toks, &c, &p.struct_names)) |rt| {
                ret_ty = rt;
                have_ret = true;
            }
            if (have_ret and c.i + 1 < limit and toks[c.i].kind == .ident and isPunctAt(src, toks, c.i + 1, "(")) {
                const cp = m[c.i + 1];
                if (cp > c.i + 1 and cp + 1 < limit and (isPunctAt(src, toks, cp + 1, "{") or isPunctAt(src, toks, cp + 1, ";"))) {
                    if (isPunctAt(src, toks, cp + 1, ";")) return cp + 2;
                    var pbuf: [64]ParamInfo = undefined;
                    const pn = parseParamList(src, toks, m, c.i + 2, cp, &p.struct_names, &pbuf);
                    const new_scope = try pushScope(p, 0);
                    for (pbuf[0..pn]) |prm| {
                        if (prm.name.len > 0) {
                            try p.all_scopes.items[new_scope].map.put(p.allocator, prm.name, prm.ty);
                        }
                    }
                    cur_scope.* = new_scope;
                    cur_ret.* = ret_ty;
                    return cp + 2; // consume opening `{` without pushing a second scope
                }
            }
        }
    }

    // Variable declaration attempt (local or global reached via fallback).
    {
        var c = Cursor{ .i = i, .end = limit };
        skipQualifiers(src, toks, m, &c);
        if (parseTypeAt(src, toks, &c, &p.struct_names)) |base_ty| {
            if (c.i < limit and toks[c.i].kind == .ident and c.i + 1 < limit) {
                const after_name_ok = isPunctAt(src, toks, c.i + 1, "=") or isPunctAt(src, toks, c.i + 1, ";") or
                    isPunctAt(src, toks, c.i + 1, ",") or isPunctAt(src, toks, c.i + 1, "[");
                if (after_name_ok) {
                    var ok_decl = true;
                    while (c.i < limit) {
                        if (toks[c.i].kind != .ident) {
                            ok_decl = false;
                            break;
                        }
                        const vname = tokText(src, toks, c.i);
                        var dt = base_ty;
                        c.i += 1;
                        while (c.i < limit and isPunctAt(src, toks, c.i, "[")) {
                            dt.is_array = true;
                            const close = m[c.i];
                            if (close > c.i and close < limit) c.i = close + 1 else c.i += 1;
                        }
                        try p.all_scopes.items[cur_scope.*].map.put(p.allocator, vname, dt);
                        if (c.i < limit and isPunctAt(src, toks, c.i, "=")) {
                            c.i += 1;
                            const r = try runExprRange(p, c.i, limit, true, cur_scope.*);
                            if (r.root) |root| {
                                if (!dt.is_array and floatWidth(dt) > 0 and intWidth(p.nodes.items[root].ty) > 0) {
                                    try p.convertNodeTo(root, floatTypeOfWidth(floatWidth(dt)));
                                }
                            }
                            c.i = r.end_pos;
                        }
                        if (c.i < limit and isPunctAt(src, toks, c.i, ",")) {
                            c.i += 1;
                            continue;
                        }
                        break;
                    }
                    if (ok_decl) {
                        var ni = c.i;
                        if (ni < limit and isPunctAt(src, toks, ni, ";")) ni += 1;
                        if (ni > start_i) return ni;
                    }
                    // Declaration parse got confused mid-way: still advance to next `;` to stay safe.
                    const semi = findTopLevelSemi(p, c.i, limit);
                    return if (semi < limit) semi + 1 else limit;
                }
            }
        }
    }

    // General expression statement.
    const r = try runExprRange(p, i, limit, false, cur_scope.*);
    _ = &i;
    var ni = r.end_pos;
    if (ni < limit and isPunctAt(src, toks, ni, ";")) ni += 1;
    if (ni > start_i) return ni;
    return start_i + 1;
}

fn applyImplicitFloatConversions(allocator: std.mem.Allocator, src: []const u8) ![]u8 {
    const toks = try tokenizeGlsl(allocator, src);
    defer allocator.free(toks);
    const match_idx = try computeBracketMatches(allocator, src, toks);
    defer allocator.free(match_idx);

    var p = Pass{
        .allocator = allocator,
        .src = src,
        .toks = toks,
        .match_idx = match_idx,
    };
    defer p.deinit();

    try collectGlobals(&p);

    // Initialize global scope (all_scopes[0]) from p.globals + built-ins.
    const gscope_id = try pushScope(&p, 0);
    std.debug.assert(gscope_id == 0);
    var git = p.globals.iterator();
    while (git.next()) |entry| {
        try p.all_scopes.items[0].map.put(allocator, entry.key_ptr.*, entry.value_ptr.*);
    }
    try seedBuiltins(&p.all_scopes.items[0].map, allocator);

    var cur_scope: usize = 0;
    var cur_ret: Type = .{};
    var i: usize = 0;
    while (i < toks.len) {
        const next_i = try stepStatement(&p, i, toks.len, &cur_scope, &cur_ret);
        i = if (next_i > i) next_i else i + 1;
    }
    try p.resolveNewNodes();

    if (p.edits.items.len == 0) return allocator.dupe(u8, src);

    std.sort.heap(Edit, p.edits.items, {}, editLess);

    var out: std.ArrayListUnmanaged(u8) = .empty;
    errdefer out.deinit(allocator);
    try out.ensureTotalCapacity(allocator, src.len + p.edits.items.len * 6);

    var cursor: usize = 0;
    var ei: usize = 0;
    while (ei < p.edits.items.len) {
        const pos = p.edits.items[ei].pos;
        if (pos > src.len or pos < cursor) {
            ei += 1;
            continue;
        }
        try out.appendSlice(allocator, src[cursor..pos]);
        cursor = pos;
        while (ei < p.edits.items.len and p.edits.items[ei].pos == pos) : (ei += 1) {
            const txt: []const u8 = switch (p.edits.items[ei].kind) {
                .open_float => "float(",
                .open_vec2 => "vec2(",
                .open_vec3 => "vec3(",
                .open_vec4 => "vec4(",
                .close_paren => ")",
                .dot_zero => ".0",
            };
            try out.appendSlice(allocator, txt);
        }
    }
    try out.appendSlice(allocator, src[cursor..]);
    return out.toOwnedSlice(allocator);
}

pub fn convertShader(allocator: std.mem.Allocator, source: []const u8, target: Target) ![]u8 {
    const no_ver = try stripVersionDirectives(allocator, source);
    defer allocator.free(no_ver);

    const retok = try rewriteTokens(allocator, no_ver, target);
    defer allocator.free(retok);

    const conv_types = try applyImplicitFloatConversions(allocator, retok);
    defer allocator.free(conv_types);

    const final_body = try rewriteTexelFetch(allocator, conv_types, target);
    defer allocator.free(final_body);

    var out: std.ArrayListUnmanaged(u8) = .empty;
    errdefer out.deinit(allocator);
    try out.appendSlice(allocator, versionDirective(target));
    switch (target) {
        .es310_ext => try out.appendSlice(allocator, "#extension GL_EXT_texture_buffer : require\n"),
        .es310_oes => try out.appendSlice(allocator, "#extension GL_OES_texture_buffer : require\n"),
        else => {},
    }
    try out.appendSlice(allocator, HeaderCommon);
    if (usesNativeTbo(target)) {
        try out.appendSlice(allocator, HeaderTboPrecision);
    }
    // Ensure shader starts on a fresh line even if original file began with code on line 1.
    try out.append(allocator, '\n');
    try out.appendSlice(allocator, final_body);
    return out.toOwnedSlice(allocator);
}

// ============================== Unit tests ==============================

const testing = std.testing;

test "strip #version outside comments only, preserve line numbers and comments" {
    const src =
        \\// #version 330 in line comment
        \\/* #version 330 in block
        \\   #version 450 still in block */
        \\  #version 330 core
        \\uniform sampler2D tex;
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es300);
    defer testing.allocator.free(out);

    try testing.expect(std.mem.startsWith(u8, out, "#version 300 es\n"));
    try testing.expect(std.mem.indexOf(u8, out, "// #version 330 in line comment") != null);
    try testing.expect(std.mem.indexOf(u8, out, "#version 330 in block") != null);
    try testing.expect(std.mem.indexOf(u8, out, "330 core") == null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform sampler2D tex;") != null);
    // 'uniform sampler2D tex;' is body line 5; header contributes 1 (#version) + N (HeaderCommon) + 1 blank lines.
    const n_common = std.mem.count(u8, HeaderCommon, "\n");
    const expected_line = 1 + n_common + 1 + 5;
    var lines_it = std.mem.splitScalar(u8, out, '\n');
    var line_no: usize = 0;
    var found_line: usize = 0;
    while (lines_it.next()) |line| {
        line_no += 1;
        if (std.mem.indexOf(u8, line, "uniform sampler2D tex;") != null) found_line = line_no;
    }
    try testing.expectEqual(expected_line, found_line);
}

test "es300 converts TBO types and 2-arg texelFetch, keeps 3-arg and comments" {
    const src =
        \\#version 330
        \\uniform isamplerBuffer CloudFaces;
        \\uniform samplerBuffer Colors;
        \\uniform usamplerBuffer UBuf;
        \\uniform sampler2D normalTex;
        \\int f(int index) {
        \\    int cellX = texelFetch(CloudFaces, index).r;
        \\    int nested = texelFetch(CloudFaces, f2(a, (b + 1))).r;
        \\    // texelFetch(CloudFaces, notCode)
        \\    vec4 t = texelFetch(normalTex, ivec2(1, 2), 0);
        \\    vec4 c = texture2D(normalTex, vec2(0.5));
        \\    return cellX + nested + int(t.r + c.r);
        \\}
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es300);
    defer testing.allocator.free(out);

    try testing.expect(std.mem.indexOf(u8, out, "uniform isampler2D CloudFaces;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform sampler2D Colors;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform usampler2D UBuf;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "samplerBuffer") == null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(CloudFaces, ivec2((index) & 255, (index) >> 8), 0).r") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(CloudFaces, ivec2((f2(a, (b + 1))) & 255, (f2(a, (b + 1))) >> 8), 0).r") != null);
    try testing.expect(std.mem.indexOf(u8, out, "// texelFetch(CloudFaces, notCode)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(normalTex, ivec2(1, 2), 0)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texture(normalTex, vec2(0.5))") != null);
    // precision header must not declare samplerBuffer in es300
    try testing.expect(std.mem.indexOf(u8, out, "precision highp samplerBuffer") == null);
}

test "es310 without EXT falls back to 2D shadow textures and no samplerBuffer keywords" {
    const src =
        \\#version 330
        \\uniform isamplerBuffer CloudFaces;
        \\uniform usamplerBuffer UBuf;
        \\uniform samplerBuffer FBuf;
        \\int f(int index) { return texelFetch(CloudFaces, index).r + int(texelFetch(FBuf, index).r); }
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es310);
    defer testing.allocator.free(out);

    try testing.expect(std.mem.startsWith(u8, out, "#version 310 es\n"));
    try testing.expect(std.mem.indexOf(u8, out, "#extension") == null);
    try testing.expect(std.mem.indexOf(u8, out, "samplerBuffer") == null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform isampler2D CloudFaces;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform usampler2D UBuf;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform sampler2D FBuf;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(CloudFaces, ivec2((index) & 255, (index) >> 8), 0).r") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(FBuf, ivec2((index) & 255, (index) >> 8), 0).r") != null);
}

test "es310_ext enables GL_EXT_texture_buffer before precision and keeps native TBO syntax" {
    const src =
        \\#version 330
        \\uniform isamplerBuffer CloudFaces;
        \\uniform samplerBuffer FBuf;
        \\uniform usamplerBuffer UBuf;
        \\float f(int index) {
        \\    int n = textureSize(CloudFaces);
        \\    int cell = texelFetch(CloudFaces, index).r;
        \\    vec4 fc = texelFetch(FBuf, index);
        \\    uvec4 uc = texelFetch(UBuf, index);
        \\    return float(cell + n) + fc.r + float(uc.r) + float(TextureSizeDummyInt(index));
        \\}
        \\int TextureSizeDummyInt(int i) { return i; }
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es310_ext);
    defer testing.allocator.free(out);

    const prefix = "#version 310 es\n#extension GL_EXT_texture_buffer : require\n";
    try testing.expect(std.mem.startsWith(u8, out, prefix));
    const ext_pos = std.mem.indexOf(u8, out, "#extension GL_EXT_texture_buffer : require").?;
    const prec_pos = std.mem.indexOf(u8, out, "precision highp float;").?;
    const tbo_prec_pos = std.mem.indexOf(u8, out, "precision highp isamplerBuffer;").?;
    const body_pos = std.mem.indexOf(u8, out, "uniform isamplerBuffer CloudFaces;").?;
    try testing.expect(ext_pos < prec_pos and prec_pos < tbo_prec_pos and tbo_prec_pos < body_pos);

    try testing.expect(std.mem.indexOf(u8, out, "precision highp samplerBuffer;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "precision highp usamplerBuffer;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform samplerBuffer FBuf;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform usamplerBuffer UBuf;") != null);
    // Native TBO 2-arg texelFetch and int index must stay untouched (no float conversion, no 2D rewrite).
    try testing.expect(std.mem.indexOf(u8, out, "int cell = texelFetch(CloudFaces, index).r;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "vec4 fc = texelFetch(FBuf, index);") != null);
    try testing.expect(std.mem.indexOf(u8, out, "uvec4 uc = texelFetch(UBuf, index);") != null);
    try testing.expect(std.mem.indexOf(u8, out, "int n = textureSize(CloudFaces);") != null);
    try testing.expect(std.mem.indexOf(u8, out, "ivec2((index)") == null);
}

test "es320 uses native core TBO without EXT directive" {
    const src =
        \\#version 330
        \\uniform isamplerBuffer CloudFaces;
        \\int f(int index) { return texelFetch(CloudFaces, index).r; }
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es320);
    defer testing.allocator.free(out);

    try testing.expect(std.mem.startsWith(u8, out, "#version 320 es\n"));
    try testing.expect(std.mem.indexOf(u8, out, "#extension") == null);
    try testing.expect(std.mem.indexOf(u8, out, "uniform isamplerBuffer CloudFaces;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(CloudFaces, index).r") != null);
    try testing.expect(std.mem.indexOf(u8, out, "precision highp isamplerBuffer;") != null);
}

test "es310_oes enables GL_OES_texture_buffer before precision and keeps native TBO syntax" {
    const src =
        \\#version 330
        \\uniform isamplerBuffer CloudFaces;
        \\int f(int index) { return texelFetch(CloudFaces, index).r; }
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es310_oes);
    defer testing.allocator.free(out);

    const prefix = "#version 310 es\n#extension GL_OES_texture_buffer : require\n";
    try testing.expect(std.mem.startsWith(u8, out, prefix));
    const ext_pos = std.mem.indexOf(u8, out, "#extension GL_OES_texture_buffer : require").?;
    const prec_pos = std.mem.indexOf(u8, out, "precision highp float;").?;
    try testing.expect(ext_pos < prec_pos);
    try testing.expect(std.mem.indexOf(u8, out, "uniform isamplerBuffer CloudFaces;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texelFetch(CloudFaces, index).r") != null);
    try testing.expect(std.mem.indexOf(u8, out, "precision highp isamplerBuffer;") != null);
}

test "implicit int->float converts all 9 MC failure patterns without changing line counts" {
    const src =
        \\#version 330
        \\#define MAC_DOZEN 12
        \\#define MULTI(x) ((x) + \
        \\    3)
        \\uniform sampler2D Sprite;
        \\layout(std140) uniform Anim { int MipMapLevel; float Factor; };
        \\layout(std140) uniform LightmapInfo { float BlockFactor; };
        \\layout(std140) uniform Chunk { ivec3 ChunkPosition; ivec3 CameraBlockPos; };
        \\uniform ivec2 TextureSize;
        \\uniform int UseRgss;
        \\in ivec2 UV2;
        \\out vec2 texCoord2;
        \\float linear_fog_value(float v, float a, float b) { return (v - a) / (b - a); }
        \\vec4 sampleNearest(vec2 uv) { return texture(Sprite, uv); }
        \\vec4 sampleNearest(vec2 uv, int lod) { return textureLod(Sprite, uv, lod); }
        \\vec3 minecraft_sample_lightmap(ivec2 uv) {
        \\    return vec3(uv / 256.0);
        \\}
        \\void main() {
        \\    float a = (gl_VertexID >> 3) / 1000.0;
        \\    vec4 b = textureLod(Sprite, texCoord2, MipMapLevel);
        \\    float c = floor(texCoord2.x * 16) / 15;
        \\    float d = linear_fog_value(a.x, 0, 1);
        \\    texCoord2 = UV2;
        \\    ivec2 keep = UV2 / 16;
        \\    vec2 e = 1.0f / TextureSize;
        \\    vec3 f = vec3(1.0) + (ChunkPosition - CameraBlockPos);
        \\    float depth_layers[6] = float[](0, 0, 0, 0, 0, 0);
        \\    bool g = UseRgss == 1;
        \\    vec4 h = vec4(1, 1, 1, 0.5);
        \\}
        \\
    ;
    const nl_before = std.mem.count(u8, src, "\n");
    const out = try convertShader(testing.allocator, src, .es300);
    defer testing.allocator.free(out);
    // Header adds exactly 1 (#version) + HeaderCommon newlines + 1 separator blank line.
    const header_nl = 2 + std.mem.count(u8, HeaderCommon, "\n");
    try testing.expectEqual(nl_before + header_nl, std.mem.count(u8, out, "\n"));

    try testing.expect(std.mem.indexOf(u8, out, "float((gl_VertexID >> 3)) / 1000.0") != null);
    try testing.expect(std.mem.indexOf(u8, out, "textureLod(Sprite, texCoord2, float(MipMapLevel))") != null);
    try testing.expect(std.mem.indexOf(u8, out, "vec3(vec2(uv) / 256.0)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "floor(texCoord2.x * 16.0) / 15.0") != null);
    try testing.expect(std.mem.indexOf(u8, out, "linear_fog_value(a.x, 0.0, 1.0)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "texCoord2 = vec2(UV2);") != null);
    try testing.expect(std.mem.indexOf(u8, out, "ivec2 keep = UV2 / 16;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "1.0f / vec2(TextureSize)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "vec3(1.0) + vec3((ChunkPosition - CameraBlockPos))") != null);
    try testing.expect(std.mem.indexOf(u8, out, "float[](0.0, 0.0, 0.0, 0.0, 0.0, 0.0)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "UseRgss == 1") != null);
    try testing.expect(std.mem.indexOf(u8, out, "vec4(1, 1, 1, 0.5)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "#define MAC_DOZEN 12\n") != null);
    try testing.expect(std.mem.indexOf(u8, out, "#define MULTI(x) ((x) + \\\n    3)") != null);
}

test "implicit int->float respects scopes overloads out-params struct fields and bit ops" {
    const src =
        \\#version 330
        \\struct Light { vec3 pos; float radius; };
        \\uniform Light light;
        \\uniform float scale;
        \\uniform int mode;
        \\uniform sampler2D tex;
        \\float calc(float a) { return a + 1; }
        \\int calc(int a) { return a + 1; }
        \\void fill(out float dst) { dst = 2; }
        \\float halfOf(float v) { return v * 0.5; }
        \\void main() {
        \\    float x = 3;
        \\    int y = 4;
        \\    y = y << 2;
        \\    x = halfOf(y);
        \\    float m = light.radius / 2;
        \\    x = scale * y;
        \\    x = (y & 7) / 8.0;
        \\    float t = mode > 0 ? 1 : 0;
        \\    t = mode > 0 ? y : 2.5;
        \\    fill(x);
        \\    int z = calc(y);
        \\    float w = calc(3);
        \\    for (int i = 0; i < 4; i++) {
        \\        float inside = i / 4.0;
        \\    }
        \\    vec2 q = 1.0 / vec2(TextureSizeDummy());
        \\}
        \\ivec2 TextureSizeDummy() { return ivec2(16, 16); }
        \\
    ;
    const out = try convertShader(testing.allocator, src, .es300);
    defer testing.allocator.free(out);
    try testing.expect(std.mem.indexOf(u8, out, "float x = 3.0;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "y = y << 2;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "halfOf(float(y))") != null);
    try testing.expect(std.mem.indexOf(u8, out, "light.radius / 2.0") != null);
    try testing.expect(std.mem.indexOf(u8, out, "scale * float(y)") != null);
    try testing.expect(std.mem.indexOf(u8, out, "float((y & 7)) / 8.0") != null);
    try testing.expect(std.mem.indexOf(u8, out, "mode > 0 ? 1 : 0") != null);
    try testing.expect(std.mem.indexOf(u8, out, "mode > 0 ? float(y) : 2.5") != null);
    try testing.expect(std.mem.indexOf(u8, out, "fill(x);") != null);
    try testing.expect(std.mem.indexOf(u8, out, "int z = calc(y);") != null);
    try testing.expect(std.mem.indexOf(u8, out, "float w = float(calc(3));") != null);
    try testing.expect(std.mem.indexOf(u8, out, "float inside = float(i) / 4.0;") != null);
    try testing.expect(std.mem.indexOf(u8, out, "1.0 / vec2(TextureSizeDummy())") != null);
}
