package org.koishi.launcher.h2co3.setting;

/**
 * 控制器升级/不兼容提示弹窗的回调桥，由 :H2CO3 注入具体 UI 实现。
 */
public final class ControllerDialogs {

    public interface Handler {
        void showUpgradeDialog(String name, String controllerId);

        void showIncompatibleDialog(String name);
    }

    private static volatile Handler handler;

    private ControllerDialogs() {
    }

    public static void setHandler(Handler handler) {
        ControllerDialogs.handler = handler;
    }

    public static void showUpgradeDialog(String name, String controllerId) {
        Handler h = handler;
        if (h != null) {
            h.showUpgradeDialog(name, controllerId);
        }
    }

    public static void showIncompatibleDialog(String name) {
        Handler h = handler;
        if (h != null) {
            h.showIncompatibleDialog(name);
        }
    }
}
