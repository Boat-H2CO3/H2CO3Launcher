package org.koishi.launcher.h2co3core.download;

import java.util.concurrent.CompletableFuture;

import org.koishi.launcher.h2co3core.task.Task;

/**
 * 将 FCL 新版按组件划分的 {@link ComponentVersionList} 适配为旧版 {@link VersionList}，
 * 供尚未迁移到新接口的调用方继续按旧 API 读取版本列表。
 */
final class LegacyVersionListAdapter extends VersionList<RemoteVersion> {

    private final ComponentVersionList<?> delegate;

    LegacyVersionListAdapter(ComponentVersionList<?> delegate) {
        this.delegate = delegate;
    }

    @Override
    public boolean hasType() {
        return delegate.hasType();
    }

    @Override
    public CompletableFuture<?> refreshAsync() {
        throw new UnsupportedOperationException("Legacy version list adapter does not support refreshing the whole list");
    }

    @Override
    public CompletableFuture<?> refreshAsync(String gameVersion) {
        CompletableFuture<Object> future = new CompletableFuture<>();
        Task<?> task = delegate.refreshAsync(gameVersion).whenComplete((Exception exception) -> {
            if (exception == null) {
                lock.writeLock().lock();
                try {
                    versions.clear();
                    for (Object version : delegate.getVersions(gameVersion)) {
                        versions.put(gameVersion, (RemoteVersion) version);
                    }
                } finally {
                    lock.writeLock().unlock();
                }
                future.complete(null);
            } else {
                future.completeExceptionally(exception);
            }
        });
        task.start();
        return future;
    }
}
