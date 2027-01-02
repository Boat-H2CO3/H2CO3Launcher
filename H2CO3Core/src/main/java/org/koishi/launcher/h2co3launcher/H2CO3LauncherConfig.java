package org.koishi.launcher.h2co3launcher;

import java.io.Serializable;
import java.util.List;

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

    private boolean useVkDriverSystem = false;
    private boolean bigCore = false;
    private boolean compatLwjgl = false;
    private InstalledModLoaders installedModLoaders = null;
    private RendererOverride rendererOverride = null;
    private boolean useVulkanShim = false;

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

    public boolean isUseVkDriverSystem() {
        return useVkDriverSystem;
    }

    public void setUseVkDriverSystem(boolean useVkDriverSystem) {
        this.useVkDriverSystem = useVkDriverSystem;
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

    public RendererOverride getRendererOverride() {
        return rendererOverride;
    }

    public void setRendererOverride(RendererOverride rendererOverride) {
        this.rendererOverride = rendererOverride;
    }

    public boolean isUseVulkanShim() {
        return useVulkanShim;
    }

    public void setUseVulkanShim(boolean useVulkanShim) {
        this.useVulkanShim = useVulkanShim;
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
        private final boolean installCleanroom;

        public InstalledModLoaders(boolean installForge, boolean installNeoForge, boolean installOptiFine, boolean installLiteLoader, boolean installFabric, boolean installQuilt) {
            this(installForge, installNeoForge, installOptiFine, installLiteLoader, installFabric, installQuilt, false);
        }

        public InstalledModLoaders(boolean installForge, boolean installNeoForge, boolean installOptiFine, boolean installLiteLoader, boolean installFabric, boolean installQuilt, boolean installCleanroom) {
            this.installForge = installForge;
            this.installNeoForge = installNeoForge;
            this.installOptiFine = installOptiFine;
            this.installLiteLoader = installLiteLoader;
            this.installFabric = installFabric;
            this.installQuilt = installQuilt;
            this.installCleanroom = installCleanroom;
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

        public boolean isInstallCleanroom() {
            return installCleanroom;
        }
    }

    public static final String RENDERER_ID_GL4ES = "f7e985d8-6d4c-f63c-d9f1-06074dab823a";
    public static final String RENDERER_ID_VIRGL = "417a7a93-d9b4-98b9-ec6e-1ea400259c1f";
    public static final String RENDERER_ID_VGPU = "0fb718e4-64e3-83d4-a974-8204ea1d9f9f";
    public static final String RENDERER_ID_ZINK = "18d93f17-ff53-a319-fa61-58709a77bf87";
    public static final String RENDERER_ID_FREEDRENO = "8d427e6c-9d22-2d19-db0c-3b9ac2c1543f";
    public static final String RENDERER_ID_NGGL4ES = "e7b90ed6-e518-4d4e-93dc-5c7133cd5b31";
    public static final String RENDERER_ID_MOBILEGLUES = "acaf8100-bbaf-4d68-b30d-38bf42fcd640";
    public static final String RENDERER_ID_SFPEW = "f3e4280b-db2e-42e2-95eb-671640b7b0eb";
    public static final String RENDERER_ID_GL4ESPLUS = "c9e3a5b7-4d28-4f6a-b8c3-0a1d7e9f2b45";

    /** 选定渲染器的纯数据镜像，由 app 层从 com.mio.data.Renderer 转换写入，backend 据此注入 env，避免反向依赖 app。 */
    public static class RendererOverride implements Serializable {
        private final String name;
        private final String glName;
        private final String eglName;
        private final String path;
        private final String pojavRendererId;
        private final String source;
        private final String id;
        private final List<String> pojavEnv;
        private final List<String> boatEnv;

        public RendererOverride(String name, String glName, String eglName, String path, String pojavRendererId, String source, String id, List<String> pojavEnv, List<String> boatEnv) {
            this.name = name;
            this.glName = glName;
            this.eglName = eglName;
            this.path = path;
            this.pojavRendererId = pojavRendererId;
            this.source = source;
            this.id = id;
            this.pojavEnv = pojavEnv;
            this.boatEnv = boatEnv;
        }

        public String getName() { return name; }
        public String getGlName() { return glName; }
        public String getEglName() { return eglName; }
        public String getPath() { return path; }
        public String getPojavRendererId() { return pojavRendererId; }
        public String getSource() { return source; }
        public String getId() { return id; }
        public List<String> getPojavEnv() { return pojavEnv; }
        public List<String> getBoatEnv() { return boatEnv; }

        public String getGLPath() {
            return path == null || path.isEmpty() ? glName : path + "/" + glName;
        }

        public String getEGLPath() {
            return path == null || path.isEmpty() ? eglName : path + "/" + eglName;
        }
    }

}
