package org.koishi.launcher.h2co3.ui.manage;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ManagePageHost;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.ui.ProgressDialog;
import org.koishi.launcher.h2co3.ui.UIManager;
import org.koishi.launcher.h2co3.ui.version.Versions;
import org.koishi.launcher.h2co3.util.RequestCodes;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.util.io.FileUtils;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;
import org.koishi.launcher.h2co3library.browser.FileBrowser;
import org.koishi.launcher.h2co3library.browser.options.LibMode;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout;

import java.io.File;

/**
 * App-side host for the Compose manage home page. Keeps the legacy
 * directory browser, version utility flows, confirmation dialogs and
 * progress dialog untouched.
 */
public class LegacyManagePageHost implements ManagePageHost {

    private final BaseActivity activity;
    private final H2CO3LauncherUILayout parent;

    public LegacyManagePageHost(BaseActivity activity, H2CO3LauncherUILayout parent) {
        this.activity = activity;
        this.parent = parent;
    }

    @Override
    public void browse(Profile profile, String version, String dir) {
        FileBrowser.Builder builder = new FileBrowser.Builder(activity);
        builder.setLibMode(LibMode.FILE_BROWSER);
        builder.setInitDir(
                dir.startsWith("/") ? dir : new File(profile.getRepository().getRunDirectory(version), dir).getAbsolutePath()
        );
        builder.create().browse(activity, RequestCodes.BROWSE_DIR_CODE, null);
    }

    @Override
    public void browseLauncherLog(Profile profile, String version) {
        browse(profile, version, H2CO3LauncherTools.LOG_DIR);
    }

    @Override
    public void updateGame(Profile profile, String version) {
        Versions.updateVersion(activity, parent, profile, version);
    }

    @Override
    public void rename(Profile profile, String version) {
        Versions.renameVersion(activity, profile, version)
                .thenApply(name -> {
                    UIManager.getInstance().getManageUI().preferredVersionName = name;
                    return name;
                });
    }

    @Override
    public void duplicate(Profile profile, String version) {
        Versions.duplicateVersion(activity, profile, version);
    }

    @Override
    public void export(Profile profile, String version) {
        Versions.exportVersion(activity, parent, profile, version);
    }

    @Override
    public void redownloadAssetIndex(Profile profile, String version) {
        Versions.updateGameAssets(activity, profile, version);
    }

    @Override
    public void clearLibraries(Profile profile) {
        H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
        builder.setMessage(String.format(activity.getString(R.string.version_manage_remove_confirm), "libraries"));
        builder.setPositiveButton(() -> {
            ProgressDialog progress = new ProgressDialog(activity);
            Task.runAsync(() -> FileUtils.deleteDirectoryQuietly(new File(profile.getRepository().getBaseDirectory(), "libraries")))
                    .whenComplete(Schedulers.androidUIThread(), exception -> progress.dismiss())
                    .start();
        });
        builder.setNegativeButton(null);
        builder.create().show();
    }

    @Override
    public void clearJunkFiles(Profile profile, String version) {
        H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
        builder.setMessage(String.format(activity.getString(R.string.version_manage_remove_confirm), "logs"));
        builder.setPositiveButton(() -> {
            ProgressDialog progress = new ProgressDialog(activity);
            Task.runAsync(() -> Versions.cleanVersion(profile, version))
                    .whenComplete(Schedulers.androidUIThread(), exception -> progress.dismiss())
                    .start();
        });
        builder.setNegativeButton(null);
        builder.create().show();
    }
}
