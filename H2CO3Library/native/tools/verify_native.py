#!/usr/bin/env python3
"""
Pure-Python ELF / ABI / JNI symbol auditor for the Zig native build.

Usage examples:
  # Verify staged jniLibs produced by buildZigNativeDebug (staging/<abi>/lib*.so)
  python H2CO3Library/native/tools/verify_native.py --root H2CO3Library/build/zig-jniLibs/debug

  # Verify an APK's packaged native libraries (checks our 8 libs, symbols, closure, prebuilt libs, libunpack200)
  python H2CO3Library/native/tools/verify_native.py \
      --apk H2CO3/build/outputs/apk/debug/H2CO3Launcher-debug-1.2.1-arm64.apk \
      --prebuilt-dir H2CO3Library/src/main/jniLibs \
      --repo-root . --abis arm64-v8a

Exit code 0 = all checks passed, 1 = one or more failures.
"""

from __future__ import annotations

import argparse
import json
import struct
import sys
import tempfile
import zipfile
from pathlib import Path

ELF_MAGIC = b"\x7fELF"
PT_LOAD = 1
PT_DYNAMIC = 2
PT_INTERP = 3
PT_GNU_STACK = 0x6474E551
PF_X = 0x1

DT_NULL = 0
DT_NEEDED = 1
DT_STRTAB = 5
DT_STRSZ = 10
DT_RPATH = 15
DT_SONAME = 14
DT_RUNPATH = 29
DT_VERNEED = 0x6FFFFFFE
DT_VERNEEDNUM = 0x6FFFFFFF

SHT_DYNSYM = 11

OUR_LIBS = {
    "libh2co3_launcher.so": "h2co3_launcher",
    "libglfw.so": "glfw",
    "libdriver_helper.so": "driver_helper",
    "liblinkerhook.so": "linkerhook",
    "libawt_headless.so": "awt_headless",
    "libawt_xawt.so": "awt_xawt",
    "libpojavexec_awt.so": "pojavexec_awt",
    "libpojavexec.so": "pojavexec",
    "libzrender.so": "zrender",
}

EXPECTED_NEEDED = {
    "libh2co3_launcher.so": ["libbytehook.so"],
    "libglfw.so": ["libh2co3_launcher.so", "libdriver_helper.so"],
    "libdriver_helper.so": [],
    "liblinkerhook.so": [],
    "libawt_headless.so": [],
    "libawt_xawt.so": ["libawt_headless.so"],
    "libpojavexec_awt.so": ["libh2co3_launcher.so"],
    "libpojavexec.so": ["libh2co3_launcher.so", "libdriver_helper.so"],
    "libzrender.so": ["libEGL.so", "libGLESv3.so"],
}

# Public NDK / system libraries available on Android API 26 (plus device/vendor libs our code loads).
SYSTEM_LIBS = {
    "libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so", "libz.so",
    "libEGL.so", "libGLESv1_CM.so", "libGLESv2.so", "libGLESv3.so", "libstdc++.so",
    "libjnigraphics.so", "libvulkan.so", "libOpenSLES.so", "libaaudio.so",
    "libamidi.so", "libbinder_ndk.so", "libnativewindow.so",
}

ABI_MACHINES = {
    "arm64-v8a": (62 * 0 + 183, 2),  # EM_AARCH64, ELFCLASS64
    "armeabi-v7a": (40, 1),          # EM_ARM, ELFCLASS32
    "x86": (3, 1),                   # EM_386, ELFCLASS32
    "x86_64": (62, 2),               # EM_X86_64, ELFCLASS64
}

# Bionic symbol version tags -> first Android API level they apply to.
LIBC_VERSION_API = {
    "LIBC": 21,
    "LIBC_K": 19,
    "LIBC_L": 21,
    "LIBC_M": 23,
    "LIBC_N": 24,
    "LIBC_N_MR1": 25,
    "LIBC_O": 26,
    "LIBC_O_MR1": 27,
    "LIBC_P": 28,
    "LIBC_Q": 29,
    "LIBC_R": 30,
    "LIBC_S": 31,
    "LIBC_T": 32,
    "LIBC_U": 33,
    "LIBC_V": 34,
    "LIBC_W": 35,
}

MIN_SDK_API = 26


class ElfFile:
    def __init__(self, path: Path):
        self.path = Path(path)
        self.data = self.path.read_bytes()
        d = self.data
        if len(d) < 52 or d[:4] != ELF_MAGIC:
            raise ValueError(f"{path}: not an ELF file")
        self.ei_class = d[4]
        if self.ei_class not in (1, 2) or d[5] != 1:
            raise ValueError(f"{path}: unsupported ELF class/endianness ({d[4]}, {d[5]})")
        self.is64 = self.ei_class == 2

        if self.is64:
            (self.e_type, self.e_machine) = struct.unpack_from("<HH", d, 16)
            self.e_phoff, self.e_shoff = struct.unpack_from("<QQ", d, 32)
            self.e_phentsize, self.e_phnum, self.e_shentsize, self.e_shnum, _ = struct.unpack_from(
                "<HHHHH", d, 54
            )
        else:
            (self.e_type, self.e_machine) = struct.unpack_from("<HH", d, 16)
            self.e_phoff, self.e_shoff = struct.unpack_from("<II", d, 28)
            self.e_phentsize, self.e_phnum, self.e_shentsize, self.e_shnum, _ = struct.unpack_from(
                "<HHHHH", d, 42
            )

        self.phdrs = self._parse_phdrs()
        self.shdrs = self._parse_shdrs()

    def _parse_phdrs(self):
        out = []
        if self.e_phoff == 0 or self.e_phnum == 0:
            return out
        for i in range(self.e_phnum):
            off = self.e_phoff + i * self.e_phentsize
            if self.is64:
                p_type, p_flags, p_offset, p_vaddr, _, p_filesz, p_memsz, p_align = struct.unpack_from(
                    "<IIQQQQQQ", self.data, off
                )
            else:
                p_type, p_offset, p_vaddr, _, p_filesz, p_memsz, p_flags, p_align = struct.unpack_from(
                    "<IIIIIIII", self.data, off
                )
            out.append(
                {
                    "type": p_type,
                    "flags": p_flags,
                    "offset": p_offset,
                    "vaddr": p_vaddr,
                    "filesz": p_filesz,
                    "memsz": p_memsz,
                    "align": p_align,
                }
            )
        return out

    def _parse_shdrs(self):
        out = []
        if self.e_shoff == 0 or self.e_shnum == 0:
            return out
        for i in range(self.e_shnum):
            off = self.e_shoff + i * self.e_shentsize
            if self.is64:
                vals = struct.unpack_from("<IIQQQQIIQQ", self.data, off)
            else:
                vals = struct.unpack_from("<IIIIIIIIII", self.data, off)
            out.append(
                {
                    "name_off": vals[0],
                    "type": vals[1],
                    "offset": vals[4],
                    "size": vals[5],
                    "link": vals[6],
                    "entsize": vals[9],
                }
            )
        return out

    def vaddr_to_offset(self, vaddr: int) -> int | None:
        for p in self.phdrs:
            if p["type"] == PT_LOAD and p["vaddr"] <= vaddr < p["vaddr"] + p["filesz"]:
                return p["offset"] + (vaddr - p["vaddr"])
        return None

    def read_cstr(self, buf: bytes, offset: int) -> str:
        end = buf.find(b"\x00", offset)
        if end < 0:
            end = len(buf)
        return buf[offset:end].decode("utf-8", errors="replace")

    def dynamic_entries(self):
        dyn_off = None
        dyn_size = 0
        for p in self.phdrs:
            if p["type"] == PT_DYNAMIC:
                dyn_off, dyn_size = p["offset"], p["filesz"]
                break
        if dyn_off is None:
            return []
        ents = []
        step = 16 if self.is64 else 8
        fmt = "<qQ" if self.is64 else "<iI"
        cur = dyn_off
        end = min(len(self.data), dyn_off + dyn_size)
        while cur + step <= end:
            tag, val = struct.unpack_from(fmt, self.data, cur)
            ents.append((tag, val))
            cur += step
            if tag == DT_NULL:
                break
        return ents

    def dynamic_string_table(self):
        strtab_addr = None
        strsz = 0
        for tag, val in self.dynamic_entries():
            if tag == DT_STRTAB:
                strtab_addr = val
            elif tag == DT_STRSZ:
                strsz = val
        if strtab_addr is None:
            return b""
        off = self.vaddr_to_offset(strtab_addr)
        if off is None:
            return b""
        return self.data[off : off + strsz]

    def soname(self) -> str | None:
        strs = self.dynamic_string_table()
        for tag, val in self.dynamic_entries():
            if tag == DT_SONAME:
                return self.read_cstr(strs, val)
        return None

    def needed(self) -> list[str]:
        strs = self.dynamic_string_table()
        return [self.read_cstr(strs, v) for t, v in self.dynamic_entries() if t == DT_NEEDED]

    def rpaths(self) -> list[str]:
        strs = self.dynamic_string_table()
        return [self.read_cstr(strs, v) for t, v in self.dynamic_entries() if t in (DT_RPATH, DT_RUNPATH)]

    def interp(self) -> str | None:
        for p in self.phdrs:
            if p["type"] == PT_INTERP:
                return self.read_cstr(self.data, p["offset"])
        return None

    def dynsym_sets(self):
        defined = set()
        strong_undef = set()
        for sh in self.shdrs:
            if sh["type"] != SHT_DYNSYM:
                continue
            if sh["link"] >= len(self.shdrs):
                continue
            str_sh = self.shdrs[sh["link"]]
            strs = self.data[str_sh["offset"] : str_sh["offset"] + str_sh["size"]]
            entsize = sh["entsize"] or (24 if self.is64 else 16)
            if entsize == 0:
                continue
            count = sh["size"] // entsize
            for i in range(count):
                off = sh["offset"] + i * entsize
                if self.is64:
                    st_name, st_info, _, st_shndx = struct.unpack_from("<IBBH", self.data, off)
                else:
                    st_name = struct.unpack_from("<I", self.data, off)[0]
                    st_info = self.data[off + 12]
                    st_shndx = struct.unpack_from("<H", self.data, off + 14)[0]
                name = self.read_cstr(strs, st_name)
                bind = st_info >> 4
                if st_shndx != 0:
                    if bind in (1, 2):  # GLOBAL or WEAK
                        defined.add(name)
                else:
                    if bind == 1:  # strong undefined
                        strong_undef.add(name)
        return defined, strong_undef

    def verneed_names(self) -> set[str]:
        out = set()
        dyn = dict(self.dynamic_entries())
        if DT_VERNEED not in dyn:
            return out
        strs = self.dynamic_string_table()
        addr = dyn[DT_VERNEED]
        off = self.vaddr_to_offset(addr)
        if off is None:
            return out
        count = dyn.get(DT_VERNEEDNUM, 0)
        cur = off
        for _ in range(count or 64):
            if cur + 16 > len(self.data):
                break
            vn_version, vn_cnt, vn_file, vn_aux, vn_next = struct.unpack_from("<HHIII", self.data, cur)
            aux_cur = cur + vn_aux
            for _a in range(vn_cnt):
                if aux_cur + 16 > len(self.data):
                    break
                vna_name, vna_next = struct.unpack_from("<I", self.data, aux_cur + 8)[0], struct.unpack_from(
                    "<I", self.data, aux_cur + 12
                )[0]
                out.add(self.read_cstr(strs, vna_name))
                if vna_next == 0:
                    break
                aux_cur += vna_next
            if vn_next == 0:
                break
            cur += vn_next
        return out


def jni_mangle_class(internal_name: str) -> str:
    return jni_escape(internal_name)


def jni_escape(s: str) -> str:
    out = []
    for ch in s:
        if ch == "/":
            out.append("_")
        elif ch == "_":
            out.append("_1")
        elif ch == ";":
            out.append("_2")
        elif ch == "[":
            out.append("_3")
        elif ch.isalnum():
            out.append(ch)
        else:
            out.append("_0%04x" % ord(ch))
    return "".join(out)


def find_prebuilt_names(prebuilt_dir: Path, abi: str) -> set[str]:
    d = prebuilt_dir / abi
    if not d.is_dir():
        return set()
    return {p.name for p in d.glob("*.so")}


def collect_abi_dirs(root: Path, abis: list[str]) -> dict[str, Path]:
    result = {}
    for abi in abis:
        cand = root / abi
        if cand.is_dir():
            result[abi] = cand
        elif root.name == abi and root.is_dir():
            result[abi] = root
    return result


def audit_directory_set(
    abi_dirs: dict[str, Path],
    expected_exports: dict,
    errors: list[str],
    notes: list[str],
    prebuilt_dir: Path | None = None,
    extra_pkg_dirs: list[Path] | None = None,
    check_required_jni_symbols: bool = True,
    bytehook_libs_dir: Path | None = None,
):
    if not abi_dirs:
        errors.append("no ABI directories provided to audit_directory_set")
        return
    for abi, d in sorted(abi_dirs.items()):
        if not d.is_dir():
            errors.append(f"[{abi}] directory missing: {d}")
            continue

        # Map all available packaged libs for this ABI (our dir + optional prebuilt/extra dirs).
        available_defined: dict[str, set[str]] = {}
        available_files: dict[str, Path] = {}

        def register_lib(so_path: Path):
            name = so_path.name
            if name in available_files:
                # Duplicates are tracked via expected check later if wanted
                pass
            available_files[name] = so_path

        if extra_pkg_dirs:
            for ed in extra_pkg_dirs:
                if ed.is_dir():
                    for so in (ed / abi).glob("*.so") if (ed / abi).is_dir() else []:
                        register_lib(so)
                    for so in ed.glob("*.so"):
                        register_lib(so)
        if prebuilt_dir and (prebuilt_dir / abi).is_dir():
            for so in (prebuilt_dir / abi).glob("*.so"):
                if so.name not in available_files:
                    available_files.setdefault(so.name, so)
        if bytehook_libs_dir:
            for cand in (bytehook_libs_dir / abi, bytehook_libs_dir / f"android.{abi}"):
                if cand.is_dir():
                    for so in cand.glob("*.so"):
                        available_files.setdefault(so.name, so)

        for so in d.glob("*.so"):
            available_files[so.name] = so

        # Parse defined dynsym for all available files (needed for closure checks).
        for name, path in list(available_files.items()):
            try:
                ef = ElfFile(path)
                defs, _ = ef.dynsym_sets()
                available_defined[name] = defs
            except Exception as exc:
                errors.append(f"[{abi}] failed parsing dependency lib {name}: {exc}")

        for lib_name in OUR_LIBS:
            so_path = d / lib_name
            if not so_path.is_file():
                errors.append(f"[{abi}] missing required native library {lib_name} in {d}")
                continue
            try:
                ef = ElfFile(so_path)
            except Exception as exc:
                errors.append(f"[{abi}] {lib_name}: ELF parse error: {exc}")
                continue

            expected_mach, expected_class = ABI_MACHINES[abi]
            if ef.e_machine != expected_mach or ef.ei_class != expected_class:
                errors.append(
                    f"[{abi}] {lib_name}: wrong ELF machine/class ({ef.e_machine}, {ef.ei_class}), expected ({expected_mach}, {expected_class})"
                )
            if ef.e_type != 3:
                errors.append(f"[{abi}] {lib_name}: expected ET_DYN(3), got {ef.e_type}")

            soname = ef.soname()
            if soname != lib_name:
                errors.append(f"[{abi}] {lib_name}: SONAME mismatch: {soname!r}")

            dyn_map = dict(ef.dynamic_entries())
            # Legacy Android.mk linked liblinkerhook.so with -z global (DF_1_GLOBAL) so its
            # android_dlopen_ext/dlopen_ext interposers bind into the global symbol scope.
            if lib_name == "liblinkerhook.so":
                dt_flags_1 = dyn_map.get(0x6FFFFFFB, 0)  # DT_FLAGS_1
                if not (dt_flags_1 & 0x2):  # DF_1_GLOBAL
                    errors.append(f"[{abi}] liblinkerhook.so: missing DF_1_GLOBAL (DT_FLAGS_1={hex(dt_flags_1)})")

            # 16 KB alignment + congruence check.
            for p in ef.phdrs:
                if p["type"] == PT_LOAD:
                    align = p["align"]
                    if align < 0x4000:
                        errors.append(
                            f"[{abi}] {lib_name}: PT_LOAD align {hex(align)} < 0x4000 (16KB pages)"
                        )
                    elif align != 0 and ((p["offset"] - p["vaddr"]) % align != 0):
                        errors.append(
                            f"[{abi}] {lib_name}: PT_LOAD offset/vaddr not congruent mod {hex(align)}"
                        )
                if p["type"] == PT_GNU_STACK and (p["flags"] & PF_X):
                    errors.append(f"[{abi}] {lib_name}: executable GNU_STACK")

            if ef.rpaths():
                errors.append(f"[{abi}] {lib_name}: unexpected RPATH/RUNPATH {ef.rpaths()}")

            for need in EXPECTED_NEEDED.get(lib_name, []):
                if need not in ef.needed():
                    errors.append(
                        f"[{abi}] {lib_name}: expected DT_NEEDED {need} missing (has {ef.needed()})"
                    )

            # All DT_NEEDED entries must be resolvable in system libs or package closure.
            for need in ef.needed():
                if need in SYSTEM_LIBS or need in available_files or (d / need).is_file():
                    continue
                errors.append(
                    f"[{abi}] {lib_name}: DT_NEEDED {need} not found in system libs or ABI package dirs"
                )

            # Symbol version ceiling for minSdk 26.
            for vn in ef.verneed_names():
                if vn.startswith("LIBC"):
                    api = LIBC_VERSION_API.get(vn)
                    if api is None:
                        errors.append(
                            f"[{abi}] {lib_name}: unknown libc version tag {vn} (cannot verify minSdk 26)"
                        )
                    elif api > MIN_SDK_API:
                        errors.append(
                            f"[{abi}] {lib_name}: requires {vn} (API {api}) > minSdk {MIN_SDK_API}"
                        )

            req_syms = expected_exports.get(lib_name, [])
            defined, _undef = ef.dynsym_sets()
            missing_syms = [s for s in req_syms if s not in defined]
            if missing_syms:
                errors.append(
                    f"[{abi}] {lib_name}: missing {len(missing_syms)} required exports: {missing_syms[:15]}{'...' if len(missing_syms) > 15 else ''}"
                )
            extra_syms = sorted(s for s in defined if not s.startswith("_") and s not in req_syms)
            if extra_syms:
                errors.append(
                    f"[{abi}] {lib_name}: unexpected non-underscore exports: {extra_syms[:15]}{'...' if len(extra_syms) > 15 else ''}"
                )

            # No unresolved symbol should be an internal _glfw* or undefined project bridge hook.
            _, strong_undef = ef.dynsym_sets()
            for bad_prefix in ("_glfw",):
                bad = sorted(u for u in strong_undef if u.startswith(bad_prefix))
                if bad:
                    errors.append(f"[{abi}] {lib_name}: unresolved internal symbols {bad[:8]}")

        # Java H2CO3LauncherBridge 16 native methods split across h2co3_launcher & pojavexec_awt.
        if check_required_jni_symbols:
            launcher_path = d / "libh2co3_launcher.so"
            awt_path = d / "libpojavexec_awt.so"
            if launcher_path.is_file() and awt_path.is_file():
                l_defs, _ = ElfFile(launcher_path).dynsym_sets()
                a_defs, _ = ElfFile(awt_path).dynsym_sets()
                union = l_defs | a_defs
                cls = "org/koishi/launcher/h2co3launcher/bridge/H2CO3LauncherBridge"
                bridge_methods = [
                    "nativeClipboardReceived", "nativeGetFps", "renderAWTScreenFrame",
                    "nativeSendData", "nativeMoveWindow", "redirectStdio", "chdir", "setenv",
                    "dlopen", "setLdLibraryPath", "setupExitTrap", "refreshHitResultType",
                    "setH2CO3LauncherBridge", "setH2CO3LauncherNativeWindow", "setEventPipe", "pushEvent",
                ]
                prefix = "Java_" + jni_mangle_class(cls) + "_"
                for m in bridge_methods:
                    sym = prefix + jni_escape(m)
                    if sym not in union:
                        errors.append(f"[{abi}] H2CO3LauncherBridge.{m} JNI symbol {sym} missing in launcher/awt union")

                pojav_path = d / "libpojavexec.so"
                if pojav_path.is_file():
                    p_defs, _ = ElfFile(pojav_path).dynsym_sets()
                    cb_prefix = "Java_" + jni_mangle_class("org/lwjgl/glfw/CallbackBridge") + "_"
                    # Exported by libpojavexec.so (subset already covered by expected_exports.json).
                    # Note: Dalvik CallbackBridge declares the first 3 directly (plus 8 RegisterNatives
                    # input methods); nativeClipboard/nativeSendData/nativeSetInputReady/nativeSetGrabbing
                    # are declared in the JRE-side LWJGL-POJAV CallbackBridge, all served by libpojavexec.so.
                    cb_exports = [
                        "nativeSetWindowAttrib", "setupBridgeWindow", "getFps",
                        "nativeClipboard", "nativeSetInputReady", "nativeSetGrabbing",
                        "nativeSendData",
                    ]
                    for m in cb_exports:
                        if cb_prefix + jni_escape(m) not in p_defs:
                            errors.append(f"[{abi}] CallbackBridge JNI export missing: {m}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", type=Path, help="Directory containing <abi>/lib*.so (e.g. staged zig-jniLibs or unzipped APK lib/)")
    parser.add_argument("--abi-dir", type=Path, help="Direct ABI directory containing lib*.so (use with --abis <abi>)")
    parser.add_argument("--abi", type=str, help="ABI name when --abi-dir is used")
    parser.add_argument("--apk", type=Path, help="Path to APK to unpack and audit lib/<abi>/")
    parser.add_argument("--prebuilt-dir", type=Path, help="Path to src/main/jniLibs to verify original prebuilt libs are also packaged")
    parser.add_argument("--package-dir", action="append", type=Path, default=[], help="Extra directory with packaged libs (for DT_NEEDED closure)")
    parser.add_argument("--bytehook-libs-dir", type=Path, default=None, help="Directory containing android.<abi>/libbytehook.so (defaults to auto-detected bytehook-aar-for-zig)")
    parser.add_argument("--abis", type=str, default="arm64-v8a,armeabi-v7a,x86_64,x86", help="Comma-separated ABIs")
    parser.add_argument("--expected-json", type=Path, default=Path(__file__).resolve().with_name("expected_exports.json"))
    parser.add_argument("--repo-root", type=Path, default=None, help="Repo root for locating build/bytehook-aar-for-zig")
    args = parser.parse_args()

    abis = [a.strip() for a in args.abis.split(",") if a.strip()]
    expected_exports = json.loads(args.expected_json.read_text(encoding="utf-8"))
    errors: list[str] = []
    notes: list[str] = []

    # Locate bytehook prefab libs directory for DT_NEEDED closure checks (especially for --root staged dirs).
    bh_libs_dir = args.bytehook_libs_dir
    if bh_libs_dir is None:
        repo_root = args.repo_root
        if repo_root is None:
            # tools -> native -> H2CO3Library -> repo root
            repo_root = Path(__file__).resolve().parents[3]
        auto_bh = repo_root / "H2CO3Library" / "build" / "bytehook-aar-for-zig" / "prefab" / "modules" / "bytehook" / "libs"
        if auto_bh.is_dir():
            bh_libs_dir = auto_bh

    tmp_ctx = None
    if args.apk:
        if not args.apk.is_file():
            print(f"APK not found: {args.apk}", file=sys.stderr)
            return 1
        tmp_ctx = tempfile.TemporaryDirectory(prefix="h2co3_elf_audit_")
        lib_root = Path(tmp_ctx.name) / "lib"
        with zipfile.ZipFile(args.apk, "r") as zf:
            for info in zf.infolist():
                if info.filename.startswith("lib/") and info.filename.endswith(".so") and not info.is_dir():
                    rel = info.filename[len("lib/"):]
                    dest = lib_root / rel
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    dest.write_bytes(zf.read(info.filename))
        abi_dirs = {abi: lib_root / abi for abi in abis}
        audit_directory_set(
            abi_dirs,
            expected_exports,
            errors,
            notes,
            prebuilt_dir=args.prebuilt_dir,
            extra_pkg_dirs=args.package_dir,
            bytehook_libs_dir=bh_libs_dir,
        )
        for abi in abis:
            d = abi_dirs[abi]
            if not d.is_dir():
                errors.append(f"[{abi}] missing lib/{abi} in APK")
                continue
            # Bytehook, libc++_shared and libunpack200 requirements in packaged APK
            for req_name in ("libbytehook.so", "libc++_shared.so", "libunpack200.so"):
                if not (d / req_name).is_file():
                    errors.append(f"[{abi}] APK missing {req_name}")
            u_path = d / "libunpack200.so"
            if u_path.is_file():
                try:
                    uef = ElfFile(u_path)
                    if not uef.interp():
                        errors.append(f"[{abi}] libunpack200.so lost PT_INTERP (not executable binary)")
                except Exception as exc:
                    errors.append(f"[{abi}] libunpack200.so parse error: {exc}")
            if args.prebuilt_dir:
                orig_prebuilt = find_prebuilt_names(args.prebuilt_dir, abi)
                # In split APKs only matching ABI prebuilt files are packaged.
                packaged = {p.name for p in d.glob("*.so")}
                missing_prebuilt = sorted(orig_prebuilt - packaged)
                if missing_prebuilt:
                    errors.append(f"[{abi}] APK is missing {len(missing_prebuilt)} original prebuilt libs: {missing_prebuilt[:10]}")
            if not (d / "libc++_shared.so").exists():
                notes.append(f"[{abi}] libc++_shared.so absent")
    else:
        if args.abi_dir:
            ab = args.abi or args.abi_dir.name
            abi_dirs = {ab: args.abi_dir}
        elif args.root:
            abi_dirs = collect_abi_dirs(args.root, abis)
            for ab in abis:
                if ab not in abi_dirs:
                    errors.append(f"[{ab}] expected ABI directory not found under {args.root}")
        else:
            parser.error("Provide --root, --abi-dir, or --apk")
        audit_directory_set(
            abi_dirs,
            expected_exports,
            errors,
            notes,
            prebuilt_dir=args.prebuilt_dir,
            extra_pkg_dirs=args.package_dir,
            check_required_jni_symbols=(args.abi_dir is None and len(abi_dirs) > 0),
            bytehook_libs_dir=bh_libs_dir,
        )

    if tmp_ctx:
        tmp_ctx.cleanup()

    for n in notes:
        print("NOTE:", n)
    if errors:
        print(f"FAILED ({len(errors)} issues):")
        for e in errors:
            print("  -", e)
        return 1
    print(f"OK: native ELF / ABI / symbol audit passed for ABIs: {', '.join(sorted(abi_dirs.keys()))}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
