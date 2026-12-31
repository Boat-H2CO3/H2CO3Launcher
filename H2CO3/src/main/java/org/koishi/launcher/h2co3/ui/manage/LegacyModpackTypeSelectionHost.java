package org.koishi.launcher.h2co3.ui.manage;

import org.koishi.launcher.h2co3.R;
import org.koishi.launcher.h2co3.manage.ModpackTypeSelectionHost;
import org.koishi.launcher.h2co3.setting.Profile;
import org.koishi.launcher.h2co3.ui.PageManager;
import org.koishi.launcher.h2co3core.mod.ModpackExportInfo;
import org.koishi.launcher.h2co3core.mod.mcbbs.McbbsModpackExportTask;
import org.koishi.launcher.h2co3core.mod.multimc.MultiMCModpackExportTask;
import org.koishi.launcher.h2co3core.mod.server.ServerModpackExportTask;
import org.koishi.launcher.h2co3library.component.BaseActivity;
import org.koishi.launcher.h2co3library.component.view.H2CO3LauncherUILayout;

/**
 * App-side host for the Compose modpack export type selection page.
 */
public class LegacyModpackTypeSelectionHost implements ModpackTypeSelectionHost {

    private final BaseActivity activity;
    private final H2CO3LauncherUILayout parent;
    private final Profile profile;
    private final String version;

    public LegacyModpackTypeSelectionHost(BaseActivity activity, H2CO3LauncherUILayout parent, Profile profile, String version) {
        this.activity = activity;
        this.parent = parent;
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
        ModpackInfoPage page = new ModpackInfoPage(activity, PageManager.PAGE_ID_TEMP, parent, R.layout.page_modpack_info, profile, version, type, options);
        ManagePageManager.getInstance().showTempPage(page);
    }
}
