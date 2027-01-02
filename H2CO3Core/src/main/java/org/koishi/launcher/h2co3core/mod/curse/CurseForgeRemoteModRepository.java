/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2021  huangyuhui <huanghongxun2008@126.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.koishi.launcher.h2co3core.mod.curse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.Checksum;

import org.jetbrains.annotations.Nullable;
import org.koishi.launcher.h2co3core.mod.LocalModFile;
import org.koishi.launcher.h2co3core.mod.RemoteMod;
import org.koishi.launcher.h2co3core.mod.RemoteModCache;
import org.koishi.launcher.h2co3core.mod.RemoteModRepository;
import org.koishi.launcher.h2co3core.R;
import org.koishi.launcher.h2co3core.util.io.HttpRequest;
import org.koishi.launcher.h2co3core.util.LauncherPaths;
import org.koishi.launcher.h2co3core.util.MurmurHash2;
import org.koishi.launcher.h2co3core.util.Pair;
import org.koishi.launcher.h2co3core.util.StringUtils;

import com.google.gson.reflect.TypeToken;

import static org.koishi.launcher.h2co3core.util.Lang.mapOf;
import static org.koishi.launcher.h2co3core.util.Pair.pair;

public final class CurseForgeRemoteModRepository implements RemoteModRepository {

    public static final int SECTION_BUKKIT_PLUGIN = 5;
    public static final int SECTION_MOD = 6;
    public static final int SECTION_RESOURCE_PACK = 12;
    public static final int SECTION_WORLD = 17;
    public static final int SECTION_MODPACK = 4471;
    public static final int SECTION_CUSTOMIZATION = 4546;
    public static final int SECTION_ADDONS = 4559; // For Pocket Edition
    public static final int SECTION_UNKNOWN1 = 4944;
    public static final int SECTION_UNKNOWN2 = 4979;
    public static final int SECTION_UNKNOWN3 = 4984;
    public static final int SECTION_SHADER_PACK = 6552;
    public static final CurseForgeRemoteModRepository MODS = new CurseForgeRemoteModRepository(RemoteModRepository.Type.MOD, SECTION_MOD);
    public static final CurseForgeRemoteModRepository MODPACKS = new CurseForgeRemoteModRepository(RemoteModRepository.Type.MODPACK, SECTION_MODPACK);
    public static final CurseForgeRemoteModRepository RESOURCE_PACKS = new CurseForgeRemoteModRepository(RemoteModRepository.Type.RESOURCE_PACK, SECTION_RESOURCE_PACK);
    public static final CurseForgeRemoteModRepository WORLDS = new CurseForgeRemoteModRepository(RemoteModRepository.Type.WORLD, SECTION_WORLD);
    public static final CurseForgeRemoteModRepository CUSTOMIZATIONS = new CurseForgeRemoteModRepository(RemoteModRepository.Type.CUSTOMIZATION, SECTION_CUSTOMIZATION);
    public static final CurseForgeRemoteModRepository SHADER_PACKS = new CurseForgeRemoteModRepository(Type.SHADER_PACK, SECTION_SHADER_PACK);
    private static final String PREFIX = "https://api.curseforge.com";
    private static final String apiKey = LauncherPaths.CONTEXT.getString(R.string.curse_api_key);
    private static final int WORD_PERFECT_MATCH_WEIGHT = 5;
    private final Type type;
    private final int section;
    public CurseForgeRemoteModRepository(Type type, int section) {
        this.type = type;
        this.section = section;
    }

    public static boolean isAvailable() {
        return !apiKey.equals("null");
    }

    @Override
    public Type getType() {
        return type;
    }

    private int toModsSearchSortField(SortType sort) {
        // https://docs.curseforge.com/#tocS_ModsSearchSortField
        switch (sort) {
            case DATE_CREATED:
                return 1;
            case POPULARITY:
                return 2;
            case LAST_UPDATED:
                return 3;
            case NAME:
                return 4;
            case AUTHOR:
                return 5;
            case TOTAL_DOWNLOADS:
                return 6;
            default:
                return 8;
        }
    }

    private String toSortOrder(SortOrder sortOrder) {
        // https://docs.curseforge.com/#tocS_SortOrder
        switch (sortOrder) {
            case ASC:
                return "asc";
            case DESC:
                return "desc";
        }
        return "asc";
    }

    private int calculateTotalPages(Response<List<CurseAddon>> response, int pageSize) {
        return (int) Math.ceil((double) Math.min(response.pagination.totalCount, 10000) / pageSize);
    }

    @Override
    public SearchResult search(String gameVersion, @Nullable RemoteModRepository.Category category, int pageOffset, int pageSize, String searchFilter, SortType sortType, SortOrder sortOrder) throws IOException {
        int categoryId = 0;
        if (category != null) categoryId = ((CurseAddon.Category) category.getSelf()).getId();
        Response<List<CurseAddon>> response = HttpRequest.GET(PREFIX + "/v1/mods/search",
                        pair("gameId", "432"),
                        pair("classId", Integer.toString(section)),
                        pair("categoryId", Integer.toString(categoryId)),
                        pair("gameVersion", gameVersion),
                        pair("searchFilter", searchFilter),
                        pair("sortField", Integer.toString(toModsSearchSortField(sortType))),
                        pair("sortOrder", toSortOrder(sortOrder)),
                        pair("index", Integer.toString(pageOffset * pageSize)),
                        pair("pageSize", Integer.toString(pageSize)))
                .header("X-API-KEY", apiKey)
                .getJson(new TypeToken<Response<List<CurseAddon>>>() {
                }.getType());
        if (searchFilter.isEmpty()) {
            return new SearchResult(response.getData().stream().map(CurseAddon::toMod), calculateTotalPages(response, pageSize));
        }

        String lowerCaseSearchFilter = searchFilter.toLowerCase();
        Map<String, Integer> searchFilterWords = new HashMap<>();
        for (String s : StringUtils.tokenize(lowerCaseSearchFilter)) {
            searchFilterWords.put(s, searchFilterWords.getOrDefault(s, 0) + 1);
        }

        StringUtils.LevCalculator levCalculator = new StringUtils.LevCalculator();

        return new SearchResult(response.getData().stream().map(CurseAddon::toMod).map(remoteMod -> {
            String lowerCaseResult = remoteMod.getTitle().toLowerCase();
            int diff = levCalculator.calc(lowerCaseSearchFilter, lowerCaseResult);

            for (String s : StringUtils.tokenize(lowerCaseResult)) {
                if (searchFilterWords.containsKey(s)) {
                    diff -= WORD_PERFECT_MATCH_WEIGHT * searchFilterWords.get(s) * s.length();
                }
            }

            return pair(remoteMod, diff);
        }).sorted(Comparator.comparingInt(Pair::getValue)).map(Pair::getKey), response.getData().stream().map(CurseAddon::toMod), calculateTotalPages(response, pageSize));
    }

    private static final long IGNORED_FINGERPRINT = 811513880;
    private static final long IGNORED_FINGERPRINT_UNKNOWN = 252446230;

    private static boolean isIgnoredFingerprint(long hash) {
        return hash == IGNORED_FINGERPRINT || hash == IGNORED_FINGERPRINT_UNKNOWN;
    }

    /**
     * 计算 CurseForge 文件指纹：剔除空白符（0x9/0xa/0xd/0x20）后按 MurmurHash2 32 位（种子 1）哈希。
     * 采用流式两遍扫描（1MB 缓冲），不在内存中保留整个过滤后的文件，避免大文件 OOM。
     */
    public static long calculateFingerprint(Path file) throws IOException {
        try (SeekableByteChannel channel = Files.newByteChannel(file, StandardOpenOption.READ)) {
            long startPosition = channel.position();

            byte[] bufferArray = new byte[1024 * 1024];
            ByteBuffer buffer = ByteBuffer.wrap(bufferArray);

            // 第一遍：统计过滤空白符后的总长度
            long filteredLength = 0;
            while (channel.read(buffer) > 0) {
                int len = buffer.position();
                for (int i = 0; i < len; i++) {
                    byte b = bufferArray[i];
                    if (b != 0x9 && b != 0xa && b != 0xd && b != 0x20) {
                        filteredLength++;
                    }
                }
                buffer.clear();
            }

            channel.position(startPosition);

            // 第二遍：原地剔除空白符，喂给流式哈希
            Checksum hasher = MurmurHash2.hash32(filteredLength, 1);
            while (channel.read(buffer) > 0) {
                int len = buffer.position();

                int pos = 0;
                while (pos < len) {
                    byte b = bufferArray[pos];
                    if (b == 0x9 || b == 0xa || b == 0xd || b == 0x20) {
                        break;
                    }
                    pos++;
                }

                if (pos < len) {
                    int pos2 = pos + 1;
                    while (pos2 < len) {
                        byte b = bufferArray[pos2];
                        if (b != 0x9 && b != 0xa && b != 0xd && b != 0x20) {
                            bufferArray[pos++] = b;
                        }
                        pos2++;
                    }
                }

                hasher.update(bufferArray, 0, pos);
                buffer.clear();
            }
            return hasher.getValue();
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new IOException(e);
        }
    }

    @Override
    public Optional<RemoteMod.Version> getRemoteVersionByLocalFile(LocalModFile localModFile, Path file) throws IOException {
        long hash = calculateFingerprint(file);
        // Workaround for https://github.com/HMCL-dev/HMCL/issues/4597
        // 1.20.1 Forge GeckoLib（id=388172）与wonderland.jar real one（id=1634457）
        if (isIgnoredFingerprint(hash)) {
            return Optional.empty();
        }

        // 指纹按文件内容寻址，命中结果与负结果均永久缓存
        RemoteModCache.CachedValue<CurseAddon.LatestFile> cached = RemoteModCache.getCached("cf:fp:" + hash, CurseAddon.LatestFile.class);
        if (cached != null) {
            CurseAddon.LatestFile match = cached.getValue();
            return match == null ? Optional.empty() : Optional.of(match.toVersion());
        }

        FingerprintMatchesResult result = matchFingerprintResponse(Collections.singletonList(hash));
        CurseAddon.LatestFile match = result.getExactMatches() == null ? null : result.getExactMatches().stream()
                .map(FingerprintMatch::getFile)
                .filter(Objects::nonNull)
                .filter(candidate -> candidate.getFileFingerprint() == hash)
                .findFirst().orElse(null);
        boolean definiteMiss = isDefiniteMiss(result, hash);
        if (match != null || definiteMiss) {
            RemoteModCache.putCached("cf:fp:" + hash, RemoteModCache.TTL_PERMANENT, match, CurseAddon.LatestFile.class);
        }
        return match == null ? Optional.empty() : Optional.of(match.toVersion());
    }

    private static FingerprintMatchesResult matchFingerprintResponse(Collection<Long> hashes) throws IOException {
        Response<FingerprintMatchesResult> response = HttpRequest.POST(PREFIX + "/v1/fingerprints/432")
                .json(mapOf(pair("fingerprints", hashes)))
                .header("X-API-KEY", apiKey)
                .getJson(new TypeToken<Response<FingerprintMatchesResult>>() {
                }.getType());
        return response.getData();
    }

    private static boolean isDefiniteMiss(FingerprintMatchesResult result, long hash) {
        List<Long> exactFingerprints = result.getExactFingerprints();
        if (exactFingerprints != null) {
            return !exactFingerprints.contains(hash);
        }
        // 服务端未返回 exactFingerprints 时沿用旧逻辑：没有 exactMatches 即视为未命中
        return result.getExactMatches() == null || result.getExactMatches().isEmpty();
    }

    /**
     * 批量按指纹反查 CurseForge 文件，返回 指纹 → 文件 的映射，用于整合包导出时补全 projectID / fileID。
     */
    public static Map<Long, CurseAddon.LatestFile> matchFingerprints(Collection<Long> fingerprints) throws IOException {
        List<Long> hashes = new ArrayList<>();
        for (Long hash : fingerprints) {
            if (!isIgnoredFingerprint(hash)) {
                hashes.add(hash);
            }
        }
        if (hashes.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<Long, CurseAddon.LatestFile> result = new HashMap<>();
        List<FingerprintMatch> exactMatches = matchFingerprintResponse(hashes).getExactMatches();
        if (exactMatches != null) {
            for (FingerprintMatch match : exactMatches) {
                if (match.getFile() != null) {
                    result.put(match.getFile().getFileFingerprint(), match.getFile());
                }
            }
        }
        return result;
    }

    @Override
    public RemoteMod getModById(String id) throws IOException {
        Response<CurseAddon> response = HttpRequest.GET(PREFIX + "/v1/mods/" + id)
                .header("X-API-KEY", apiKey)
                .getJson(new TypeToken<Response<CurseAddon>>() {
                }.getType());
        return response.data.toMod();
    }

    @Override
    public RemoteMod.File getModFile(String modId, String fileId) throws IOException {
        Response<CurseAddon.LatestFile> response = HttpRequest.GET(String.format("%s/v1/mods/%s/files/%s", PREFIX, modId, fileId))
                .header("X-API-KEY", apiKey)
                .getJson(new TypeToken<Response<CurseAddon.LatestFile>>() {
                }.getType());
        return response.getData().toVersion().getFile();
    }

    @Override
    public Stream<RemoteMod.Version> getRemoteVersionsById(String id) throws IOException {
        Response<List<CurseAddon.LatestFile>> response = HttpRequest.GET(PREFIX + "/v1/mods/" + id + "/files",
                        pair("pageSize", "10000"))
                .header("X-API-KEY", apiKey)
                .getJson(new TypeToken<Response<List<CurseAddon.LatestFile>>>() {
                }.getType());
        return response.getData().stream().map(CurseAddon.LatestFile::toVersion);
    }

    public List<CurseAddon.Category> getCategoriesImpl() throws IOException {
        Response<List<CurseAddon.Category>> categories = HttpRequest.GET(PREFIX + "/v1/categories", pair("gameId", "432"))
                .header("X-API-KEY", apiKey)
                .getJson(new TypeToken<Response<List<CurseAddon.Category>>>() {
                }.getType());
        return reorganizeCategories(categories.getData(), section);
    }

    @Override
    public Stream<RemoteModRepository.Category> getCategories() throws IOException {
        return getCategoriesImpl().stream().map(CurseAddon.Category::toCategory);
    }

    private List<CurseAddon.Category> reorganizeCategories(List<CurseAddon.Category> categories, int rootId) {
        List<CurseAddon.Category> result = new ArrayList<>();

        Map<Integer, CurseAddon.Category> categoryMap = new HashMap<>();
        for (CurseAddon.Category category : categories) {
            categoryMap.put(category.getId(), category);
        }
        for (CurseAddon.Category category : categories) {
            if (category.getParentCategoryId() == rootId) {
                result.add(category);
            } else {
                CurseAddon.Category parentCategory = categoryMap.get(category.getParentCategoryId());
                if (parentCategory == null) {
                    // Category list is not correct, so we ignore this item.
                    continue;
                }
                parentCategory.getSubcategories().add(category);
            }
        }
        return result;
    }

    public static class Pagination {
        private final int index;
        private final int pageSize;
        private final int resultCount;
        private final int totalCount;

        public Pagination(int index, int pageSize, int resultCount, int totalCount) {
            this.index = index;
            this.pageSize = pageSize;
            this.resultCount = resultCount;
            this.totalCount = totalCount;
        }

        public int getIndex() {
            return index;
        }

        public int getPageSize() {
            return pageSize;
        }

        public int getResultCount() {
            return resultCount;
        }

        public int getTotalCount() {
            return totalCount;
        }
    }

    public static class Response<T> {
        private final T data;
        private final Pagination pagination;

        public Response(T data, Pagination pagination) {
            this.data = data;
            this.pagination = pagination;
        }

        public T getData() {
            return data;
        }

        public Pagination getPagination() {
            return pagination;
        }
    }

    /**
     * @see <a href="https://docs.curseforge.com/#tocS_FingerprintsMatchesResult">Schema</a>
     */
    private static class FingerprintMatchesResult {
        private final boolean isCacheBuilt;
        private final List<FingerprintMatch> exactMatches;
        private final List<Long> exactFingerprints;

        public FingerprintMatchesResult(boolean isCacheBuilt, List<FingerprintMatch> exactMatches, List<Long> exactFingerprints) {
            this.isCacheBuilt = isCacheBuilt;
            this.exactMatches = exactMatches;
            this.exactFingerprints = exactFingerprints;
        }

        public boolean isCacheBuilt() {
            return isCacheBuilt;
        }

        public List<FingerprintMatch> getExactMatches() {
            return exactMatches;
        }

        public List<Long> getExactFingerprints() {
            return exactFingerprints;
        }
    }

    /**
     * @see <a href="https://docs.curseforge.com/#tocS_FingerprintMatch">Schema</a>
     */
    private static class FingerprintMatch {
        private final int id;
        private final CurseAddon.LatestFile file;
        private final List<CurseAddon.LatestFile> latestFiles;

        public FingerprintMatch(int id, CurseAddon.LatestFile file, List<CurseAddon.LatestFile> latestFiles) {
            this.id = id;
            this.file = file;
            this.latestFiles = latestFiles;
        }

        public int getId() {
            return id;
        }

        public CurseAddon.LatestFile getFile() {
            return file;
        }

        public List<CurseAddon.LatestFile> getLatestFiles() {
            return latestFiles;
        }
    }
}
