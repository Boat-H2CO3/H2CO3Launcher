package org.koishi.launcher.h2co3library.component;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.koishi.launcher.h2co3.compose.message.H2ComposeMessageManager;
import org.koishi.launcher.h2co3.compose.message.H2MessageOverlayInstaller;
import org.koishi.launcher.h2co3core.message.H2CO3MessageManager;
import org.koishi.launcher.h2co3core.util.LauncherPaths;
import org.koishi.launcher.h2co3core.util.LocaleUtils;
import org.koishi.launcher.h2co3library.R;
import org.koishi.launcher.h2co3library.util.ThemeUtils;


public class BaseActivity extends AppCompatActivity {
    public H2CO3MessageManager h2co3MessageManager;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Build.VERSION.SDK_INT >= 31
                ? R.style.Theme_H2CO3_DynamicColors : R.style.Theme_H2CO3);
        super.onCreate(savedInstanceState);
        boolean hasStoragePermission;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            hasStoragePermission = Environment.isExternalStorageManager();
        } else {
            hasStoragePermission = ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                    && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        if (hasStoragePermission) {
            LauncherPaths.loadPaths(this);
        }
        ThemeUtils.applyFullscreen(getWindow(), true);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleUtils.setLanguage(base));
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        LocaleUtils.setLanguage(this);
    }

    @Override
    protected void onPostResume() {
        super.onPostResume();
    }

    /**
     * Installs the Compose bottom-end message notification overlay.
     * Kept with its legacy method name so existing subclasses need no changes.
     */
    protected void showMessageListView() {
        H2ComposeMessageManager manager = H2MessageOverlayInstaller.INSTANCE.install(this);
        h2co3MessageManager = manager;
    }
}