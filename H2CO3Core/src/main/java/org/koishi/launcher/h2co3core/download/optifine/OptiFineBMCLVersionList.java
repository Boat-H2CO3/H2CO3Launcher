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
package org.koishi.launcher.h2co3core.download.optifine;

import com.google.gson.annotations.SerializedName;
import org.koishi.launcher.h2co3core.download.ComponentVersionList;
import org.koishi.launcher.h2co3core.task.GetTask;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.util.StringUtils;
import org.koishi.launcher.h2co3core.util.io.NetworkUtils;
import org.koishi.launcher.h2co3core.util.versioning.VersionNumber;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.koishi.launcher.h2co3core.util.gson.JsonUtils.listTypeOf;

public final class OptiFineBMCLVersionList extends ComponentVersionList<OptiFineRemoteVersion> {
    private final String apiRoot;

    /**
     * @param apiRoot API Root of BMCLAPI implementations
     */
    public OptiFineBMCLVersionList(String apiRoot) {
        this.apiRoot = apiRoot;
    }

    @Override
    public boolean hasType() {
        return true;
    }

    @Override
    public Task<?> refreshAsync() {
        return new GetTask(NetworkUtils.toURL(apiRoot + "/optifine/versionlist"))
                .thenGetJsonAsync(listTypeOf(OptiFineVersion.class))
                .thenAcceptAsync(root -> {
                    lock.writeLock().lock();

                    try {
                        versions.clear();
                        Set<String> duplicates = new HashSet<>();
                        for (OptiFineVersion element : root) {
                            String version = element.type + "_" + element.patch;
                            String mirror = apiRoot + "/optifine/" + element.gameVersion + "/" + element.type + "/" + element.patch;
                            if (!duplicates.add(mirror))
                                continue;

                            boolean isPre = element.patch != null && (element.patch.startsWith("pre") || element.patch.startsWith("alpha"));

                            if (StringUtils.isBlank(element.gameVersion))
                                continue;

                            String gameVersion = VersionNumber.normalize(element.gameVersion);
                            versions.put(gameVersion, new OptiFineRemoteVersion(gameVersion, version, Collections.singletonList(mirror), isPre));
                        }
                    } finally {
                        lock.writeLock().unlock();
                    }
                });
    }

    private static final class OptiFineVersion {
        @SerializedName("type")
        private final String type;

        @SerializedName("patch")
        private final String patch;

        @SerializedName("mcversion")
        private final String gameVersion;

        public OptiFineVersion() {
            this(null, null, null);
        }

        public OptiFineVersion(String type, String patch, String gameVersion) {
            this.type = type;
            this.patch = patch;
            this.gameVersion = gameVersion;
        }
    }
}
