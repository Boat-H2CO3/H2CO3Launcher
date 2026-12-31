package org.koishi.launcher.h2co3.ui.manage;

import static org.koishi.launcher.h2co3.ui.download.InstallersPage.alertFailureMessage;

import android.app.Activity;
import android.net.Uri;

import androidx.appcompat.app.AlertDialog;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.setting.DownloadProviders;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.ui.PageManager;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.ui.download.InstallerVersionPage;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3.util.RequestCodes;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.download.RemoteVersion;
import org.koishi.launcher.h2co3core.event.Event;
import org.koishi.launcher.h2co3core.game.Version;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3core.task.TaskListener;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;
import org.koishi.launcher.h2co3library.browser.FileBrowser;
import org.koishi.launcher.h2co3library.browser.options.LibMode;
import org.koishi.launcher.h2co3library.browser.options.SelectionMode;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * App-side host for the Compose installer list page. The legacy version
 * chooser page, file picker, dialogs and task flows are kept unchanged.
 */
public class LegacyInstallerListHost implements org.koishi.launcher.h2co3.manage.InstallerListHost {

    private final BaseActivity activity;
    private final H2CO3LauncherUILayout parent;

    public LegacyInstallerListHost(BaseActivity activity, H2CO3LauncherUILayout parent) {
        this.activity = activity;
        this.parent = parent;
    }

    @Override
    public void openVersionChooser(Profile profile, Version version, String versionId, String gameVersion, String libraryId, String currentVersion, Runnable onRefresh) {
        InstallerVersionPage page = new InstallerVersionPage(activity, PageManager.PAGE_ID_TEMP, parent, R.layout.page_install_version, gameVersion, libraryId, remoteVersion -> {
            if (currentVersion == null) {
                finish(profile, version, versionId, remoteVersion, onRefresh);
            } else {
                H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
                builder.setCancelable(false);
                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                builder.setTitle(activity.getString(R.string.install_change_version));
                builder.setMessage(AndroidUtils.getLocalizedText(activity, "install_change_version_confirm", AndroidUtils.getLocalizedText(activity, "install_installer_" + libraryId), currentVersion, remoteVersion.getSelfVersion()));
                builder.setPositiveButton(() -> finish(profile, version, versionId, remoteVersion, onRefresh));
                builder.setNegativeButton(null);
                builder.create().show();
            }
        });
        ManagePageManager.getInstance().showTempPage(page);
    }

    @Override
    public void removeLibrary(Profile profile, Version version, String libraryId, Runnable onRefresh) {
        profile.getDependency().removeLibraryAsync(version, libraryId)
                .thenComposeAsync(profile.getRepository()::saveAsync)
                .withComposeAsync(profile.getRepository().refreshVersionsAsync())
                .withRunAsync(Schedulers.androidUIThread(), () -> {
                    onRefresh.run();
                    profile.getRepository().onVersionIconChanged.fireEvent(new Event(this));
                })
                .start();
    }

    @Override
    public void installOffline(Profile profile, Version version, String versionId, Runnable onRefresh) {
        ArrayList<String> suffix = new ArrayList<>();
        suffix.add(".jar");
        FileBrowser.Builder builder = new FileBrowser.Builder(activity);
        builder.setTitle(activity.getString(R.string.install_installer_install_offline_extension));
        builder.setLibMode(LibMode.FILE_CHOOSER);
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION);
        builder.setSuffix(suffix);
        builder.create().browse(activity, RequestCodes.SELECT_AUTO_INSTALLER_CODE, (requestCode, resultCode, data) -> {
            if (requestCode == RequestCodes.SELECT_AUTO_INSTALLER_CODE && resultCode == Activity.RESULT_OK && data != null) {
                String path = FileBrowser.getSelectedFiles(data).get(0);
                Uri uri = Uri.parse(path);
                if (AndroidUtils.isDocUri(uri)) {
                    path = AndroidUtils.copyFileToDir(activity, uri, new File(H2CO3LauncherTools.CACHE_DIR));
                }
                if (new File(path).exists()) {
                    doInstallOffline(profile, version, onRefresh, new File(path));
                }
            }
        });
    }

    private void doInstallOffline(Profile profile, Version version, Runnable onRefresh, File file) {
        Task<?> task = profile.getDependency().installLibraryAsync(version, file.toPath())
                .thenComposeAsync(profile.getRepository()::saveAsync)
                .thenComposeAsync(profile.getRepository()::refreshVersionsAsync);
        task.setName(activity.getString(R.string.install_installer_install_offline));
        TaskExecutor executor = task.executor(new TaskListener() {
            @Override
            public void onStop(boolean success, TaskExecutor executor) {
                Schedulers.androidUIThread().execute(() -> {
                    if (success) {
                        onRefresh.run();
                        H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
                        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                        builder.setCancelable(false);
                        builder.setMessage(activity.getString(R.string.install_success));
                        builder.setNegativeButton(activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), () -> profile.getRepository().onVersionIconChanged.fireEvent(new Event(this)));
                        builder.create().show();
                        return;
                    }
                    if (executor.getException() == null)
                        return;
                    alertFailureMessage(activity, executor.getException(), () -> {});
                    onRefresh.run();
                });
            }
        });
        TaskDialog dialog = new TaskDialog(activity, new TaskCancellationAction(TaskDialog::dismissDialog));
        dialog.setTitle(activity.getString(R.string.install_installer_install_offline));
        dialog.setExecutor(executor);
        dialog.show();
        executor.start();
    }

    private void finish(Profile profile, Version version, String versionId, RemoteVersion remoteVersion, Runnable onRefresh) {
        // We remove library but not save it,
        // so if installation failed will not break down current version.
        Task<Version> ret = Task.supplyAsync(() -> version);
        List<String> stages = new ArrayList<>();
        ret = ret.thenComposeAsync(v -> profile.getDependency(DownloadProviders.getDownloadProvider()).installLibraryAsync(v, remoteVersion));
        stages.add(String.format("h2co3Launcher.install.%s:%s", remoteVersion.getLibraryId(), remoteVersion.getSelfVersion()));

        Task<?> task = ret.thenComposeAsync(profile.getRepository()::saveAsync).thenComposeAsync(profile.getRepository()::refreshVersionsAsync).withStagesHint(stages);

        TaskDialog taskListPane = new TaskDialog(activity, new TaskCancellationAction(TaskDialog::dismissDialog));
        taskListPane.setTitle(activity.getString(R.string.install_change_version));
        AlertDialog alertDialog = taskListPane.create();

        Schedulers.androidUIThread().execute(() -> {
            TaskExecutor executor = task.executor(new TaskListener() {
                @Override
                public void onStop(boolean success, TaskExecutor executor) {
                    Schedulers.androidUIThread().execute(() -> {
                        if (success) {
                            H2CO3LauncherAlertDialog.Builder builder1 = new H2CO3LauncherAlertDialog.Builder(activity);
                            builder1.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                            builder1.setCancelable(false);
                            builder1.setMessage(activity.getString(R.string.install_success));
                            builder1.setNegativeButton(activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), () -> {
                                ManagePageManager.getInstance().dismissCurrentTempPage();
                                profile.getRepository().onVersionIconChanged.fireEvent(new Event(this));
                            });
                            builder1.create().show();
                        } else {
                            if (executor.getException() == null)
                                return;
                            alertFailureMessage(activity, executor.getException(), () -> {});
                        }
                        onRefresh.run();
                    });
                }
            });
            taskListPane.setExecutor(executor);
            alertDialog.show();
            executor.start();
        });
    }
}
