package org.koishi.launcher.h2co3.ui.manage;

import android.content.Context;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ModpackFileSelectionHost;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.setting.VersionSetting;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo;
import org.koishi.launcher.h2co3core.mod.mcbbs.McbbsModpackExportTask;
import org.koishi.launcher.h2co3core.mod.multimc.MultiMCInstanceConfiguration;
import org.koishi.launcher.h2co3core.mod.multimc.MultiMCModpackExportTask;
import org.koishi.launcher.h2co3core.mod.server.ServerModpackExportTask;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3core.task.TaskListener;
import org.koishi.launcher.h2co3core.util.Lang;
import org.koishi.launcher.h2co3core.util.StringUtils;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout;

import java.io.File;
import java.util.Collection;
import java.util.Collections;

import static org.koishi.launcher.h2co3.setting.ConfigHolder.config;

/**
 * App-side host for the Compose modpack file selection page. Export task
 * construction, progress dialog and result dialogs stay in the app module.
 */
public class LegacyModpackFileSelectionHost implements ModpackFileSelectionHost {

    private final BaseActivity activity;
    private final H2CO3LauncherUILayout parent;
    private final Profile profile;
    private final String version;

    public LegacyModpackFileSelectionHost(BaseActivity activity, H2CO3LauncherUILayout parent, Profile profile, String version) {
        this.activity = activity;
        this.parent = parent;
        this.profile = profile;
        this.version = version;
    }

    @Override
    public File getRunDirectory() {
        return profile.getRepository().getRunDirectory(version);
    }

    @Override
    public void startExport(String modpackType, ModpackExportInfo exportInfo, File modpackFile) {
        Context context = activity;
        TaskDialog taskDialog = new TaskDialog(context, new TaskCancellationAction(TaskDialog::dismissDialog));
        taskDialog.setTitle(context.getString(R.string.message_doing));

        Task<?> task = getExportTask(modpackType, exportInfo, modpackFile);
        TaskExecutor executor = task.executor(new TaskListener() {
            @Override
            public void onStop(boolean success, TaskExecutor executor) {
                Schedulers.androidUIThread().execute(() -> {
                    if (success) {
                        H2CO3LauncherAlertDialog.Builder builder1 = new H2CO3LauncherAlertDialog.Builder(context);
                        builder1.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                        builder1.setCancelable(false);
                        builder1.setMessage(context.getString(R.string.message_success));
                        builder1.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), () -> ManagePageManager.getInstance().dismissAllTempPagesCreatedByPage(ManagePageManager.PAGE_ID_MANAGE_MANAGE));
                        builder1.create().show();
                    } else {
                        if (executor.getException() == null)
                            return;
                        String appendix = StringUtils.getStackTrace(executor.getException());
                        H2CO3LauncherAlertDialog.Builder builder1 = new H2CO3LauncherAlertDialog.Builder(context);
                        builder1.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
                        builder1.setCancelable(false);
                        builder1.setTitle(context.getString(R.string.message_failed));
                        builder1.setMessage(appendix);
                        builder1.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
                        builder1.create().show();
                    }
                });
            }
        });
        taskDialog.setExecutor(executor);
        taskDialog.createDialog();
        executor.start();
    }

    private Task<?> getExportTask(String modpackType, ModpackExportInfo exportInfo, File modpackFile) {
        return new Task<Object>() {
            Task<?> exportTask;

            @Override
            public boolean doPreExecute() {
                return true;
            }

            @Override
            public void preExecute() throws Exception {
                switch (modpackType) {
                    case ModpackTypeSelectionPage.MODPACK_TYPE_MCBBS:
                        exportTask = exportAsMcbbs(exportInfo, modpackFile);
                        break;
                    case ModpackTypeSelectionPage.MODPACK_TYPE_MULTIMC:
                        exportTask = exportAsMultiMC(exportInfo, modpackFile);
                        break;
                    case ModpackTypeSelectionPage.MODPACK_TYPE_SERVER:
                        exportTask = exportAsServer(exportInfo, modpackFile);
                        break;
                    default:
                        throw new IllegalStateException("Unrecognized modpack type " + modpackType);
                }
            }

            @Override
            public Collection<Task<?>> getDependents() {
                return Collections.singleton(exportTask);
            }

            @Override
            public void execute() throws Exception {
            }
        };
    }

    private Task<?> exportAsMcbbs(ModpackExportInfo exportInfo, File modpackFile) {
        return new Task<Void>() {
            Task<?> dependency = null;

            @Override
            public void execute() {
                dependency = new McbbsModpackExportTask(profile.getRepository(), version, exportInfo, modpackFile);
            }

            @Override
            public Collection<Task<?>> getDependencies() {
                return Collections.singleton(dependency);
            }
        };
    }

    private Task<?> exportAsMultiMC(ModpackExportInfo exportInfo, File modpackFile) {
        return new Task<Void>() {
            Task<?> dependency;

            @Override
            public void execute() {
                VersionSetting vs = profile.getVersionSetting(version);
                dependency = new MultiMCModpackExportTask(profile.getRepository(), version, exportInfo.getWhitelist(),
                        new MultiMCInstanceConfiguration(
                                "OneSix",
                                exportInfo.getName() + "-" + exportInfo.getVersion(),
                                null,
                                Lang.toIntOrNull(vs.getPermSize()),
                                "",
                                "",
                                null,
                                exportInfo.getDescription(),
                                null,
                                exportInfo.getJavaArguments(),
                                false,
                                854,
                                480,
                                vs.getMaxMemory(),
                                exportInfo.getMinMemory(),
                                false,
                                /* showConsoleOnError */ true,
                                /* autoCloseConsole */ false,
                                /* overrideMemory */ true,
                                /* overrideJavaLocation */ false,
                                /* overrideJavaArgs */ true,
                                /* overrideConsole */ true,
                                /* overrideCommands */ true,
                                /* overrideWindow */ true,
                                /* iconKey */ null
                        ), modpackFile);
            }

            @Override
            public Collection<Task<?>> getDependencies() {
                return Collections.singleton(dependency);
            }
        };
    }

    private Task<?> exportAsServer(ModpackExportInfo exportInfo, File modpackFile) {
        return new Task<Void>() {
            Task<?> dependency;

            @Override
            public void execute() {
                dependency = new ServerModpackExportTask(profile.getRepository(), version, exportInfo, modpackFile);
            }

            @Override
            public Collection<Task<?>> getDependencies() {
                return Collections.singleton(dependency);
            }
        };
    }
}
