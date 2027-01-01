package org.koishi.launcher.h2co3core.message;

/**
 * 消息管理器的全局注册点：核心层与 UI 层通过本类解耦，
 * 避免 UI 或 native 层相互引用。
 */
public final class MessageManagerHolder {

    private static H2CO3MessageManager messageManager;

    private MessageManagerHolder() {
    }

    public static H2CO3MessageManager get() {
        return messageManager;
    }

    public static void set(H2CO3MessageManager manager) {
        messageManager = manager;
    }

    public static void showMessage(H2CO3MessageManager.NotificationItem.Type type, String message) {
        messageManager.addNotification(type, message);
    }
}
