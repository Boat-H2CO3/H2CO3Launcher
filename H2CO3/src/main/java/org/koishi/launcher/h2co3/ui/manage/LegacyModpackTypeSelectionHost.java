package org.koishi.launcher.h2co3.ui.manage;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionHost;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo;
import org.koishi.launcher.h2co3core.mod.mcbbs.McbbsModpackExportTask;
import org.koishi.launcher.h2co3core.mod.multimc.MultiMCModpackExportTask;
import org.koishi.launcher.h2co3core.mod.server.ServerModpackExportTask;
import org.koishi.launcher.h2co3library.component.BaseActivity;

/**
 * App-side host for the Compose modpack export type selection page.
 */
public class LegacyModpackTypeSelectionHost implements ModpackTypeSelectionHost {

    private final BaseActivity activity;
    private final Profile profile;
    private final String version;

    public LegacyModpackTypeSelectionHost(BaseActivity activity, Profile profile, String version) {
        this.activity = activity;
        this.profile = profile;
        this.version = version;
    }

    @Override
    public void openModpackInfo(String type) {
        ModpackExportInfo.Options options = null;
        switch (type) {
            case ModpackTypeSelectionPage.MODPACK_TYPE_MCBBS:
                options = McbbsModpackExportTask.OPTION;
                break;
            case ModpackTypeSelectionPage.MODPACK_TYPE_MULTIMC:
                options = MultiMCModpackExportTask.OPTION;
                break;
            case ModpackTypeSelectionPage.MODPACK_TYPE_SERVER:
                options = ServerModpackExportTask.OPTION;
                break;
            default:
                break;
        }
        ManageNavigator.showModpackInfo(profile, version, type, options);
    }
}
