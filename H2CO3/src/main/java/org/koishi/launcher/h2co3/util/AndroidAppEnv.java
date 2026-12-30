package org.koishi.launcher.h2co3.util;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.widget.Toast;

import org.koishi.launcher.h2co3.H2CO3LauncherApplication;
import org.koishi.launcher.h2co3.activity.WebActivity;
import org.koishi.launcher.h2co3.upgrade.RemoteVersion;
import org.koishi.launcher.h2co3.upgrade.UpdateDialog;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * {@link AppEnv} 的应用层实现：按资源名解析合并后的应用资源，
 * 并复用原有的 AndroidUtils / UpdateDialog 行为。
 */
public final class AndroidAppEnv implements AppEnv.Provider {

    private final Context context;
    private final Map<String, Integer> stringIds = new ConcurrentHashMap<>();

    public AndroidAppEnv(Context context) {
        this.context = context;
    }

    private int resolveStringId(String key) {
        Integer cached = stringIds.get(key);
        if (cached != null) {
            return cached;
        }
        int resId = context.getResources().getIdentifier(key, "string", context.getPackageName());
        stringIds.put(key, resId);
        return resId;
    }

    @Override
    public boolean hasString(String key) {
        return resolveStringId(key) != 0;
    }

    @Override
    public String getString(String key, Object... args) {
        int resId = resolveStringId(key);
        if (resId == 0) {
            return args == null || args.length == 0 ? key : String.format(key, args);
        }
        if (args == null || args.length == 0) {
            return context.getString(resId);
        }
        return context.getString(resId, args);
    }

    @Override
    public Drawable getDrawable(String key) {
        int resId = context.getResources().getIdentifier(key, "drawable", context.getPackageName());
        return resId == 0 ? null : context.getDrawable(resId);
    }

    @Override
    public int getScreenWidth() {
        Activity activity = H2CO3LauncherApplication.getCurrentActivity();
        if (activity != null) {
            return AndroidUtils.getScreenWidth(activity);
        }
        return context.getResources().getDisplayMetrics().widthPixels;
    }

    @Override
    public int getScreenHeight() {
        Activity activity = H2CO3LauncherApplication.getCurrentActivity();
        if (activity != null) {
            return AndroidUtils.getScreenHeight(activity);
        }
        return context.getResources().getDisplayMetrics().heightPixels;
    }

    @Override
    public void showToast(String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void openLink(String url) {
        Activity activity = H2CO3LauncherApplication.getCurrentActivity();
        if (activity != null) {
            AndroidUtils.openLinkWithBuiltinWebView(activity, url);
        } else {
            Intent intent = new Intent(context, WebActivity.class);
            intent.putExtra("url", url);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        }
    }

    @Override
    public void showUpdateDialog(Context dialogContext, RemoteVersion version) {
        new UpdateDialog(dialogContext, version).show();
    }
}
