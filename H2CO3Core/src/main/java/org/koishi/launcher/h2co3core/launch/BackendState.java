package org.koishi.launcher.h2co3core.launch;

/**
 * 核心层查询启动后端状态的钩子。
 * 具体状态由 native 层（H2CO3LauncherBridge.BACKEND_IS_H2CO3）持有，
 * 其静态初始化时注册到这里，核心层无需反向依赖 native 模块。
 */
public final class BackendState {

    public interface Provider {
        boolean isH2CO3Backend();
    }

    private static volatile Provider provider = () -> false;

    private BackendState() {
    }

    public static void setProvider(Provider provider) {
        BackendState.provider = provider == null ? () -> false : provider;
    }

    public static boolean isH2CO3Backend() {
        return provider.isH2CO3Backend();
    }
}
