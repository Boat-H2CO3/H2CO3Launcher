/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2020  huangyuhui <huanghongxun2008@126.com> and contributors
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
package org.koishi.launcher.h2co3core.download;

import java.net.URL;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.koishi.launcher.h2co3core.game.GameComponentType;
import org.koishi.launcher.h2co3core.util.io.NetworkUtils;

/**
 * The service provider that provides Minecraft online file downloads.
 */
public interface DownloadProvider {

    /**
     * 旧版接口：主版本列表地址。未重写时取 {@link #getVersionListURLs()} 的第一个候选。
     */
    default String getVersionListURL() {
        List<URL> urls = getVersionListURLs();
        if (urls.isEmpty()) {
            throw new IllegalStateException("No version list URL");
        }
        return urls.get(0).toString();
    }

    /**
     * FCL 新版接口：候选版本列表地址。尚未迁移到新接口的下载源默认由 {@link #getVersionListURL()} 包装。
     */
    default List<URL> getVersionListURLs() {
        return Collections.singletonList(NetworkUtils.toURL(getVersionListURL()));
    }

    /**
     * 旧版接口：资源基础地址。FCL 新版接口以 {@link #getAssetObjectCandidates(String)} 取代。
     */
    default String getAssetBaseURL() {
        throw new UnsupportedOperationException("Download provider " + getClass().getName() + " has no asset base URL");
    }

    default List<URL> getAssetObjectCandidates(String assetObjectLocation) {
        return Collections.singletonList(NetworkUtils.toURL(getAssetBaseURL() + assetObjectLocation));
    }

    /**
     * Inject into original URL provided by Mojang and Forge.
     *
     * Since there are many provided URLs that are written in JSONs and are unmodifiable,
     * this method provides a way to change them.
     *
     * @param baseURL original URL provided by Mojang and Forge.
     * @return the URL that is equivalent to [baseURL], but belongs to your own service provider.
     */
    String injectURL(String baseURL);

    /**
     * Inject into original URL provided by Mojang and Forge.
     *
     * Since there are many provided URLs that are written in JSONs and are unmodifiable,
     * this method provides a way to change them.
     *
     * @param baseURL original URL provided by Mojang and Forge.
     * @return the URL that is equivalent to [baseURL], but belongs to your own service provider.
     */
    default List<URL> injectURLWithCandidates(String baseURL) {
        return Collections.singletonList(NetworkUtils.toURL(injectURL(baseURL)));
    }

    default List<URL> injectURLsWithCandidates(List<String> urls) {
        return urls.stream().flatMap(url -> injectURLWithCandidates(url).stream()).collect(Collectors.toList());
    }

    /**
     * the specific version list that this download provider provides. i.e. "fabric", "forge", "liteloader", "game", "optifine"
     *
     * @param id the id of specific version list that this download provider provides. i.e. "fabric", "forge", "liteloader", "game", "optifine"
     * @return the version list
     * @throws IllegalArgumentException if the version list does not exist
     */
    /**
     * 旧版接口：按 patch id 获取版本列表。未重写时把 FCL 新版 {@link ComponentVersionList} 包装为旧版 {@link VersionList}。
     */
    default VersionList<?> getVersionListById(String id) {
        GameComponentType componentType = GameComponentType.fromPatchId(id);
        if (componentType == null) {
            throw new IllegalArgumentException("Unrecognized component type: " + id);
        }
        return new LegacyVersionListAdapter(getVersionList(componentType));
    }

    /**
     * FCL 新版接口：按组件类型获取版本列表。尚未迁移到新组件版本列表的下载源默认不支持。
     */
    default ComponentVersionList<?> getVersionList(GameComponentType componentType) {
        throw new UnsupportedOperationException("Download provider " + getClass().getName()
                + " does not support component version list yet: " + componentType);
    }

    /**
     * The maximum download concurrency that this download provider supports.
     * @return the maximum download concurrency.
     */
    int getConcurrency();
}
