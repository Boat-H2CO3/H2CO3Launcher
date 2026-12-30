package org.koishi.launcher.h2co3launcher.utils;

import org.koishi.launcher.h2co3core.message.H2CO3MessageManager;
import org.koishi.launcher.h2co3core.message.MessageManagerHolder;
import org.koishi.launcher.h2co3core.util.LauncherPaths;

/**
 * 路径常量已下沉到 :core 的 {@link LauncherPaths}，本类继承保留同名静态字段/方法；
 * 消息管理器门面委托给 :core 的 {@link MessageManagerHolder}。
 */
public class H2CO3LauncherTools extends LauncherPaths {

    public static H2CO3MessageManager getH2CO3MessageManager() {
        return MessageManagerHolder.get();
    }

    public static void setH2CO3MessageManager(H2CO3MessageManager h2co3MessageManager) {
        MessageManagerHolder.set(h2co3MessageManager);
    }

    public static void showMessage(H2CO3MessageManager.NotificationItem.Type type, String message) {
        MessageManagerHolder.showMessage(type, message);
    }

}
