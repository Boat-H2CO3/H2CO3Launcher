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

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Objects;

import org.koishi.launcher.h2co3core.game.GameComponentType;
import org.koishi.launcher.h2co3core.game.Version;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.util.versioning.VersionNumber;

/**
 * The remote version.
 */
public abstract class ComponentRemoteVersion extends RemoteVersion {

    private final GameComponentType componentType;

    /**
     * Constructor.
     *
     * @param gameVersion the Minecraft version that this remote version suits.
     * @param selfVersion the version string of the remote version.
     * @param urls        the installer or universal jar original URL.
     */
    public ComponentRemoteVersion(GameComponentType componentType, String gameVersion, String selfVersion, Instant releaseDate, List<String> urls) {
        this(componentType, gameVersion, selfVersion, releaseDate, Type.UNCATEGORIZED, urls);
    }

    /**
     * Constructor.
     *
     * @param gameVersion the Minecraft version that this remote version suits.
     * @param selfVersion the version string of the remote version.
     * @param urls        the installer or universal jar URL.
     */
    public ComponentRemoteVersion(GameComponentType componentType, String gameVersion, String selfVersion, Instant releaseDate, Type type, List<String> urls) {
        super(Objects.requireNonNull(componentType).getPatchId(), gameVersion, selfVersion, releaseDate, type, urls);
        this.componentType = componentType;
    }

    public GameComponentType getComponentType() {
        return componentType;
    }

    public String getGameVersion() {
        return super.getGameVersion();
    }

    public String getSelfVersion() {
        return super.getSelfVersion();
    }

    public String getFullVersion() {
        return getSelfVersion();
    }

    public Instant getReleaseDate() {
        return super.getReleaseDate();
    }

    public List<String> getUrls() {
        return super.getUrls();
    }

    public Task<Version> getInstallTask(DefaultDependencyManager dependencyManager, Version baseVersion) {
        throw new UnsupportedOperationException(this + " cannot be installed yet");
    }

    @Override
    public int compareTo(RemoteVersion o) {
        // newer versions are smaller than older versions
        return VERSION_NUMBER_CACHE.computeIfAbsent(o.getSelfVersion(), VersionNumber::asVersion)
                .compareTo(VERSION_NUMBER_CACHE.computeIfAbsent(getSelfVersion(), VersionNumber::asVersion));
    }

    /**
     * 缓存已解析的 {@link VersionNumber}，避免 TreeSet 大量插入（如 Fabric/Quilt 的
     * 游戏版本 × 加载器版本笛卡尔积，可达数万条）时对同一版本串反复执行开销较大的
     * Maven 版本解析。
     */
    private static final ConcurrentHashMap<String, VersionNumber> VERSION_NUMBER_CACHE = new ConcurrentHashMap<>();
}
