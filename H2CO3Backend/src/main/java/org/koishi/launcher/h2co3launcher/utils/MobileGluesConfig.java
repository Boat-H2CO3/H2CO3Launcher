package org.koishi.launcher.h2co3launcher.utils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.json.JSONException;
import org.json.JSONObject;

public final class MobileGluesConfig {

    private static final String DEFAULT_MULTIDRAW_ORDER =
            "native,multiindirect,multibasevertex,multiarrays,indirect,basevertex,unroll,compute";

    private MobileGluesConfig() {
    }

    public static void writeDefaults(File mgDir) {
        if (!mgDir.exists()) {
            mgDir.mkdirs();
        }
        File cfgFile = new File(mgDir, "config.json");
        JSONObject json = new JSONObject();
        if (cfgFile.isFile()) {
            try {
                String old = new String(Files.readAllBytes(cfgFile.toPath()), StandardCharsets.UTF_8);
                json = new JSONObject(old);
            } catch (Throwable ignored) {
                // Keep a hand-edited or partially corrupted file intact instead of overwriting it with defaults.
                return;
            }
        }
        File tmpFile = new File(mgDir, "config.json.tmp");
        try {
            putIfAbsent(json, "enableANGLE", 0);
            putIfAbsent(json, "enableNoError", 0);
            putIfAbsent(json, "multidrawOrder", DEFAULT_MULTIDRAW_ORDER);
            putIfAbsent(json, "angleDepthClearFixMode", 0);
            putIfAbsent(json, "customGLVersion", 0);
            putIfAbsent(json, "maxGlslCacheSize", 32);
            // Force-disable: MobileGlues forwards glGetQueryObjectiv to Mali's glGetQueryObjectivEXT, which SIGSEGVs on Mali-G77.
            json.put("enableExtTimerQuery", 0);
            putIfAbsent(json, "enableExtComputeShader", 0);
            putIfAbsent(json, "enableExtDirectStateAccess", 0);
            putIfAbsent(json, "fsr1Setting", 0);
            String out = json.toString();
            Files.write(tmpFile.toPath(), out.getBytes(StandardCharsets.UTF_8));
            Files.move(tmpFile.toPath(), cfgFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (JSONException | IOException ignored) {
            if (tmpFile.exists()) {
                tmpFile.delete();
            }
        }
    }

    private static void putIfAbsent(JSONObject json, String key, Object value) throws JSONException {
        if (!json.has(key)) {
            json.put(key, value);
        }
    }

    /** 整份落盘当前生效配置：启动器默认 + app 层传入的用户配置键值；enableExtTimerQuery 无条件禁用（Mali-G77 修复）。 */
    public static void write(File mgDir, java.util.Map<String, String> prefs) {
        if (!mgDir.exists()) {
            mgDir.mkdirs();
        }
        File cfgFile = new File(mgDir, "config.json");
        JSONObject json = new JSONObject();
        String oldCfg = null;
        if (cfgFile.isFile()) {
            try {
                oldCfg = new String(Files.readAllBytes(cfgFile.toPath()), StandardCharsets.UTF_8);
                json = new JSONObject(oldCfg);
            } catch (Throwable ignored) {
                // Keep a hand-edited or partially corrupted file intact instead of overwriting it.
                return;
            }
        }
        File tmpFile = new File(mgDir, "config.json.tmp");
        try {
            putIfAbsent(json, "enableANGLE", 0);
            putIfAbsent(json, "enableNoError", 0);
            putIfAbsent(json, "multidrawOrder", DEFAULT_MULTIDRAW_ORDER);
            putIfAbsent(json, "angleDepthClearFixMode", 0);
            putIfAbsent(json, "customGLVersion", 0);
            putIfAbsent(json, "maxGlslCacheSize", 32);
            putIfAbsent(json, "enableExtComputeShader", 0);
            putIfAbsent(json, "enableExtDirectStateAccess", 0);
            putIfAbsent(json, "fsr1Setting", 0);
            if (prefs != null) {
                for (java.util.Map.Entry<String, String> e : prefs.entrySet()) {
                    String value = e.getValue();
                    if (value == null || value.trim().isEmpty()) {
                        continue;
                    }
                    try {
                        json.put(e.getKey(), Integer.parseInt(value.trim()));
                    } catch (NumberFormatException nfe) {
                        json.put(e.getKey(), value.trim());
                    }
                }
            }
            // Force-disable: MobileGlues forwards glGetQueryObjectiv to Mali's glGetQueryObjectivEXT, which SIGSEGVs on Mali-G77.
            json.put("enableExtTimerQuery", 0);
            String out = json.toString();
            if (out.equals(oldCfg)) {
                return;
            }
            Files.write(tmpFile.toPath(), out.getBytes(StandardCharsets.UTF_8));
            Files.move(tmpFile.toPath(), cfgFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (JSONException | IOException ignored) {
            if (tmpFile.exists()) {
                tmpFile.delete();
            }
        }
    }
}
