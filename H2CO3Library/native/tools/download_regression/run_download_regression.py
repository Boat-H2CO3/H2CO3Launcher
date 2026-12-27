#!/usr/bin/env python3
"""Red-to-green regression runner for the H2CO3 library-download bug.

Runs GameLibrariesTaskTest twice against the same freshly compiled project classes:
  RED   -> GameLibrariesTask / LibraryDownloadTask from `git show HEAD:<path>` (pre-fix)
           shadow the fixed classes on the classpath. Must exit non-zero with 5 failures.
  GREEN -> Fixed classes in H2CO3Library/build/intermediates/javac/debug/.../classes.
           Must exit 0 with "OK (5 tests)".

Does not modify any Gradle build files. Requires JDK 17+ (JAVA_HOME or `java` on PATH),
Android SDK platform android-35, and JUnit 4.13.2 + hamcrest-core 1.3 (auto-resolved from
~/.gradle/caches/modules-2 or JUNIT_DIR).
"""
import os
import shutil
import subprocess
import sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[3]
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or (Path(os.environ["LOCALAPPDATA"]) / "Android" / "Sdk"))
ANDROID_JAR = SDK / "platforms" / "android-35" / "android.jar"
GRADLE_CACHE = Path.home() / ".gradle" / "caches" / "modules-2" / "files-2.1"
WORK = Path(os.environ.get("TEMP", str(Path.cwd()))) / "h2co3_dl_red_green"

if os.environ.get("JAVA_HOME"):
    JAVAC = Path(os.environ["JAVA_HOME"]) / "bin" / "javac"
    JAVA = Path(os.environ["JAVA_HOME"]) / "bin" / "java"
else:
    JAVAC, JAVA = "javac", "java"


def find_jar(prefix: str) -> Path:
    candidates = sorted(GRADLE_CACHE.rglob(f"{prefix}*.jar"))
    candidates = [p for p in candidates if "-sources" not in p.name and "-javadoc" not in p.name]
    if not candidates:
        sys.exit(f"Missing dependency jar {prefix}*.jar in {GRADLE_CACHE}; run a Gradle build first or set up caches.")
    return candidates[0]


def main() -> int:
    work = WORK
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)

    env = dict(os.environ)
    r = subprocess.run(
        [str(REPO / "gradlew.bat"), ":H2CO3Library:compileDebugJavaWithJavac",
         ":ZipFileSystem:compileDebugJavaWithJavac", "--console=plain", "-q", "--max-workers=2"],
        cwd=str(REPO), env=env, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=900,
    )
    print("gradle compile rc =", r.returncode)
    if r.returncode != 0:
        print(r.stdout[-3000:], r.stderr[-3000:])
        return 2

    needed_prefixes = ("gson-", "xz-", "commons-io-", "commons-compress-", "commons-lang3-", "guava-")
    jars = [str(find_jar(p)) for p in needed_prefixes]

    debug_classes = REPO / "H2CO3Library/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
    zipfs_classes = REPO / "ZipFileSystem/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
    stub_out = work / "stub_classes"
    stub_src_dir = HERE / "android_test_stubs"
    sc = subprocess.run(
        [str(JAVAC), "-encoding", "UTF-8", "-cp", str(ANDROID_JAR), "-d", str(stub_out)]
        + [str(p) for p in stub_src_dir.rglob("*.java")],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    if sc.returncode != 0:
        print("stub javac failed:", sc.stderr)
        return 3

    base_cp = os.pathsep.join([
        str(stub_out), str(debug_classes), str(zipfs_classes), str(ANDROID_JAR),
        str(find_jar("junit-4.13.2")), str(find_jar("hamcrest-core-1.3")),
    ] + jars)

    # Compile HEAD pre-fix versions into red_classes (classpath shadowing for the RED run only).
    red_src_root, red_classes = work / "red_src", work / "red_classes"
    red_classes.mkdir()
    rel_files = [
        "H2CO3Library/src/main/java/org/koishi/launcher/h2co3core/download/game/GameLibrariesTask.java",
        "H2CO3Library/src/main/java/org/koishi/launcher/h2co3core/download/game/LibraryDownloadTask.java",
    ]
    src_paths = []
    for rel in rel_files:
        content = subprocess.run(["git", "show", f"HEAD:{rel}"], cwd=str(REPO), capture_output=True, check=True).stdout
        dst = red_src_root / Path(rel).name
        dst.parent.mkdir(parents=True, exist_ok=True)
        dst.write_bytes(content)
        src_paths.append(str(dst))

    jc_red = subprocess.run(
        [str(JAVAC), "-encoding", "UTF-8", "-cp", base_cp, "-d", str(red_classes)] + src_paths,
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    print("javac HEAD pre-fix classes rc =", jc_red.returncode)
    if jc_red.returncode != 0:
        print(jc_red.stderr)
        return 3

    test_out = work / "test_classes"
    test_out.mkdir()
    jc_test = subprocess.run(
        [str(JAVAC), "-encoding", "UTF-8", "-cp", base_cp, "-d", str(test_out),
         str(HERE / "GameLibrariesTaskTest.java")],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    print("javac test class rc =", jc_test.returncode)
    if jc_test.returncode != 0:
        print(jc_test.stderr)
        return 4

    results = {}
    for label, cp in [
        ("RED", os.pathsep.join([str(red_classes), str(test_out), base_cp])),
        ("GREEN", os.pathsep.join([str(test_out), base_cp])),
    ]:
        jr = subprocess.run(
            [str(JAVA), "-Dfile.encoding=UTF-8", "-cp", cp, "org.junit.runner.JUnitCore",
             "org.koishi.launcher.h2co3core.download.GameLibrariesTaskTest"],
            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=180,
        )
        log = jr.stdout + "\n--- STDERR ---\n" + jr.stderr
        log_path = work / f"dl_bug_{label.lower()}.log"
        log_path.write_text(log, encoding="utf-8")
        results[label] = (jr.returncode, jr.stdout, log_path)
        print(f"===== {label} (exit={jr.returncode}) -> {log_path} =====")
        print(jr.stdout)

    red_rc, red_out, _ = results["RED"]
    green_rc, green_out, _ = results["GREEN"]
    ok = red_rc != 0 and "Tests run: 5,  Failures: 5" in red_out and green_rc == 0 and "OK (5 tests)" in green_out
    print("DOWNLOAD_RED_GREEN_VERIFIED" if ok else "DOWNLOAD_RED_GREEN_UNEXPECTED_RESULT")
    return 0 if ok else 5


if __name__ == "__main__":
    sys.exit(main())
