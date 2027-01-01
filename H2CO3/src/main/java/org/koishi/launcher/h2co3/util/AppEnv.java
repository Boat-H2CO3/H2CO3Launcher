package org.koishi.launcher.h2co3.util;

import android.content.Context;
import android.graphics.drawable.Drawable;

import org.koishi.launcher.h2co3.upgrade.RemoteVersion;

/**
 * 应用壳（:H2CO3）向 :app-core 注入的宿主环境能力桥。
 * <p>
 * 资源文案/图标、屏幕尺寸、Toast、内置浏览器与更新弹窗等 UI 行为由 :H2CO3 在启动时提供实现，
 * 使 :app-core 不直接依赖应用的 {@code R} 类与 UI 类。
 */
public final class AppEnv {

    public interface Provider {
        boolean hasString(String key);

        String getString(String key, Object... args);

        Drawable getDrawable(String key);

        int getScreenWidth();

        int getScreenHeight();

        void showToast(String message);

        void openLink(String url);

        void showUpdateDialog(Context context, RemoteVersion version);
    }

    private static volatile Provider provider;

    private AppEnv() {
    }

    public static void setProvider(Provider provider) {
        AppEnv.provider = provider;
    }

    public static boolean hasString(String key) {
        Provider p = provider;
        return p != null && p.hasString(key);
    }

    public static String getString(String key, Object... args) {
        Provider p = provider;
        if (p != null) {
            return p.getString(key, args);
        }
        return args == null || args.length == 0 ? key : String.format(key, args);
    }

    public static Drawable getDrawable(String key) {
        Provider p = provider;
        return p == null ? null : p.getDrawable(key);
    }

    public static int getScreenWidth() {
        Provider p = provider;
        return p == null ? 0 : p.getScreenWidth();
    }

    public static int getScreenHeight() {
        Provider p = provider;
        return p == null ? 0 : p.getScreenHeight();
    }

    public static void showToast(String message) {
        Provider p = provider;
        if (p != null) {
            p.showToast(message);
        }
    }

    public static void openLink(String url) {
        Provider p = provider;
        if (p != null) {
            p.openLink(url);
        }
    }

    public static void showUpdateDialog(Context context, RemoteVersion version) {
        Provider p = provider;
        if (p != null) {
            p.showUpdateDialog(context, version);
        }
    }
}
