package org.koishi.launcher.h2co3.ui.manage;

import android.content.Context;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.WorldExportHost;
import org.koishi.launcher.h2co3.ui.ComposeAlertDialog;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.game.World;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3core.task.TaskListener;
import org.koishi.launcher.h2co3core.util.StringUtils;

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
                        ComposeAlertDialog.showRunnable(
                                context,
                                context.getString(R.string.message_success),
                                context.getString(org.koishi.launcher.h2co3library.R.string.dialog_info),
                                context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                                null,
                                false,
                                () -> ManagePageManager.getInstance().dismissAllTempPagesCreatedByPage(ManagePageManager.PAGE_ID_MANAGE_MANAGE),
                                null
                        );
                    } else {
                        if (executor.getException() == null)
                            return;
                        String appendix = StringUtils.getStackTrace(executor.getException());
                        ComposeAlertDialog.showRunnable(
                                context,
                                appendix,
                                context.getString(R.string.message_failed),
                                context.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive),
                                null,
                                false,
                                null,
                                null
                        );
                    }
                });
            }
        });
        taskDialog.setExecutor(executor);
        taskDialog.createDialog();
        executor.start();
    }
}
