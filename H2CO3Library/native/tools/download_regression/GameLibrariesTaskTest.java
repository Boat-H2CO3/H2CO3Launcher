package org.koishi.launcher.h2co3core.download;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.sun.net.httpserver.HttpServer;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.koishi.launcher.h2co3core.download.game.GameLibrariesTask;
import org.koishi.launcher.h2co3core.download.game.LibraryDownloadTask;
import org.koishi.launcher.h2co3core.game.Artifact;
import org.koishi.launcher.h2co3core.game.DefaultGameRepository;
import org.koishi.launcher.h2co3core.game.LibrariesDownloadInfo;
import org.koishi.launcher.h2co3core.game.Library;
import org.koishi.launcher.h2co3core.game.LibraryDownloadInfo;
import org.koishi.launcher.h2co3core.game.Version;
import org.koishi.launcher.h2co3core.task.AsyncTaskExecutor;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.util.DigestUtils;
import org.koishi.launcher.h2co3core.util.io.CompressingUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class GameLibrariesTaskTest {

    private Path tempDir;
    private HttpServer server;
    private String baseUrl;
    private final Map<String, byte[]> remoteFiles = new ConcurrentHashMap<>();
    private final AtomicInteger getCount = new AtomicInteger();

    private DefaultGameRepository gameRepository;
    private DefaultCacheRepository cacheRepository;
    private DefaultDependencyManager dependencyManager;
    private Version version;

    @Before
    public void setUp() throws Exception {
        org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools.CONTEXT = new android.content.Context();
        tempDir = Files.createTempDirectory("h2co3-lib-dl-test");
        gameRepository = new DefaultGameRepository(tempDir.resolve("game").toFile());
        cacheRepository = new DefaultCacheRepository(tempDir.resolve("cache"));

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String key = exchange.getRequestURI().getPath().substring(1);
            byte[] body = remoteFiles.get(key);
            if ("HEAD".equals(exchange.getRequestMethod())) {
                if (body == null) {
                    exchange.sendResponseHeaders(404, -1);
                } else {
                    exchange.getResponseHeaders().set("Content-Length", String.valueOf(body.length));
                    exchange.sendResponseHeaders(200, -1);
                }
                exchange.close();
                return;
            }
            if (body == null) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }
            getCount.incrementAndGet();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/";

        DownloadProvider provider = new DownloadProvider() {
            @Override
            public String getVersionListURL() {
                return baseUrl;
            }

            @Override
            public String getAssetBaseURL() {
                return baseUrl;
            }

            @Override
            public String injectURL(String url) {
                return url;
            }

            @Override
            public VersionList<?> getVersionListById(String id) {
                return null;
            }

            @Override
            public int getConcurrency() {
                return 4;
            }
        };
        dependencyManager = new DefaultDependencyManager(gameRepository, provider, cacheRepository);
        version = new Version("test-1.20.1");
        version.setVersion("1.20.1");
    }

    @After
    public void tearDown() throws Exception {
        if (server != null) server.stop(0);
        if (tempDir != null) {
            try (var walk = Files.walk(tempDir)) {
                walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (IOException ignored) {
                    }
                });
            }
        }
    }

    private static byte[] makeJar(String entryName, String content) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            zos.putNextEntry(new ZipEntry(entryName));
            zos.write(content.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return bos.toByteArray();
    }

    private Library addLibrary(String name, byte[] remoteContent, boolean withSha1) throws Exception {
        String path = "org/test/" + name + "/1.0/" + name + "-1.0.jar";
        String url = baseUrl + path;
        if (remoteContent != null) {
            remoteFiles.put(path, remoteContent);
        }
        String sha1 = withSha1 && remoteContent != null
                ? DigestUtils.digestToString("SHA-1", remoteContent) : null;
        LibraryDownloadInfo info = new LibraryDownloadInfo(path, url, sha1, remoteContent != null ? remoteContent.length : 0);
        Library lib = new Library(new Artifact("org.test", name, "1.0"), null, new LibrariesDownloadInfo(info));
        version.setLibraries(appendLib(version.getLibraries(), lib));
        return lib;
    }

    private static List<Library> appendLib(List<Library> old, Library add) {
        List<Library> list = new ArrayList<>(old == null ? List.of() : old);
        list.add(add);
        return list;
    }

    private Path libFile(Library lib) {
        return gameRepository.getLibraryFile(version, lib).toPath();
    }

    private static void assertValidZip(Path jar) throws Exception {
        assertTrue("Expected non-empty jar: " + jar, Files.isRegularFile(jar) && Files.size(jar) > 0);
        try (FileSystem fs = CompressingUtils.createReadOnlyZipFileSystem(jar)) {
            assertTrue(Files.exists(fs.getPath("/marker.txt")));
        }
    }

    @Test
    public void missingLibrariesAreDownloadedThroughExecutor() throws Exception {
        List<Library> libs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            libs.add(addLibrary("lib" + i, makeJar("marker.txt", "content-" + i), true));
        }

        GameLibrariesTask task = new GameLibrariesTask(dependencyManager, version, false, libs);
        boolean ok = new AsyncTaskExecutor(task).test();

        assertTrue("GameLibrariesTask execution should succeed", ok);
        for (int i = 0; i < 5; i++) {
            Path jar = libFile(libs.get(i));
            assertTrue("Missing library was not downloaded: " + jar, Files.isRegularFile(jar));
            assertArrayEquals(remoteFiles.get(libs.get(i).getDownload().getPath()), Files.readAllBytes(jar));
        }
        assertTrue("Network GETs must occur for the 5 libraries (url probing may add extra GETs)", getCount.get() >= 5);
    }

    @Test
    public void getDependenciesExposesScheduledLibraryTasksAndIsIdempotent() throws Exception {
        List<Library> libs = new ArrayList<>();
        libs.add(addLibrary("dep0", makeJar("marker.txt", "0"), true));
        libs.add(addLibrary("dep1", makeJar("marker.txt", "1"), true));

        Task<?> task = new GameLibrariesTask(dependencyManager, version, false, libs);
        task.execute();
        Collection<? extends Task<?>> deps = task.getDependencies();
        assertEquals(2, deps.size());

        task.execute();
        assertEquals("Re-running execute() must not duplicate pending downloads", 2, task.getDependencies().size());
    }

    @Test
    public void shouldDownloadLibraryRejectsBrokenFilesEvenWithoutIntegrityCheck() throws Exception {
        Library good = addLibrary("good", makeJar("marker.txt", "ok"), true);
        Library empty = addLibrary("empty", makeJar("marker.txt", "e"), true);
        Library corrupt = addLibrary("corrupt", makeJar("marker.txt", "c"), true);
        Library wrongHash = addLibrary("wronghash", makeJar("marker.txt", "w"), true);

        for (Library l : new Library[]{good, empty, corrupt, wrongHash}) {
            Files.createDirectories(libFile(l).getParent());
        }
        Files.write(libFile(good), remoteFiles.get(good.getDownload().getPath()));
        Files.createFile(libFile(empty));
        Files.write(libFile(corrupt), new byte[]{1, 2, 3, 4, 5});
        Files.write(libFile(wrongHash), makeJar("marker.txt", "tampered"));

        assertFalse(GameLibrariesTask.shouldDownloadLibrary(gameRepository, version, good, false));
        assertTrue("0-byte jar must be re-downloaded even when integrityCheck=false",
                GameLibrariesTask.shouldDownloadLibrary(gameRepository, version, empty, false));
        assertTrue("Non-ZIP garbage jar must be re-downloaded even when integrityCheck=false",
                GameLibrariesTask.shouldDownloadLibrary(gameRepository, version, corrupt, false));
        assertTrue("SHA-1 mismatch jar must be re-downloaded even when integrityCheck=false",
                GameLibrariesTask.shouldDownloadLibrary(gameRepository, version, wrongHash, false));
    }

    @Test
    public void truncatedExistingJarIsRedownloadedOnNormalLaunch() throws Exception {
        byte[] goodBytes = makeJar("marker.txt", "full content");
        Library lib = addLibrary("trunc", goodBytes, true);
        Path target = libFile(lib);
        Files.createDirectories(target.getParent());
        Files.write(target, Arrays.copyOf(goodBytes, goodBytes.length / 2));

        GameLibrariesTask task = new GameLibrariesTask(dependencyManager, version, false, List.of(lib));
        assertTrue(new AsyncTaskExecutor(task).test());
        assertArrayEquals(goodBytes, Files.readAllBytes(target));
        assertValidZip(target);
    }

    @Test
    public void corruptUnhashedCacheFileFallsBackToNetworkDownload() throws Exception {
        byte[] goodBytes = makeJar("marker.txt", "from-network");
        Library lib = addLibrary("nochecksum", goodBytes, false);

        // Simulate an old common-directory cached file (libraries/<path>) with corrupt content.
        Path oldCacheJar = tempDir.resolve("cache").resolve("libraries").resolve(lib.getDownload().getPath());
        Files.createDirectories(oldCacheJar.getParent());
        Files.write(oldCacheJar, new byte[]{0x50, 0x4b, 0x03}); // truncated ZIP magic, invalid

        LibraryDownloadTask task = new LibraryDownloadTask(dependencyManager, libFile(lib).toFile(), lib);
        assertTrue("LibraryDownloadTask should succeed via network fallback", new AsyncTaskExecutor(task).test());
        assertArrayEquals(goodBytes, Files.readAllBytes(libFile(lib)));
        assertTrue("Corrupted cached copy must not be accepted as 'cached' without download",
                getCount.get() >= 1);
    }
}
