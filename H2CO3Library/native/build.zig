const std = @import("std");

const AbiSpec = struct {
    name: []const u8, // Android ABI directory name
    ndk_triple: []const u8,
    target_str: []const u8,
    cpu_arch: std.Target.Cpu.Arch,
    abi: std.Target.Abi,
    arm_cpu: bool = false,
};

const ABI_SPECS = [_]AbiSpec{
    .{ .name = "arm64-v8a", .ndk_triple = "aarch64-linux-android", .target_str = "aarch64-linux-android.26", .cpu_arch = .aarch64, .abi = .android },
    .{ .name = "armeabi-v7a", .ndk_triple = "arm-linux-androideabi", .target_str = "arm-linux-androideabi.26", .cpu_arch = .arm, .abi = .androideabi, .arm_cpu = true },
    .{ .name = "x86_64", .ndk_triple = "x86_64-linux-android", .target_str = "x86_64-linux-android.26", .cpu_arch = .x86_64, .abi = .android },
    .{ .name = "x86", .ndk_triple = "i686-linux-android", .target_str = "x86-linux-android.26", .cpu_arch = .x86, .abi = .android },
};

fn toForwardSlash(alloc: std.mem.Allocator, s: []const u8) ![]u8 {
    const out = try alloc.dupe(u8, s);
    for (out) |*ch| {
        if (ch.* == '\\') ch.* = '/';
    }
    return out;
}

pub fn build(b: *std.Build) void {
    const opt = b.standardOptimizeOption(.{});
    const abis_opt = b.option([]const u8, "abis", "Comma-separated Android ABIs to build") orelse "arm64-v8a,armeabi-v7a,x86_64,x86";
    const only_opt = b.option([]const u8, "only", "Comma-separated library base names to install (default all)") orelse "all";
    const link_stubs_dir = b.option([]const u8, "link-stubs-dir", "Optional dir of prebuilt cross-DSO stub .so files (<dir>/<abi>/libX.so) for isolated dev builds");
    const require_native = b.option(bool, "require-native", "Fail if native build parameters are missing") orelse false;
    const ndk_root_opt = b.option([]const u8, "ndk", "Path to Android NDK root") orelse b.graph.environ_map.get("ANDROID_NDK_HOME") orelse b.graph.environ_map.get("ANDROID_NDK_ROOT");
    const ndk_sysroot_opt = b.option([]const u8, "ndk-sysroot", "Exact path to NDK sysroot (…/sysroot)");
    const bytehook_aar_dir = b.option([]const u8, "bytehook-aar-dir", "Extracted bytehook AAR root directory");

    // Host unit tests for pure logic helpers.
    const test_step = b.step("test", "Run host unit tests");
    const unit_files = [_][]const u8{
        "src/common/utf.zig",
        "src/common/arm64_decode.zig",
        "src/common/elf_patch.zig",
        "src/zrender/glsl.zig",
        "tools/elf_set_dt_flags1.zig",
    };
    for (unit_files) |uf| {
        const t_mod = b.createModule(.{ .root_source_file = b.path(uf), .target = b.graph.host, .optimize = opt });
        const t = b.addTest(.{ .root_module = t_mod });
        const run_t = b.addRunArtifact(t);
        test_step.dependOn(&run_t.step);
    }
    const check_common_step = b.step("check-common", "Cross-compile check of common JNI/ABI helpers");

    const elf_tool_mod = b.createModule(.{
        .root_source_file = b.path("tools/elf_set_dt_flags1.zig"),
        .target = b.graph.host,
        .optimize = .ReleaseSafe,
        .link_libc = true,
    });
    const elf_flags1_tool = b.addExecutable(.{
        .name = "elf_set_dt_flags1",
        .root_module = elf_tool_mod,
    });

    const prebuilt_host: []const u8 = switch (b.graph.host.result.os.tag) {
        .windows => "windows-x86_64",
        .macos => "darwin-x86_64",
        .linux => "linux-x86_64",
        else => "linux-x86_64",
    };
    const sysroot_raw_opt: ?[]const u8 = if (ndk_sysroot_opt) |s| s else if (ndk_root_opt) |n|
        b.fmt("{s}/toolchains/llvm/prebuilt/{s}/sysroot", .{ n, prebuilt_host })
    else
        null;

    if (sysroot_raw_opt == null or bytehook_aar_dir == null) {
        const msg = "Note: native targets skipped (pass -Dndk=<NDK root> -Dbytehook-aar-dir=<AAR dir>, or run `zig build test`).\n";
        if (require_native) {
            std.debug.print("ERROR: {s}\n", .{msg});
            @panic("-Drequire-native=true but NDK or bytehook AAR directory missing");
        }
        std.debug.print("{s}", .{msg});
        return;
    }

    const sysroot = toForwardSlash(b.allocator, sysroot_raw_opt.?) catch @panic("OOM");
    const wf_libc = b.addWriteFiles();

    var abis_it = std.mem.tokenizeAny(u8, abis_opt, ",");
    while (abis_it.next()) |abi_name_raw| {
        const abi_name = std.mem.trim(u8, abi_name_raw, " \t\r\n");
        const spec: AbiSpec = for (ABI_SPECS) |s| {
            if (std.mem.eql(u8, s.name, abi_name)) break s;
        } else @panic("Unknown ABI requested in -Dabis");

        const target = b.resolveTargetQuery(.{
            .cpu_arch = spec.cpu_arch,
            .cpu_model = if (spec.arm_cpu) .{ .explicit = &std.Target.arm.cpu.cortex_a8 } else .baseline,
            .os_tag = .linux,
            .abi = spec.abi,
            .android_api_level = 26,
        });

        const lib_dir = b.fmt("{s}/usr/lib/{s}/26", .{ sysroot, spec.ndk_triple });
        const inc_root = b.fmt("{s}/usr/include", .{sysroot});
        const inc_arch = b.fmt("{s}/usr/include/{s}", .{ sysroot, spec.ndk_triple });

        const libc_lazy = wf_libc.add(b.fmt("libc_{s}.txt", .{abi_name}), b.fmt(
            \\include_dir={s}/usr/include
            \\sys_include_dir={s}/usr/include
            \\crt_dir={s}
            \\msvc_lib_dir=
            \\kernel32_lib_dir=
            \\cc_dir={s}
            \\darwin_sdk_dir=
            \\
        , .{ sysroot, sysroot, lib_dir, lib_dir }));

        // Build `translate-c` FFI modules for this ABI.
        const c_mod = makeTranslatedModule(b, target, opt, libc_lazy, inc_root, inc_arch, spec.target_str, b.path("ffi/common.h"), b.fmt("c_common_{s}.zig", .{abi_name}));
        const vk_mod = makeTranslatedModule(b, target, opt, libc_lazy, inc_root, inc_arch, spec.target_str, b.path("ffi/vulkan.h"), b.fmt("c_vk_{s}.zig", .{abi_name}));

        const common_mod = b.createModule(.{
            .root_source_file = b.path("src/common/common.zig"),
            .target = target,
            .optimize = opt,
            .link_libc = true,
            .omit_frame_pointer = false,
            .imports = &.{.{ .name = "c", .module = c_mod }},
        });
        common_mod.addSystemIncludePath(.{ .cwd_relative = inc_root });
        common_mod.addSystemIncludePath(.{ .cwd_relative = inc_arch });

        // Helper closure-like builder via struct with methods
            const DepSpec = struct { name: []const u8, compile: *std.Build.Step.Compile };

        const Factory = struct {
            b: *std.Build,
            target: std.Build.ResolvedTarget,
            opt: std.builtin.OptimizeMode,
            libc_lazy: std.Build.LazyPath,
            lib_dir: []const u8,
            cxx_lib_dir: []const u8,
            is_arm64_abi: bool,
            inc_root: []const u8,
            inc_arch: []const u8,
            c_mod: *std.Build.Module,
            vk_mod: *std.Build.Module,
            common_mod: *std.Build.Module,
            abi_name: []const u8,
            link_stubs_dir: ?[]const u8,

            fn make(self: *const @This(), name: []const u8, root_src: []const u8, with_vk: bool, syslibs: []const []const u8, link_deps: []const DepSpec) *std.Build.Step.Compile {
                var imports: std.ArrayListUnmanaged(std.Build.Module.Import) = .empty;
                imports.append(self.b.allocator, .{ .name = "c", .module = self.c_mod }) catch @panic("OOM");
                imports.append(self.b.allocator, .{ .name = "common", .module = self.common_mod }) catch @panic("OOM");
                if (with_vk) imports.append(self.b.allocator, .{ .name = "vk", .module = self.vk_mod }) catch @panic("OOM");

                const m = self.b.createModule(.{
                    .root_source_file = self.b.path(root_src),
                    .target = self.target,
                    .optimize = self.opt,
                    .link_libc = true,
                    .omit_frame_pointer = false,
                    .imports = imports.items,
                });
                m.addSystemIncludePath(.{ .cwd_relative = self.inc_root });
                m.addSystemIncludePath(.{ .cwd_relative = self.inc_arch });
                m.addLibraryPath(.{ .cwd_relative = self.lib_dir });
                for (syslibs) |sl| m.linkSystemLibrary(sl, .{ .needed = true });
                for (link_deps) |dep| {
                    if (self.link_stubs_dir) |sd| {
                        m.addObjectFile(.{ .cwd_relative = self.b.fmt("{s}/{s}/lib{s}.so", .{ sd, self.abi_name, dep.name }) });
                    } else {
                        m.addObjectFile(dep.compile.getEmittedBin());
                    }
                }

                const lib = self.b.addLibrary(.{ .name = name, .root_module = m, .linkage = .dynamic });
                lib.use_llvm = true;
                lib.use_lld = true;
                lib.link_z_max_page_size = 16384;
                lib.link_z_common_page_size = 16384;
                lib.link_z_defs = true;
                lib.each_lib_rpath = false;
                lib.setLibCFile(self.libc_lazy);
                return lib;
            }
        };

        const factory: Factory = .{
            .b = b,
            .target = target,
            .opt = opt,
            .libc_lazy = libc_lazy,
            .lib_dir = lib_dir,
            .cxx_lib_dir = b.fmt("{s}/usr/lib/{s}", .{ sysroot, spec.ndk_triple }),
            .is_arm64_abi = spec.cpu_arch == .aarch64,
            .inc_root = inc_root,
            .inc_arch = inc_arch,
            .c_mod = c_mod,
            .vk_mod = vk_mod,
            .common_mod = common_mod,
            .abi_name = abi_name,
            .link_stubs_dir = link_stubs_dir,
        };

        const log_dl_libs = [_][]const u8{ "log", "android", "m", "dl" };

        // Match legacy Android.mk DT_NEEDED graph exactly (see baseline ELF audit).
        const link_arm64_gl = struct {
            fn apply(f: *const Factory, lib: *std.Build.Step.Compile) void {
                if (f.is_arm64_abi) {
                    lib.root_module.linkSystemLibrary("EGL", .{ .needed = true });
                    lib.root_module.linkSystemLibrary("GLESv2", .{ .needed = true });
                }
            }
        }.apply;

        const lib_driver = factory.make("driver_helper", "src/driver/main.zig", false, &log_dl_libs, &.{});
        link_arm64_gl(&factory, lib_driver);

        const lib_linkerhook = factory.make("linkerhook", "src/linkerhook/main.zig", false, &[_][]const u8{ "m", "dl" }, &.{});
        // Android.mk built linkerhook from .cpp -> NDK added DT_NEEDED libc++_shared.so even without C++ stdlib calls.
        lib_linkerhook.root_module.addLibraryPath(.{ .cwd_relative = factory.cxx_lib_dir });
        lib_linkerhook.root_module.linkSystemLibrary("c++_shared", .{ .needed = true });
        // Legacy Android.mk linked linkerhook with `-z global` (DF_1_GLOBAL in DT_FLAGS_1) so its
        // android_dlopen_ext/dlopen_ext interposition symbols enter the global symbol scope even
        // when loaded via System.loadLibrary (RTLD_LOCAL). Patch DT_FLAGS_1 in place on a copy.
        const lh_flag_run = b.addRunArtifact(elf_flags1_tool);
        lh_flag_run.addFileArg(lib_linkerhook.getEmittedBin());
        const linkerhook_bin = lh_flag_run.addOutputFileArg("liblinkerhook.so");
        lh_flag_run.addArg("0x2"); // DF_1_GLOBAL

        // Bytehook prebuilt .so linked as system lib from extracted AAR prefab path.
        const bh_lib_dir = toForwardSlash(b.allocator, b.fmt("{s}/prefab/modules/bytehook/libs/android.{s}", .{ bytehook_aar_dir.?, abi_name })) catch @panic("OOM");
        var bh_imports: std.ArrayListUnmanaged(std.Build.Module.Import) = .empty;
        bh_imports.append(b.allocator, .{ .name = "c", .module = c_mod }) catch @panic("OOM");
        bh_imports.append(b.allocator, .{ .name = "common", .module = common_mod }) catch @panic("OOM");
        bh_imports.append(b.allocator, .{ .name = "vk", .module = vk_mod }) catch @panic("OOM");
        const launcher_mod = b.createModule(.{
            .root_source_file = b.path("src/launcher/main.zig"),
            .target = target,
            .optimize = opt,
            .link_libc = true,
            .omit_frame_pointer = false,
            .imports = bh_imports.items,
        });
        launcher_mod.addSystemIncludePath(.{ .cwd_relative = inc_root });
        launcher_mod.addSystemIncludePath(.{ .cwd_relative = inc_arch });
        launcher_mod.addLibraryPath(.{ .cwd_relative = lib_dir });
        launcher_mod.addLibraryPath(.{ .cwd_relative = bh_lib_dir });
        for (log_dl_libs) |sl| launcher_mod.linkSystemLibrary(sl, .{ .needed = true });
        launcher_mod.linkSystemLibrary("bytehook", .{ .needed = true });
        const lib_launcher = b.addLibrary(.{ .name = "h2co3_launcher", .root_module = launcher_mod, .linkage = .dynamic });
        lib_launcher.use_llvm = true;
        lib_launcher.use_lld = true;
        lib_launcher.link_z_max_page_size = 16384;
        lib_launcher.link_z_common_page_size = 16384;
        lib_launcher.link_z_defs = true;
        lib_launcher.each_lib_rpath = false;
        lib_launcher.setLibCFile(libc_lazy);

        const lib_glfw = factory.make("glfw", "src/glfw/main.zig", true, &log_dl_libs, &.{ .{ .name = "h2co3_launcher", .compile = lib_launcher }, .{ .name = "driver_helper", .compile = lib_driver } });
        link_arm64_gl(&factory, lib_glfw);
        const lib_awt_headless = factory.make("awt_headless", "src/xawt/headless.zig", false, &[_][]const u8{ "m", "dl" }, &.{});
        const lib_awt_xawt = factory.make("awt_xawt", "src/xawt/main.zig", false, &[_][]const u8{ "m", "dl" }, &.{});
        // Link libawt_headless.so with --no-as-needed (like LOCAL_SHARED_LIBRARIES in Android.mk)
        // so libawt_xawt.so keeps DT_NEEDED libawt_headless.so without needing exported anchor symbols.
        lib_awt_xawt.root_module.addLibraryPath(lib_awt_headless.getEmittedBinDirectory());
        lib_awt_xawt.root_module.linkSystemLibrary("awt_headless", .{ .needed = true });
        lib_awt_xawt.step.dependOn(&lib_awt_headless.step);
        const lib_pojav_awt = factory.make("pojavexec_awt", "src/awt/main.zig", false, &[_][]const u8{ "m", "dl" }, &.{.{ .name = "h2co3_launcher", .compile = lib_launcher }});
        const lib_pojav = factory.make("pojavexec", "src/pojav/main.zig", true, &log_dl_libs, &.{ .{ .name = "h2co3_launcher", .compile = lib_launcher }, .{ .name = "driver_helper", .compile = lib_driver } });
        link_arm64_gl(&factory, lib_pojav);
        const lib_zrender = factory.make("zrender", "src/zrender/main.zig", false, &.{ "dl", "EGL", "GLESv3", "log" }, &.{});
        // Smoke-test probe only built when explicitly requested via -Donly=smokehelper;
        // it must never be installed by default (never packaged into the real APK).
        const lib_smoke = factory.make("smokehelper", "tools/smoke/smokehelper.zig", false, &[_][]const u8{"dl"}, &.{});

        const NamedLib = struct { name: []const u8, lib: *std.Build.Step.Compile };
        const all_libs = [_]NamedLib{
            .{ .name = "h2co3_launcher", .lib = lib_launcher },
            .{ .name = "glfw", .lib = lib_glfw },
            .{ .name = "driver_helper", .lib = lib_driver },
            .{ .name = "awt_headless", .lib = lib_awt_headless },
            .{ .name = "awt_xawt", .lib = lib_awt_xawt },
            .{ .name = "pojavexec_awt", .lib = lib_pojav_awt },
            .{ .name = "pojavexec", .lib = lib_pojav },
            .{ .name = "zrender", .lib = lib_zrender },
        };

        for (all_libs) |entry| {
            if (!libEnabled(only_opt, entry.name)) continue;
            const dest = b.fmt("{s}/lib{s}.so", .{ abi_name, entry.name });
            const inst = b.addInstallFile(entry.lib.getEmittedBin(), dest);
            b.getInstallStep().dependOn(&inst.step);
        }
        if (libEnabled(only_opt, "linkerhook")) {
            const inst = b.addInstallFile(linkerhook_bin, b.fmt("{s}/liblinkerhook.so", .{abi_name}));
            b.getInstallStep().dependOn(&inst.step);
        }
        if (!std.mem.eql(u8, only_opt, "all") and libEnabled(only_opt, "smokehelper")) {
            const inst = b.addInstallFile(lib_smoke.getEmittedBin(), b.fmt("{s}/libsmokehelper.so", .{abi_name}));
            b.getInstallStep().dependOn(&inst.step);
        }

        // Keep libc++_shared.so packaged for prebuilt consumers (libshaderconv.so / libvgpu.so etc).
        if (libEnabled(only_opt, "__cxx__")) {
            const cxx_shared_path = b.fmt("{s}/usr/lib/{s}/libc++_shared.so", .{ sysroot, spec.ndk_triple });
            const inst_cxx = b.addInstallFile(.{ .cwd_relative = cxx_shared_path }, b.fmt("{s}/libc++_shared.so", .{abi_name}));
            b.getInstallStep().dependOn(&inst_cxx.step);
        }

        // Compile-only check of common module APIs on this target ABI.
        const chk_mod = b.createModule(.{
            .root_source_file = b.path("src/common/compile_check.zig"),
            .target = target,
            .optimize = opt,
            .link_libc = true,
            .imports = &.{ .{ .name = "c", .module = c_mod }, .{ .name = "common", .module = common_mod } },
        });
        chk_mod.addSystemIncludePath(.{ .cwd_relative = inc_root });
        chk_mod.addSystemIncludePath(.{ .cwd_relative = inc_arch });
        chk_mod.addLibraryPath(.{ .cwd_relative = lib_dir });
        chk_mod.linkSystemLibrary("log", .{ .needed = true });
        const chk_lib = b.addLibrary(.{ .name = "h2co3_common_check", .root_module = chk_mod, .linkage = .dynamic });
        chk_lib.use_llvm = true;
        chk_lib.use_lld = true;
        chk_lib.link_z_max_page_size = 16384;
        chk_lib.link_z_defs = true;
        chk_lib.setLibCFile(libc_lazy);
        check_common_step.dependOn(&chk_lib.step);
    }
}

fn libEnabled(only_opt: []const u8, name: []const u8) bool {
    if (std.mem.eql(u8, only_opt, "all")) return true;
    if (name[0] == '_') return false; // internal cxx copy only when explicitly requested via all
    var it = std.mem.tokenizeAny(u8, only_opt, ",");
    while (it.next()) |tok| {
        if (std.mem.eql(u8, std.mem.trim(u8, tok, " \t\r\n"), name)) return true;
    }
    return false;
}

fn makeTranslatedModule(
    b: *std.Build,
    target: std.Build.ResolvedTarget,
    opt: std.builtin.OptimizeMode,
    libc_lazy: std.Build.LazyPath,
    inc_root: []const u8,
    inc_arch: []const u8,
    target_str: []const u8,
    header_path: std.Build.LazyPath,
    out_name: []const u8,
) *std.Build.Module {
    const tr = b.addSystemCommand(&.{ b.graph.zig_exe, "translate-c" });
    tr.addArgs(&.{ "-target", target_str, "--libc" });
    tr.addFileArg(libc_lazy);
    tr.addArgs(&.{
        // NDK <= 27 guards GNU extensions such as pipe2 behind _GNU_SOURCE.
        "-D_GNU_SOURCE",
        "-D__ANDROID_API__=26",
        "-D__ANDROID_MIN_SDK_VERSION__=26",
        "-D__ANDROID__=1",
        "-DBIONIC_IOCTL_NO_SIGNEDNESS_OVERLOAD=1",
        "-DVK_USE_PLATFORM_ANDROID_KHR=1",
        "-isystem",
    });
    tr.addDirectoryArg(.{ .cwd_relative = inc_root });
    tr.addArg("-isystem");
    tr.addDirectoryArg(.{ .cwd_relative = inc_arch });
    tr.addFileArg(header_path);
    const wf_one = b.addWriteFiles();
    const copied = wf_one.addCopyFile(tr.captureStdOut(.{}), out_name);

    const cm = b.createModule(.{
        .root_source_file = copied,
        .target = target,
        .optimize = opt,
        .link_libc = true,
        .omit_frame_pointer = false,
    });
    cm.addSystemIncludePath(.{ .cwd_relative = inc_root });
    cm.addSystemIncludePath(.{ .cwd_relative = inc_arch });
    return cm;
}
