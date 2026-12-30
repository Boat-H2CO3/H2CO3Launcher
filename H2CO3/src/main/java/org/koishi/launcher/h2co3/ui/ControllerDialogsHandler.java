package org.koishi.launcher.h2co3.ui;

import android.content.Context;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.setting.ControllerDialogs;
import org.koishi.launcher.h2co3.setting.Controllers;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3launcher.utils.H2CO3LauncherTools;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;

/**
 * {@link ControllerDialogs} 的应用层实现，保持原有升级/不兼容提示弹窗行为不变。
 */
public final class ControllerDialogsHandler implements ControllerDialogs.Handler {

    @Override
    public void showUpgradeDialog(String name, String controllerId) {
        Schedulers.androidUIThread().execute(() -> {
            Context context = H2CO3LauncherTools.CONTEXT;
            if (context == null) {
                return;
            }
            H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(context);
            builder.setCancelable(false);
            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
            builder.setMessage(String.format(context.getString(R.string.control_upgrade), name));
            builder.setPositiveButton(() -> Controllers.findControllerById(controllerId).upgrade());
            builder.setNegativeButton(null);
            builder.create().show();
        });
    }

    @Override
    public void showIncompatibleDialog(String name) {
        Schedulers.androidUIThread().execute(() -> {
            Context context = H2CO3LauncherTools.CONTEXT;
            if (context == null) {
                return;
            }
            H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(context);
            builder.setCancelable(false);
            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
            builder.setMessage(String.format(context.getString(R.string.control_incompatible), name));
            builder.setNegativeButton(null);
            builder.create().show();
        });
    }
}
