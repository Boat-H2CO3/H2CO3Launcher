package org.koishi.launcher.h2co3launcher.plugins;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

public class FFmpegPlugin {
    public static boolean isAvailable = false;
    public static String libraryPath;
    public static void discover(Context context) {
        isAvailable = false;
        libraryPath = null;
        PackageManager manager = context.getPackageManager();
        try {
            PackageInfo ffmpegPluginInfo = manager.getPackageInfo("net.kdt.pojavlaunch.ffmpeg", PackageManager.GET_SHARED_LIBRARY_FILES);
            if (ffmpegPluginInfo.applicationInfo == null || ffmpegPluginInfo.applicationInfo.nativeLibraryDir == null) {
                return;
            }
            libraryPath = ffmpegPluginInfo.applicationInfo.nativeLibraryDir;
            isAvailable = true;
        } catch (Exception e) {
            Log.d("FFmpegPlugin", "FFmpeg plugin not available: " + e.getMessage());
        }
    }
}
