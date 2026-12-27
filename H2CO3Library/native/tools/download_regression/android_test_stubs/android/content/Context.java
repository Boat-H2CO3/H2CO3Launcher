package android.content;

import android.content.pm.ApplicationInfo;
import java.io.File;

public class Context {
    public static final int MODE_PRIVATE = 0;

    public String getString(int resId) {
        return "1.2.1-test";
    }

    public File getCacheDir() {
        return new File(System.getProperty("java.io.tmpdir"), "h2co3-test-cache");
    }

    public File getFilesDir() {
        return new File(System.getProperty("java.io.tmpdir"), "h2co3-test-files");
    }

    public File getDir(String name, int mode) {
        return new File(getFilesDir(), name);
    }

    public ApplicationInfo getApplicationInfo() {
        ApplicationInfo info = new ApplicationInfo();
        info.nativeLibraryDir = System.getProperty("java.io.tmpdir");
        return info;
    }
}
