package org.koishi.launcher.h2co3.ui.manage;

import static org.koishi.launcher.h2co3.setting.ConfigHolder.config;

import android.app.Activity;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ModpackInfoHost;
import org.koishi.launcher.h2co3.setting.Accounts;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.setting.VersionSetting;
import org.koishi.launcher.h2co3.ui.PageManager;
import org.koishi.launcher.h2co3.util.RequestCodes;
import org.koishi.launcher.h2co3core.auth.Account;
import org.koishi.launcher.h2co3core.auth.authlibinjector.AuthlibInjectorServer;
import org.koishi.launcher.h2co3core.mod.ModAdviser;
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo;
import org.koishi.launcher.h2co3library.browser.FileBrowser;
import org.koishi.launcher.h2co3library.browser.options.LibMode;
import org.koishi.launcher.h2co3library.browser.options.SelectionMode;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * App-side host for the Compose modpack export info form.
 */
public class LegacyModpackInfoHost implements ModpackInfoHost {

    private final BaseActivity activity;
    private final H2CO3LauncherUILayout parent;
    private final Profile profile;
    private final String version;
    private final String type;
    private final Map<String, String> serverUrls = new HashMap<>();

    public LegacyModpackInfoHost(BaseActivity activity, H2CO3LauncherUILayout parent, Profile profile, String version, String type) {
        this.activity = activity;
        this.parent = parent;
        this.profile = profile;
        this.version = version;
        this.type = type;
    }

    @Override
    public String getVersionName() {
        return version;
    }

    @Override
    public String getDefaultName() {
        return version;
    }

    @Override
    public String getDefaultAuthor() {
        return Optional.ofNullable(Accounts.getSelectedAccount()).map(Account::getUsername).orElse("");
    }

    @Override
    public String getDefaultVersion() {
        return "1.0";
    }

    @Override
    public int getInitialMinMemory() {
        VersionSetting versionSetting = profile.getRepository().getVersionSetting(version);
        return Optional.ofNullable(versionSetting.getMinMemory()).orElse(0);
    }

    @Override
    public String getInitialLaunchArguments() {
        return profile.getRepository().getVersionSetting(version).getMinecraftArgs();
    }

    @Override
    public String getInitialJavaArguments() {
        return profile.getRepository().getVersionSetting(version).getJavaArgs();
    }

    @Override
    public List<String> getAuthlibServerNames() {
        List<String> names = new ArrayList<>();
        names.add("");
        for (AuthlibInjectorServer server : config().getAuthlibInjectorServers()) {
            names.add(server.getName());
            serverUrls.put(server.getName(), server.getUrl());
        }
        return names;
    }

    @Override
    public String authlibServerUrl(String name) {
        return serverUrls.get(name);
    }

    @Override
    public void chooseFolder(OnFolderSelected onSelected) {
        FileBrowser.Builder builder = new FileBrowser.Builder(activity);
        builder.setLibMode(LibMode.FOLDER_CHOOSER);
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION);
        builder.create().browse(activity, RequestCodes.SELECT_EXPORT_FOLDER_CODE, (requestCode, resultCode, data) -> {
            if (requestCode == RequestCodes.SELECT_EXPORT_FOLDER_CODE && resultCode == Activity.RESULT_OK && data != null) {
                String selected = FileBrowser.getSelectedFiles(data).get(0);
                onSelected.onSelected(selected);
            }
        });
    }

    @Override
    public void openFileSelection(ModpackExportInfo exportInfo, File file) {
        ModpackFileSelectionPage page = new ModpackFileSelectionPage(
                activity, PageManager.PAGE_ID_TEMP, parent, R.layout.page_modpack_file,
                profile, version, type, ModAdviser::suggestMod, exportInfo, file);
        ManagePageManager.getInstance().showTempPage(page);
    }
}
