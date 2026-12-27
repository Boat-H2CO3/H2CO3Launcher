package android.os;

import java.io.File;

public class Environment {
    public static File getExternalStorageDirectory() {
        return new File(System.getProperty("java.io.tmpdir"));
    }

    public static File getDataDirectory() {
        return new File(System.getProperty("java.io.tmpdir"));
    }
}
