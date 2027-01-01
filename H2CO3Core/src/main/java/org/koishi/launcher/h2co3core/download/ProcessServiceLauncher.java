package org.koishi.launcher.h2co3core.download;

import android.content.Context;

/**
 * 核心层启动外部 JVM 进程（Forge/OptiFine 安装处理器）的抽象。
 * 实际实现由 native 层（ProcessService）注册。
 */
public final class ProcessServiceLauncher {

    public static final int PROCESS_SERVICE_PORT = 29118;

    public interface Starter {
        void start(Context context, String[] command, int javaVersion);
    }

    private static volatile Starter starter;

    private ProcessServiceLauncher() {
    }

    public static void setStarter(Starter starter) {
        ProcessServiceLauncher.starter = starter;
    }

    public static void start(Context context, String[] command, int javaVersion) {
        Starter current = starter;
        if (current == null) {
            throw new IllegalStateException("ProcessServiceLauncher starter is not registered");
        }
        current.start(context, command, javaVersion);
    }
}
