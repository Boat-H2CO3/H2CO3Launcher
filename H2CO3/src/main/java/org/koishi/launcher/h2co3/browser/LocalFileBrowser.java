package org.koishi.launcher.h2co3.browser;

import java.io.File;

import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;

import android.app.Activity;

/** Routes local file links from the game to the built-in Compose file browser. */
public final class LocalFileBrowser {

    private LocalFileBrowser() {
    }

    public static void register() {
        H2CO3LauncherBridge.setLocalFileOpener(LocalFileBrowser::open);
    }

    private static boolean open(Activity activity, String path) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed() || path == null) {
            return false;
        }
        File target = new File(path);
        File startDir = target.isDirectory() ? target : target.getParentFile();
        if (startDir == null || !startDir.isDirectory()) {
            return false;
        }
        FileBrowser browser = new FileBrowser.Builder(activity)
                .setInitDir(startDir.getAbsolutePath())
                .create();
        browser.browse(activity, null, null);
        return true;
    }
}
