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

        /**
         * 带会话 ID 的启动：退出码与启动标记文件名以会话 ID 结尾，
         * 供 InstallerProcessRunner 在取消后重试等并发场景下隔离新旧运行。
         * 默认退化为无会话启动，兼容旧实现。
         */
        default void startWithSession(Context context, String[] command, int javaVersion, String session) {
            start(context, command, javaVersion);
        }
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

    public static void startWithSession(Context context, String[] command, int javaVersion, String session) {
        Starter current = starter;
        if (current == null) {
            throw new IllegalStateException("ProcessServiceLauncher starter is not registered");
        }
        current.startWithSession(context, command, javaVersion, session);
    }
}
