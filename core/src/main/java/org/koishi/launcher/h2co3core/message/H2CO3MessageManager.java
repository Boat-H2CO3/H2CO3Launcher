package org.koishi.launcher.h2co3core.message;

import java.util.List;

/**
 * 核心层消息通知契约。UI 实现（RecyclerView/弹窗）位于上层模块，
 * 通过 H2CO3LauncherTools.setH2CO3MessageManager 注册。
 */
public interface H2CO3MessageManager {

    void addNotification(NotificationItem.Type type, String message);

    List<NotificationItem> getNotifications();

    record NotificationItem(Type type, String message) {
        public enum Type {
            DEBUG, ERROR, INFO, WARNING
        }
    }
}
