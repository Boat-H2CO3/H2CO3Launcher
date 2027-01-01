package org.koishi.launcher.h2co3launcher;

import java.io.Serializable;

import android.content.Context;
import androidx.annotation.NonNull;

public class H2CO3LauncherConfig implements Serializable {
    private static final long serialVersionUID = 121751569L;

    private final Context context;
    private final String logDir;
    private final String javaPath;
    private final String workingDir;
    private final Renderer renderer;
    private final String[] args;

    private boolean useVKDriverSystem = false;
    private boolean bigCore = false;
    private boolean compatLwjgl = false;
    private InstalledModLoaders installedModLoaders = null;

    public H2CO3LauncherConfig(Context context, String logDir, String javaPath, String workingDir, Renderer renderer, String[] args) {
        this.context = context;
        this.logDir = logDir;
        this.javaPath = javaPath;
        this.workingDir = workingDir;
        this.renderer = renderer;
        this.args = args;
    }

    public Context getContext() {
        return context;
    }

    public String getLogDir() {
        return logDir;
    }

    public String getJavaPath() {
        return javaPath;
    }

    public String getWorkingDir() {
        return workingDir;
    }

    public Renderer getRenderer() {
        return renderer;
    }

    public String[] getArgs() {
        return args;
    }

    public boolean isUseVKDriverSystem() {
        return useVKDriverSystem;
    }

    public void setUseVKDriverSystem(boolean useVKDriverSystem) {
        this.useVKDriverSystem = useVKDriverSystem;
    }

    public boolean isBigCore() {
        return bigCore;
    }

    public void setBigCore(boolean bigCore) {
        this.bigCore = bigCore;
    }

    public boolean isCompatLwjgl() {
        return compatLwjgl;
    }

    public void setCompatLwjgl(boolean compatLwjgl) {
        this.compatLwjgl = compatLwjgl;
    }

    public InstalledModLoaders getInstalledModLoaders() {
        return installedModLoaders;
    }

    public void setInstalledModLoaders(InstalledModLoaders installedModLoaders) {
        this.installedModLoaders = installedModLoaders;
    }

    public enum Renderer implements Serializable {
        RENDERER_GL4ES("Holy-GL4ES:libgl4es_114.so:libEGL.so"),
        RENDERER_VIRGL("VirGLRenderer:libOSMesa_81.so:libEGL.so"),
        RENDERER_VGPU("VGPU:libvgpu.so:libEGL.so"),
        RENDERER_ZINK("Zink:libOSMesa_8.so:libEGL.so"),
        RENDERER_FREEDRENO("Freedreno:libOSMesa_8.so:libEGL.so"),
        RENDERER_GL4ESPLUS("GL4ES+:libgl4es_plus.so:libEGL.so"),
        RENDERER_CUSTOM("Custom:libCustom.so:libEGL.so"),
        RENDERER_MOBILEGLUES("MobileGlues:libmobileglues.so:libmobileglues.so");

        private final String glInfo;
        private String glVersion;

        Renderer(String glInfo) {
            this.glInfo = glInfo;
        }

        public String getGlLibName() {
            return glInfo.split(":")[1];
        }

        public String getEglLibName() {
            return glInfo.split(":")[2];
        }

        public String getGlInfo() {
            return glInfo;
        }

        public String getGlVersion() {
            return glVersion;
        }

        public void setGlVersion(String glVersion) {
            this.glVersion = glVersion;
        }

        @NonNull
        @Override
        public String toString() {
            return glInfo.split(":")[0];
        }
    }

    public static class InstalledModLoaders {
        private final boolean installForge;
        private final boolean installNeoForge;
        private final boolean installOptiFine;
        private final boolean installLiteLoader;
        private final boolean installFabric;
        private final boolean installQuilt;

        public InstalledModLoaders(boolean installForge, boolean installNeoForge, boolean installOptiFine, boolean installLiteLoader, boolean installFabric, boolean installQuilt) {
            this.installForge = installForge;
            this.installNeoForge = installNeoForge;
            this.installOptiFine = installOptiFine;
            this.installLiteLoader = installLiteLoader;
            this.installFabric = installFabric;
            this.installQuilt = installQuilt;
        }

        public boolean isInstallForge() {
            return installForge;
        }

        public boolean isInstallNeoForge() {
            return installNeoForge;
        }

        public boolean isInstallOptiFine() {
            return installOptiFine;
        }

        public boolean isInstallLiteLoader() {
            return installLiteLoader;
        }

        public boolean isInstallFabric() {
            return installFabric;
        }

        public boolean isInstallQuilt() {
            return installQuilt;
        }
    }

}
