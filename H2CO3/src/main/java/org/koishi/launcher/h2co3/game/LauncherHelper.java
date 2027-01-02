/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2020  huangyuhui <huanghongxun2008@126.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.koishi.launcher.h2co3.game;


import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.logging.Level;
import java.util.Objects;
import java.util.Optional;

import org.koishi.launcher.h2co3.activity.JVMActivity;
import org.koishi.launcher.h2co3.control.MenuType;
import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.setting.MenuSetting;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.setting.Profiles;
import org.koishi.launcher.h2co3.setting.VersionSetting;
import org.koishi.launcher.h2co3.ui.account.SkipLoginDialog;
import org.koishi.launcher.h2co3.ui.account.TipReLoginDialog;
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.util.JnaNatives;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.auth.Account;
import org.koishi.launcher.h2co3core.auth.AuthenticationException;
import org.koishi.launcher.h2co3core.auth.AuthInfo;
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorDownloadException;
import org.koishi.launcher.h2co3core.auth.CharacterDeletedException;
import org.koishi.launcher.h2co3core.auth.CredentialExpiredException;
import org.koishi.launcher.h2co3core.download.DefaultDependencyManager;
import org.koishi.launcher.h2co3core.download.game.GameAssetIndexDownloadTask;
import org.koishi.launcher.h2co3core.download.game.GameVerificationFixTask;
import org.koishi.launcher.h2co3core.download.game.LibraryDownloadException;
import org.koishi.launcher.h2co3core.download.MaintainTask;
import org.koishi.launcher.h2co3core.game.JavaVersion;
import org.koishi.launcher.h2co3core.game.LaunchOptions;
import org.koishi.launcher.h2co3core.game.Library;
import org.koishi.launcher.h2co3core.game.Version;
import org.koishi.launcher.h2co3core.mod.LocalModFile;
import org.koishi.launcher.h2co3core.mod.ModpackCompletionException;
import org.koishi.launcher.h2co3core.mod.ModpackConfiguration;
import org.koishi.launcher.h2co3core.mod.ModpackProvider;
import org.koishi.launcher.h2co3core.task.DownloadException;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3core.task.TaskListener;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3core.util.io.ResponseCodeException;
import org.koishi.launcher.h2co3core.util.java.JavaManager;
import org.koishi.launcher.h2co3core.util.Lang;
import org.koishi.launcher.h2co3core.util.LibFilter;
import org.koishi.launcher.h2co3core.util.Logging;
import org.koishi.launcher.h2co3core.util.StringUtils;
import org.koishi.launcher.h2co3launcher.bridge.H2CO3LauncherBridge;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;
import org.lwjgl.glfw.CallbackBridge;

import com.google.gson.GsonBuilder;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import static org.koishi.launcher.h2co3.util.AndroidUtils.getLocalizedText;
import static org.koishi.launcher.h2co3.util.AndroidUtils.hasStringId;
import static org.koishi.launcher.h2co3core.util.Logging.LOG;

public final class LauncherHelper {

    private final Context context;
    private final Profile profile;
    private final Account account;
    private final String selectedVersion;
    private final VersionSetting setting;
    private final TaskDialog launchingStepsPane;

    public LauncherHelper(Context context, Profile profile, Account account, String selectedVersion) {
        this.context = Objects.requireNonNull(context);
        this.profile = Objects.requireNonNull(profile);
        this.account = Objects.requireNonNull(account);
        this.selectedVersion = Objects.requireNonNull(selectedVersion);
        this.setting = profile.getVersionSetting(selectedVersion);
        this.launchingStepsPane = new TaskDialog(context, new TaskCancellationAction(TaskDialog::dismissDialog));
        this.launchingStepsPane.setTitle(context.getString(R.string.version_launch));
    }

    private static Task<JavaVersion> checkGameState(Context context, VersionSetting setting, Version version) {
        Task<JavaVersion> task = Task.composeAsync(() -> Task.supplyAsync(Schedulers.androidUIThread(), () -> {
            if (setting.getJava().equals("Auto")) {
                return JavaManager.getSuitableJavaVersion(version);
            } else {
                return JavaManager.getJavaFromVersionName(setting.getJava());
            }
        }));
        if (setting.isNotCheckJVM()) {
            return task.withStage("launch.state.java");
        }

        return task.thenComposeAsync(javaVersion -> Task.allOf(Task.completed(javaVersion), Task.supplyAsync(() -> JavaVersion.getSuitableJavaVersion(version))))
                .thenComposeAsync(Schedulers.androidUIThread(), javaVersions -> {
                    JavaVersion javaVersion = (JavaVersion) javaVersions.get(0);
                    JavaVersion suggestedJavaVersion = (JavaVersion) javaVersions.get(1);
                    if (setting.getJava().equals("Auto") || javaVersion.getVersion() == suggestedJavaVersion.getVersion()) {
                        return Task.completed(setting.getJava().equals("Auto") ? suggestedJavaVersion : javaVersion);
                    }

                    CompletableFuture<JavaVersion> future = new CompletableFuture<>();
                    ComposeAlertDialog.showRunnable(
                            context,
                            context.getString(R.string.launch_error_java),
                            null,
                            context.getString(R.string.launch_error_java_auto),
                            context.getString(R.string.launch_error_java_continue),
                            false,
                            () -> {
                                setting.setJava(JavaVersion.JAVA_AUTO.getName());
                                future.complete(suggestedJavaVersion);
                            },
                            () -> future.complete(javaVersion)
                    );
                    return Task.fromCompletableFuture(future);
                }).withStage("launch.state.java");
    }

    private static Task<AuthInfo> logIn(Context context, Account account) {
        return Task.composeAsync(() -> {
            try {
                return Task.completed(account.logIn());
            } catch (CredentialExpiredException e) {
                LOG.log(Level.INFO, "Credential has expired", e);

                CompletableFuture<Task<AuthInfo>> future = new CompletableFuture<>();
                Schedulers.androidUIThread().execute(() -> {
                    TipReLoginDialog dialog = new TipReLoginDialog(context, account, future);
                    dialog.show();
                });
                return Task.fromCompletableFuture(future).thenComposeAsync(task -> task);
            } catch (AuthenticationException e) {
                LOG.log(Level.WARNING, "Authentication failed, try skipping refresh", e);

                CompletableFuture<Task<AuthInfo>> future = new CompletableFuture<>();
                Schedulers.androidUIThread().execute(() -> {
                    SkipLoginDialog dialog = new SkipLoginDialog(context, account, future, () -> logIn(context, account));
                    dialog.show();
                });
                return Task.fromCompletableFuture(future).thenComposeAsync(task -> task);
            }
        });
    }

    public void launch() {
        H2CO3LauncherBridge.initBackend();
        LOG.info("Launching game version: " + selectedVersion);

        launchingStepsPane.createDialog();
        launch0();
    }

    private void launch0() {
        H2CO3LauncherGameRepository repository = profile.getRepository();
        DefaultDependencyManager dependencyManager = profile.getDependency();
        AtomicReference<Version> version = new AtomicReference<>(MaintainTask.maintain(repository, repository.getResolvedVersion(selectedVersion)));
        Lwjgl3ifyPatcher.patchIfNeeded(repository, selectedVersion, null, version);
        Optional<String> gameVersion = repository.getGameVersion(version.get());
        boolean integrityCheck = repository.unmarkVersionLaunchedAbnormally(selectedVersion);
        List<String> javaAgents = new ArrayList<>(0);

        AtomicReference<JavaVersion> javaVersionRef = new AtomicReference<>();

        TaskExecutor executor = checkGameState(context, setting, version.get())
                .thenComposeAsync(javaVersion -> {
                    javaVersionRef.set(Objects.requireNonNull(javaVersion));
                    version.set(LibFilter.filter(version.get()));
                    if (setting.isNotCheckGame())
                        return null;
                    return Task.allOf(
                            dependencyManager.checkGameCompletionAsync(version.get(), integrityCheck),
                            Task.composeAsync(() -> {
                                try {
                                    ModpackConfiguration<?> configuration = ModpackHelper.readModpackConfiguration(repository.getModpackConfiguration(selectedVersion));
                                    ModpackProvider provider = ModpackHelper.getProviderByType(configuration.getType());
                                    if (provider == null) return null;
                                    else
                                        return provider.createCompletionTask(dependencyManager, selectedVersion);
                                } catch (IOException e) {
                                    return null;
                                }
                            }),
                            Task.composeAsync(() -> null)
                    );
                }).withStage("launch.state.dependencies")
                .thenComposeAsync(() -> {
                    try (InputStream input = LauncherHelper.class.getResourceAsStream("/assets/game/MioLibPatcher.jar")) {
                        Files.copy(input, new File(H2CO3LauncherTools.LIB_FIXER_PATH).toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException e) {
                        Logging.LOG.log(Level.WARNING, "Unable to unpack MioLibPatcher.jar", e);
                    }
                    return null;
                })
                .thenComposeAsync(() -> {
                    try (InputStream input = LauncherHelper.class.getResourceAsStream("/assets/game/MioLaunchWrapper.jar")) {
                        Files.copy(input, new File(H2CO3LauncherTools.LAUNCH_WRAPPER).toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException e) {
                        Logging.LOG.log(Level.WARNING, "Unable to unpack LaunchWrapper.jar", e);
                    }
                    return null;
                })
                .thenComposeAsync(() -> gameVersion.map(s -> new GameVerificationFixTask(dependencyManager, s, version.get())).orElse(null))
                .thenComposeAsync(() -> logIn(context, account).withStage("launch.state.logging_in"))
                .thenComposeAsync(authInfo -> Task.supplyAsync(() -> {
                            MenuSetting forceResolutionSetting = null;
                            try {
                                File menuSettingFile = new File(H2CO3LauncherTools.FILES_DIR + "/menu_setting.json");
                                if (menuSettingFile.exists()) {
                                    forceResolutionSetting = new GsonBuilder().create().fromJson(FileUtils.readText(menuSettingFile), MenuSetting.class);
                                }
                            } catch (Throwable ignored) {
                            }
                            H2CO3LauncherBridge.setForceResolution(
                                    forceResolutionSetting != null && forceResolutionSetting.isForceResolution(),
                                    forceResolutionSetting != null ? forceResolutionSetting.getForceResolutionWidth() : 1920,
                                    forceResolutionSetting != null ? forceResolutionSetting.getForceResolutionHeight() : 1080);
                            LaunchOptions launchOptions = repository.getLaunchOptions(selectedVersion, javaVersionRef.get(), profile.getGameDir(), javaAgents);
                            H2CO3LauncherGameLauncher launcher = new H2CO3LauncherGameLauncher(
                                    context,
                                    repository,
                                    version.get(),
                                    authInfo,
                                    launchOptions
                            );
                            String jnaVersion = null;
                            for (Library library : version.get().getLibraries()) {
                                if (library.getName().startsWith("net.java.dev.jna:jna:")) {
                                    // 26.4-pre-3 起 Mojang 改用自编译的 JNA，版本号带 -mojang 后缀；
                                    // 其 Android 端 so 仍与上游版本一致，去掉后缀以复用原版 natives
                                    String ver = library.getVersion();
                                    int dash = ver.indexOf('-');
                                    jnaVersion = dash >= 0 ? ver.substring(0, dash) : ver;
                                }
                            }
                            if (jnaVersion != null && !jnaVersion.isEmpty()) {
                                launcher.setJnaVersion(jnaVersion);
                                // assets 未携带的 JNA 版本现场补齐 natives（assets 复制或 Maven Central 下载），
                                // 否则 jna.boot.library.path 落空后 JNA 会从 MC jar 抽取 glibc 链接的 so 导致启动崩溃
                                JnaNatives.ensureNativeLibrary(context, jnaVersion);
                            }
                            return launcher;
                        }).thenComposeAsync(launcher -> { // launcher is prev task's result
                            return Task.supplyAsync(launcher::launch);
                        }).thenComposeAsync(this::checkMod)
                        .thenAcceptAsync(h2CO3LauncherBridge -> Schedulers.androidUIThread().execute(() -> {
                            CallbackBridge.nativeSetUseInputStackQueue(version.get().getArguments().isPresent());
                            Intent intent = new Intent(context, JVMActivity.class);
                            h2CO3LauncherBridge.setScaleFactor(repository.getVersionSetting(selectedVersion).getScaleFactor());
                            h2CO3LauncherBridge.setController(repository.getVersionSetting(selectedVersion).getController());
                            h2CO3LauncherBridge.setGameDir(repository.getRunDirectory(selectedVersion).getAbsolutePath());
                            h2CO3LauncherBridge.setRenderer(repository.getVersionSetting(selectedVersion).getRenderer().toString());
                            h2CO3LauncherBridge.setJava(Integer.toString(javaVersionRef.get().getVersion()));
                            JVMActivity.setH2CO3LauncherBridge(h2CO3LauncherBridge, MenuType.GAME);
                            Bundle bundle = new Bundle();
                            bundle.putString("controller", repository.getVersionSetting(selectedVersion).getController());
                            intent.putExtras(bundle);
                            LOG.log(Level.INFO, "Start JVMActivity!");
                            context.startActivity(intent);
                        }))
                        .withStage("launch.state.waiting_launching"))
                .withStagesHint(Lang.immutableListOf(
                        "launch.state.java",
                        "launch.state.dependencies",
                        "launch.state.logging_in",
                        "launch.state.waiting_launching"))
                .executor();
        launchingStepsPane.setExecutor(executor, false);
        executor.addTaskListener(new TaskListener() {

            @Override
            public void onStop(boolean success, TaskExecutor executor) {
                launchingStepsPane.dismissDialog();
                if (!success) {
                    Exception ex = executor.getException();
                    if (ex != null && !(ex instanceof CancellationException)) {
                        Schedulers.androidUIThread().execute(() -> {
                            String message;
                            if (ex instanceof ModpackCompletionException) {
                                if (ex.getCause() instanceof FileNotFoundException)
                                    message = getLocalizedText(context, "modpack_type_curse_not_found");
                                else
                                    message = getLocalizedText(context, "modpack_type_curse_error");
                            } else if (ex instanceof LibraryDownloadException) {
                                message = getLocalizedText(context, "launch_failed_download_library", ((LibraryDownloadException) ex).getLibrary().getName()) + "\n";
                                if (ex.getCause() instanceof ResponseCodeException) {
                                    ResponseCodeException rce = (ResponseCodeException) ex.getCause();
                                    int responseCode = rce.getResponseCode();
                                    URL url = rce.getUrl();
                                    if (responseCode == 404)
                                        message += getLocalizedText(context, "download_code_404", url);
                                    else
                                        message += getLocalizedText(context, "download_failed", url, responseCode);
                                } else {
                                    message += StringUtils.getStackTrace(ex.getCause());
                                }
                            } else if (ex instanceof DownloadException) {
                                URL url = ((DownloadException) ex).getUrl();
                                if (ex.getCause() instanceof SocketTimeoutException) {
                                    message = getLocalizedText(context, "install_failed_downloading_timeout", url);
                                } else if (ex.getCause() instanceof ResponseCodeException) {
                                    ResponseCodeException responseCodeException = (ResponseCodeException) ex.getCause();
                                    if (hasStringId(context, "download_code_" + responseCodeException.getResponseCode())) {
                                        message = getLocalizedText(context, "download_code_" + responseCodeException.getResponseCode(), url);
                                    } else {
                                        message = getLocalizedText(context, "install_failed_downloading_detail", url) + "\n" + StringUtils.getStackTrace(ex.getCause());
                                    }
                                } else {
                                    message = getLocalizedText(context, "install_failed_downloading_detail", url) + "\n" + StringUtils.getStackTrace(ex.getCause());
                                }
                            } else if (ex instanceof GameAssetIndexDownloadTask.GameAssetIndexMalformedException) {
                                message = getLocalizedText(context, "assets_index_malformed");
                            } else if (ex instanceof AuthlibInjectorDownloadException) {
                                message = getLocalizedText(context, "account_failed_injector_download_failure");
                            } else if (ex instanceof CharacterDeletedException) {
                                message = getLocalizedText(context, "account_failed_character_deleted");
                            } else if (ex instanceof ResponseCodeException) {
                                ResponseCodeException rce = (ResponseCodeException) ex;
                                int responseCode = rce.getResponseCode();
                                URL url = rce.getUrl();
                                if (responseCode == 404)
                                    message = getLocalizedText(context, "download_code_404", url);
                                else
                                    message = getLocalizedText(context, "download_failed", url, responseCode);
                            } else if (ex instanceof AccessDeniedException) {
                                message = getLocalizedText(context, "exception_access_denied", ((AccessDeniedException) ex).getFile());
                            } else if (ex instanceof ModCheckException) {
                                message = ex.getMessage();
                            } else {
                                message = StringUtils.getStackTrace(ex);
                            }

                            ComposeAlertDialog.showRunnable(
                                    context,
                                    message,
                                    context.getString(R.string.launch_failed),
                                    context.getString(org.koishi.launcher.h2co3.R.string.dialog_positive),
                                    null,
                                    false,
                                    null,
                                    null
                            );
                        });
                    }
                }
            }
        });

        executor.start();
    }

    private Task<H2CO3LauncherBridge> checkMod(H2CO3LauncherBridge bridge) {
        return Task.composeAsync(() -> {
            try {
                StringBuilder modCheckerInfo = new StringBuilder();
                StringBuilder modSummary = new StringBuilder();
                ModChecker modChecker = new ModChecker(context);
                int count = 0;
                for (LocalModFile mod : Profiles.getSelectedProfile().getRepository().getModManager(Profiles.getSelectedVersion()).getMods()) {
                    if (!mod.isActive()) {
                        continue;
                    }
                    modSummary.append(mod.getFileName());
                    modSummary.append(" | ");
                    modSummary.append(mod.getId());
                    modSummary.append(" | ");
                    modSummary.append(mod.getVersion());
                    modSummary.append(" | ");
                    modSummary.append(mod.getModLoaderType());
                    modSummary.append("\n");
                    if (mod.getId().equals("touchcontroller")) {
                        bridge.setHasTouchController(true);
                    }
                    try {
                        modChecker.check(bridge, mod);
                    } catch (ModCheckException e) {
                        count++;
                        modCheckerInfo.append(count).append(".").append(e.getMessage()).append("\n\n");
                    }
                }
                bridge.setModSummary(modSummary.toString());
                if (!modCheckerInfo.toString().trim().isEmpty()) {
                    CompletableFuture<Task<H2CO3LauncherBridge>> future = new CompletableFuture<>();
                    Schedulers.androidUIThread().execute(() -> {
                        ComposeAlertDialog.showRunnable(
                                context,
                                modCheckerInfo.toString(),
                                null,
                                context.getString(R.string.button_cancel),
                                context.getString(R.string.mod_check_continue),
                                false,
                                () -> future.completeExceptionally(new CancellationException()),
                                () -> future.complete(Task.completed(bridge))
                        );
                    });
                    return Task.fromCompletableFuture(future).thenComposeAsync(task -> task);
                }
                return Task.completed(bridge);
            } catch (Throwable e) {
                LOG.log(Level.WARNING, "CheckMod() failed", e);
                return Task.completed(bridge);
            }
        });
    }

}
