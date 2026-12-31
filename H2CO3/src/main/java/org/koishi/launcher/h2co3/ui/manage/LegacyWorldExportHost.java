package org.koishi.launcher.h2co3.ui.manage;

import android.content.Context;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.WorldExportHost;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.game.World;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3core.task.TaskListener;
import org.koishi.launcher.h2co3core.util.StringUtils;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;

import java.io.File;
import java.nio.file.Paths;

/**
 * App-side host for exporting a world zip with the legacy task/dialog pipeline.
 */
public class LegacyWorldExportHost implements WorldExportHost {

    private final Context context;
    private final World world;
    private final String parent;

    public LegacyWorldExportHost(Context context, World world, String parent) {
        this.context = context;
        this.world = world;
        this.parent = parent;
    }

    @Override
    public void export(String worldName, String fileName) {
        TaskDialog taskDialog = new TaskDialog(context, new TaskCancellationAction(TaskDialog::dismissDialog));
        taskDialog.setTitle(context.getString(R.string.message_doing));

        Task<?> task = Task.runAsync(AndroidUtils.getLocalizedText(context, "world.export.wizard", worldName),
                () -> world.export(Paths.get(new File(parent, fileName).getAbsolutePath()), worldName));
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
}
