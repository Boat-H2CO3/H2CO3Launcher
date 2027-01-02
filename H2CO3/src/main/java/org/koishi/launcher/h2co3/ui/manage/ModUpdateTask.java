package org.koishi.launcher.h2co3.ui.manage;

import org.koishi.launcher.h2co3core.mod.LocalModFile;
import org.koishi.launcher.h2co3core.mod.ModManager;
import org.koishi.launcher.h2co3core.mod.RemoteMod;


import org.koishi.launcher.h2co3core.task.FileDownloadTask;
import org.koishi.launcher.h2co3core.task.Schedulers;
import org.koishi.launcher.h2co3core.task.Task;
import org.koishi.launcher.h2co3core.util.Pair;

import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

class ModUpdateTask extends Task<Void> {
    private final Collection<Task<?>> dependents;
    private final List<LocalModFile> failedMods = new ArrayList<>();

    ModUpdateTask(ModManager modManager, List<Pair<LocalModFile, RemoteMod.Version>> mods) {
        setStage("mods.check_updates.update");
        getProperties().put("total", mods.size());

        this.dependents = new ArrayList<>();
        for (Pair<LocalModFile, RemoteMod.Version> mod : mods) {
            LocalModFile local = mod.getKey();
            RemoteMod.Version remote = mod.getValue();
            boolean isDisabled = local.getModManager().isDisabled(local.getFile());

            dependents.add(Task
                    .runAsync(Schedulers.androidUIThread(), () -> local.setOld(true))
                    .thenComposeAsync(() -> {
                        String fileName = remote.getFile().getFilename();
                        if (isDisabled)
                            fileName += ModManager.DISABLED_EXTENSION;

                        FileDownloadTask task = new FileDownloadTask(
                                new URL(remote.getFile().getUrl()),
                                modManager.getModsDirectory().resolve(fileName).toFile());

                        task.setName(remote.getName());
                        return task;
                    })
                    .whenComplete(Schedulers.androidUIThread(), exception -> {
                        if (exception != null) {
                            // restore state if failed
                            local.setOld(false);
                            if (isDisabled)
                                local.disable();
                            failedMods.add(local);
                        }
                    })
                    .withCounter("mods.check_updates.update"));
        }
    }

    public List<LocalModFile> getFailedMods() {
        return failedMods;
    }

    @Override
    public Collection<Task<?>> getDependents() {
        return dependents;
    }

    @Override
    public boolean doPreExecute() {
        return true;
    }

    @Override
    public void preExecute() {
        notifyPropertiesChanged();
    }

    @Override
    public boolean isRelyingOnDependents() {
        return false;
    }

    @Override
    public void execute() throws Exception {
        if (!isDependentsSucceeded())
            throw getException();
    }
}
