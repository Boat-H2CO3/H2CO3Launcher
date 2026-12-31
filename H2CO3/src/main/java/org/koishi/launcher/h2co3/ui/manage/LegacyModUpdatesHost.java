package org.koishi.launcher.h2co3.ui.manage;

import static org.koishi.launcher.h2co3core.util.Pair.pair;

import android.content.Context;
import android.os.Environment;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ModUpdateRow;
import org.koishi.launcher.h2co3.manage.ModUpdatesHost;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.mod.LocalModFile;
import org.koishi.launcher.h2co3core.mod.ModManager;
import org.koishi.launcher.h2co3core.mod.RemoteMod;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3core.util.Pair;
import org.koishi.launcher.h2co3core.util.io.CSVTable;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * App-side host for the Compose mod updates page. Keeps the legacy update
 * task, TaskDialog flow, CSV export and page dismissal untouched.
 */
public class LegacyModUpdatesHost implements ModUpdatesHost {

    private final Context context;
    private final ModListPage modListPage;
    private final ModManager modManager;

    public LegacyModUpdatesHost(Context context, ModListPage modListPage, ModManager modManager) {
        this.context = context;
        this.modListPage = modListPage;
        this.modManager = modManager;
    }

    @Override
    public void updateMods(List<ModUpdateRow> rows) {
        ModUpdateTask task = new ModUpdateTask(
                modManager,
                rows.stream()
                        .filter(row -> row.getEnabled())
                        .map(row -> pair(row.getData().getLocalMod(), row.getData().getCandidates().get(0)))
                        .collect(Collectors.toList()));
        TaskDialog taskDialog = new TaskDialog(context, TaskCancellationAction.NORMAL);
        taskDialog.setTitle(context.getString(R.string.mods_check_updates_update));
        TaskExecutor executor = task.whenComplete(Schedulers.androidUIThread(), exception -> {
            ManagePageManager.getInstance().dismissCurrentTempPage();
            modListPage.refresh();
            if (!task.getFailedMods().isEmpty()) {
                H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(context);
                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
                builder.setCancelable(false);
                builder.setTitle(context.getString(R.string.install_failed));
                builder.setMessage(context.getString(R.string.mods_check_updates_failed) + "\n" + task.getFailedMods().stream().map(LocalModFile::getFileName).collect(Collectors.joining("\n")));
                builder.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
                builder.create().show();
            }

            if (exception == null) {
                H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(context);
                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                builder.setCancelable(false);
                builder.setMessage(context.getString(R.string.install_success));
                builder.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
                builder.create().show();
            }
        }).executor();
        taskDialog.setExecutor(executor);
        taskDialog.show();
        executor.start();
    }

    @Override
    public void exportList(List<ModUpdateRow> rows) {
        Path path = new File(Environment.getExternalStorageDirectory().getAbsolutePath() + "/H2CO3Launcher", "h2co3Launcher-mod-update-list-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss")) + ".csv").toPath();

        TaskDialog taskDialog = new TaskDialog(context, TaskCancellationAction.NORMAL);
        taskDialog.setTitle(context.getString(R.string.button_export));
        TaskExecutor executor = Task.runAsync(() -> {
            CSVTable csvTable = CSVTable.createEmpty();

            csvTable.set(0, 0, "Source File Name");
            csvTable.set(1, 0, "Current Version");
            csvTable.set(2, 0, "Target Version");
            csvTable.set(3, 0, "Update Source");

            for (int i = 0; i < rows.size(); i++) {
                csvTable.set(0, i + 1, rows.get(i).getFileName());
                csvTable.set(1, i + 1, rows.get(i).getCurrentVersion());
                csvTable.set(2, i + 1, rows.get(i).getTargetVersion());
                csvTable.set(3, i + 1, rows.get(i).getSource());
            }

            csvTable.write(Files.newOutputStream(path));
        }).whenComplete(Schedulers.androidUIThread(), exception -> {
            H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(context);
            if (exception == null) {
                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                builder.setCancelable(false);
                builder.setTitle(context.getString(R.string.message_success));
                builder.setMessage(path.toString());
            } else {
                builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
                builder.setCancelable(false);
                builder.setTitle(context.getString(R.string.message_error));
                builder.setMessage(exception.getMessage());
            }
            builder.setNegativeButton(context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
            builder.create().show();
        }).executor();
        taskDialog.setExecutor(executor);
        taskDialog.show();
        executor.start();
    }

    @Override
    public void dismiss() {
        ManagePageManager.getInstance().dismissCurrentTempPage();
    }
}
