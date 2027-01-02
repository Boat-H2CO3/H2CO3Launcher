package org.koishi.launcher.h2co3;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.StrictMode;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.koishi.launcher.h2co3.compose.dialog.H2CO3DialogCenter;
import org.koishi.launcher.h2co3.setting.ControllerDialogs;
import org.koishi.launcher.h2co3.ui.controller.ControllerDialogsHandler;
import org.koishi.launcher.h2co3.util.AndroidAppEnv;
import org.koishi.launcher.h2co3.util.AppEnv;
import org.koishi.launcher.h2co3launcher.ProcessService;

import java.lang.ref.WeakReference;

public class H2CO3LauncherApplication extends Application implements Application.ActivityLifecycleCallbacks {
    private static WeakReference<Activity> currentActivity;
    private static volatile Context appContext;

    public static Activity getCurrentActivity() {
        return currentActivity != null ? currentActivity.get() : null;
    }

    public static Context getAppContext() {
        if (appContext != null) {
            return appContext;
        }
        Activity activity = getCurrentActivity();
        return activity != null ? activity.getApplicationContext() : null;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // 在 ContentProvider/Application.onCreate 之前注入 :app-core 所需的应用层能力实现
        AppEnv.setProvider(new AndroidAppEnv(this));
        ControllerDialogs.setHandler(new ControllerDialogsHandler());
    }

    @Override
    public void onCreate() {
        super.onCreate();
        appContext = getApplicationContext();
        ProcessService.registerStarter();
        this.registerActivityLifecycleCallbacks(this);
        H2CO3DialogCenter.INSTANCE.registerActivityLifecycleTracking(this);
        enableStrictMode();
    }

    private void enableStrictMode() {
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build());

        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build());
    }

    @Override
    public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
        updateCurrentActivity(activity);
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        updateCurrentActivity(activity);
    }

    @Override
    public void onActivityResumed(@NonNull Activity activity) {
        // No-op
    }

    @Override
    public void onActivityPaused(@NonNull Activity activity) {
        // No-op
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        // No-op
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {
        // No-op
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity activity) {
        if (currentActivity != null && currentActivity.get() == activity) {
            currentActivity.clear();
        }
    }

    private void updateCurrentActivity(Activity activity) {
        currentActivity = new WeakReference<>(activity);
    }
}
