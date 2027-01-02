package org.koishi.launcher.h2co3core.download;

import java.net.URL;
import java.util.Arrays;
import java.util.List;

import org.koishi.launcher.h2co3core.game.GameComponentType;

/**
 * A download provider that combines the version lists of multiple candidates in order.
 * 保留旧配置入口：内部委托给 FCL 新版 {@link AutoDownloadProvider} 的多源合并实现。
 */
public final class BalancedDownloadProvider implements DownloadProvider {

    private final AutoDownloadProvider delegate;

    public BalancedDownloadProvider(DownloadProvider... candidates) {
        List<DownloadProvider> providers = Arrays.asList(candidates);
        this.delegate = new AutoDownloadProvider(providers, providers);
    }

    @Override
    public String getVersionListURL() {
        return delegate.getVersionListURL();
    }

    @Override
    public List<URL> getVersionListURLs() {
        return delegate.getVersionListURLs();
    }

    @Override
    public String getAssetBaseURL() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<URL> getAssetObjectCandidates(String assetObjectLocation) {
        return delegate.getAssetObjectCandidates(assetObjectLocation);
    }

    @Override
    public String injectURL(String baseURL) {
        return delegate.injectURL(baseURL);
    }

    @Override
    public List<URL> injectURLWithCandidates(String baseURL) {
        return delegate.injectURLWithCandidates(baseURL);
    }

    @Override
    public List<URL> injectURLsWithCandidates(List<String> urls) {
        return delegate.injectURLsWithCandidates(urls);
    }

    @Override
    public ComponentVersionList<?> getVersionList(GameComponentType componentType) {
        return delegate.getVersionList(componentType);
    }

    @Override
    public VersionList<?> getVersionListById(String id) {
        return delegate.getVersionListById(id);
    }

    @Override
    public int getConcurrency() {
        return delegate.getConcurrency();
    }
}
