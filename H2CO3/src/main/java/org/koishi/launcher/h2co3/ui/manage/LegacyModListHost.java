package org.koishi.launcher.h2co3.ui.manage;

import static org.koishi.launcher.h2co3core.util.Logging.LOG;
import static org.koishi.launcher.h2co3library.browser.FileBrowser.SELECTED_FILES;

import android.app.Activity;
import android.content.ContentResolver;
import android.net.Uri;
import android.widget.Toast;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ModListHost;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.ui.PageManager;
import org.koishi.launcher.h2co3.ui.TaskDialog;
import org.koishi.launcher.h2co3.util.AndroidUtils;
import org.koishi.launcher.h2co3.util.RequestCodes;
import org.koishi.launcher.h2co3.util.TaskCancellationAction;
import org.koishi.launcher.h2co3core.mod.LocalModFile;
import org.koishi.launcher.h2co3core.mod.ModManager;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.task.TaskExecutor;
import org.koishi.launcher.h2co3library.browser.FileBrowser;
import org.koishi.launcher.h2co3library.browser.options.LibMode;
import org.koishi.launcher.h2co3library.browser.options.SelectionMode;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.dialog.H2CO3LauncherAlertDialog;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * App-side host for the Compose local mod list page. Keeps the legacy file
 * picker import flow, mod info/rollback dialogs and update-check task/dialog
 * flow untouched.
 */
public class LegacyModListHost implements ModListHost {

    private final BaseActivity activity;
    private final H2CO3LauncherUILayout parent;

    public LegacyModListHost(BaseActivity activity, H2CO3LauncherUILayout parent) {
        this.activity = activity;
        this.parent = parent;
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

    @Override
    public void addMods(ModManager modManager, Runnable onFinished) {
        ArrayList<String> suffix = new ArrayList<>();
        suffix.add(".jar");
        suffix.add(".zip");
        suffix.add(".litemod");
        FileBrowser.Builder builder = new FileBrowser.Builder(activity);
        builder.setLibMode(LibMode.FILE_CHOOSER);
        builder.setTitle(activity.getString(R.string.mods_choose_mod));
        builder.setSuffix(suffix);
        builder.setSelectionMode(SelectionMode.MULTIPLE_SELECTION);
        builder.create().browse(activity, RequestCodes.SELECT_MODS_CODE, (requestCode, resultCode, data) -> {
            if (requestCode == RequestCodes.SELECT_MODS_CODE && resultCode == Activity.RESULT_OK && data != null) {
                ArrayList<Uri> selectedFiles = data.getParcelableArrayListExtra(SELECTED_FILES);
                List<Object> res = selectedFiles.stream().filter(Objects::nonNull).map(uri -> {
                    if (Objects.equals(uri.getScheme(), ContentResolver.SCHEME_CONTENT) || Objects.equals(uri.getScheme(), ContentResolver.SCHEME_FILE)) {
                        return uri;
                    } else {
                        return new File(uri.toString());
                    }
                }).collect(Collectors.toList());
                // It's guaranteed that succeeded and failed are thread safe here.
                List<String> succeeded = new ArrayList<>(res.size());
                List<String> failed = new ArrayList<>();

                Task.runAsync(() -> {
                    for (Object obj : res) {
                        if (obj instanceof File) {
                            File file = (File) obj;
                            try {
                                modManager.addMod(file.toPath());
                                succeeded.add(file.getName());
                            } catch (Exception e) {
                                LOG.log(Level.WARNING, "Unable to add mod " + file, e);
                                failed.add(file.getName());

                                // Actually addMod will not throw exceptions because FileChooser has already filtered files.
                            }
                        } else {
                            try {
                                Uri uri = (Uri) obj;
                                modManager.addMod(activity, uri);
                                succeeded.add(new File(uri.getPath()).getName());
                            } catch (Exception e) {
                                LOG.log(Level.WARNING, "Unable to add mod " + obj.toString(), e);
                                failed.add(obj.toString());

                                // Actually addMod will not throw exceptions because FileChooser has already filtered files.
                            }
                        }
                    }
                }).withRunAsync(Schedulers.androidUIThread(), () -> {
                    List<String> prompt = new ArrayList<>(1);
                    if (!succeeded.isEmpty())
                        prompt.add(AndroidUtils.getLocalizedText(activity, "mods_add_success", String.join(", ", succeeded)));
                    if (!failed.isEmpty())
                        prompt.add(AndroidUtils.getLocalizedText(activity, "mods_add_failed", String.join(", ", failed)));
                    H2CO3LauncherAlertDialog.Builder builder1 = new H2CO3LauncherAlertDialog.Builder(activity);
                    builder1.setCancelable(false);
                    builder1.setAlertLevel(failed.isEmpty() ? H2CO3LauncherAlertDialog.AlertLevel.INFO : H2CO3LauncherAlertDialog.AlertLevel.ALERT);
                    builder1.setTitle(activity.getString(R.string.mods_add));
                    builder1.setMessage(String.join("\n", prompt));
                    builder1.setNegativeButton(activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
                    builder1.create().show();
                    onFinished.run();
                }).start();
            }
        });
    }

    @Override
    public void showModInfo(LocalModFile localModFile) {
        new ModInfoDialog(activity, localModFile).show();
    }

    @Override
    public void showRollback(LocalModFile from, Runnable onRolledBack) {
        ModRollbackDialog dialog = new ModRollbackDialog(activity, new ArrayList<>(from.getMod().getOldFiles()), localModFile -> {
            try {
                from.getModManager().rollback(from, localModFile);
                onRolledBack.run();
            } catch (IOException ex) {
                Toast.makeText(activity, activity.getString(R.string.message_failed), Toast.LENGTH_SHORT).show();
            }
        });
        dialog.show();
    }

    @Override
    public void checkUpdates(Profile profile, String versionId, ModManager modManager, boolean selectedOnly, List<LocalModFile> selectedMods, Runnable onRefresh) {
        Runnable action = () -> {
            TaskDialog dialog = new TaskDialog(activity, TaskCancellationAction.NORMAL);
            dialog.setTitle(activity.getString(R.string.update_checking));

            Task<?> task = Task
                    .composeAsync(() -> {
                        Optional<String> gameVersion = profile.getRepository().getGameVersion(versionId);
                        if (gameVersion.isPresent()) {
                            if (selectedOnly) {
                                return new ModCheckUpdatesTask(gameVersion.get(), selectedMods);
                            } else {
                                return new ModCheckUpdatesTask(gameVersion.get(), modManager.getMods());
                            }
                        }
                        return null;
                    })
                    .whenComplete(Schedulers.androidUIThread(), (result, exception) -> {
                        if (exception != null || result == null) {
                            H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
                            builder.setCancelable(false);
                            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
                            builder.setTitle(activity.getString(R.string.message_failed));
                            builder.setMessage("Failed to check updates");
                            builder.setNegativeButton(activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
                            builder.create().show();
                        } else if (result.isEmpty()) {
                            H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
                            builder.setCancelable(false);
                            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.INFO);
                            builder.setMessage(activity.getString(R.string.mods_check_updates_empty));
                            builder.setNegativeButton(activity.getString(org.koishi.launcher.h2co3library.R.string.dialog_positive), null);
                            builder.create().show();
                        } else {
                            ModUpdatesPage page = new ModUpdatesPage(activity, PageManager.PAGE_ID_TEMP, parent, onRefresh, modManager, result);
                            ManagePageManager.getInstance().showTempPage(page);
                        }
                    })
                    .withStagesHint(Collections.singletonList("mods.check_updates"));
            TaskExecutor executor = task.executor();
            dialog.setExecutor(executor);
            dialog.show();
            executor.start();
        };

        if (profile.getRepository().isModpack(versionId)) {
            H2CO3LauncherAlertDialog.Builder builder = new H2CO3LauncherAlertDialog.Builder(activity);
            builder.setCancelable(false);
            builder.setAlertLevel(H2CO3LauncherAlertDialog.AlertLevel.ALERT);
            builder.setMessage(activity.getString(R.string.mods_update_modpack_mod_warning));
            builder.setPositiveButton(action::run);
            builder.setNegativeButton(null);
            builder.create().show();
        } else {
            action.run();
        }
    }
}
