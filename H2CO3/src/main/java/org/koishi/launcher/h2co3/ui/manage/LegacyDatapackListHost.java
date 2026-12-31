package org.koishi.launcher.h2co3.ui.manage;

import android.app.Activity;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.DatapackListHost;
import org.koishi.launcher.h2co3.util.RequestCodes;
import org.koishi.launcher.h2co3core.mod.Datapack;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.util.Logging;
import org.koishi.launcher.h2co3library.browser.FileBrowser;
import org.koishi.launcher.h2co3library.browser.options.LibMode;
import org.koishi.launcher.h2co3library.browser.options.SelectionMode;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * App-side host for the Compose datapack list page. Keeps the legacy file
 * picker, install progress dialog and remove-confirmation dialog unchanged.
 */
public class LegacyDatapackListHost implements DatapackListHost {

    private final BaseActivity activity;

    public LegacyDatapackListHost(BaseActivity activity) {
        this.activity = activity;
    }

    @Override
    public void addDatapacks(Path worldDir, Runnable onFinished) {
        FileBrowser.Builder builder = new FileBrowser.Builder(activity);
        builder.setLibMode(LibMode.FILE_CHOOSER);
        builder.setSelectionMode(SelectionMode.MULTIPLE_SELECTION);
        ArrayList<String> suffix = new ArrayList<>();
        suffix.add(".zip");
        builder.setSuffix(suffix);
        builder.create().browse(activity, RequestCodes.SELECT_DATAPACK_CODE, (requestCode, resultCode, data) -> {
            if (requestCode == RequestCodes.SELECT_DATAPACK_CODE && resultCode == Activity.RESULT_OK && data != null) {
                ArrayList<String> path = FileBrowser.getSelectedFiles(data);
                List<File> res = path.stream().map(File::new).collect(Collectors.toList());
                H2CO3LauncherAlertDialog.Builder builder1 = new H2CO3LauncherAlertDialog.Builder(activity);
                builder1.setCancelable(false);
                builder1.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                builder1.setMessage(activity.getString(R.string.datapack_add));
                H2CO3LauncherAlertDialog installDialog = builder1.create();
                installDialog.show();
                new Thread(() -> {
                    res.forEach(file -> {
                        try {
                            Datapack zip = new Datapack(file.toPath());
                            zip.loadFromZip();
                            zip.installTo(worldDir);
                        } catch (IOException e) {
                            Logging.LOG.log(Level.WARNING, "Unable to parse datapack file " + file, e);
                        }
                    });
                    Schedulers.androidUIThread().execute(() -> {
                        installDialog.dismiss();
                        onFinished.run();
                    });
                }).start();
            }
        });
    }

    @Override
    public void confirmRemove(Runnable onConfirm) {
        H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
        builder.setCancelable(false);
        builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
        builder.setMessage(activity.getString(R.string.button_remove_confirm));
        builder.setPositiveButton(activity.getString(R.string.button_remove), () -> onConfirm.run());
        builder.setNegativeButton(null);
        builder.create().show();
    }
}
