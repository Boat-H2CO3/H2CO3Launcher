package org.koishi.launcher.h2co3.ui.download

import org.koishi.launcher.h2co3.util.AppEnv
import org.koishi.launcher.h2co3core.mod.ModLoaderType
import org.koishi.launcher.h2co3core.mod.RemoteMod
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

data class ModVersionItem(
    val version: RemoteMod.Version,
    val name: String,
    val tag: String,
    val date: String
)

/**
 * App-side navigation for the remote version list page: either open the
 * dependency/details page (mod downloads) or trigger the host's download flow.
 */
interface RemoteModVersionHost {
    fun selectVersion(version: RemoteMod.Version)
}

/**
 * Formats the remote mod versions passed in by the add-on details page.
 */
class RemoteModVersionController(
    private val host: RemoteModVersionHost,
    versions: List<RemoteMod.Version>
) {
    val items: List<ModVersionItem> = versions.map { version ->
        ModVersionItem(
            version = version,
            name = version.name,
            tag = tag(version),
            date = FORMATTER.format(version.datePublished)
        )
    }

    fun selectVersion(version: RemoteMod.Version) {
        host.selectVersion(version)
    }

    private fun tag(version: RemoteMod.Version): String {
        val builder = StringBuilder()
        when (version.versionType) {
            RemoteMod.VersionType.Beta, RemoteMod.VersionType.Alpha ->
                builder.append(AppEnv.getString("version_game_snapshot"))
            else ->
                builder.append(AppEnv.getString("version_game_release"))
        }
        for (loader in version.loaders) {
            when (loader) {
                ModLoaderType.FORGE -> builder.append("   ")
                    .append(AppEnv.getString("install_installer_forge"))
                ModLoaderType.NEO_FORGED -> builder.append("   ")
                    .append(AppEnv.getString("install_installer_neoforge"))
                ModLoaderType.FABRIC -> builder.append("   ")
                    .append(AppEnv.getString("install_installer_fabric"))
                ModLoaderType.LITE_LOADER -> builder.append("   ")
                    .append(AppEnv.getString("install_installer_liteloader"))
                ModLoaderType.QUILT -> builder.append("   ")
                    .append(AppEnv.getString("install_installer_quilt"))
                else -> {
                }
            }
        }
        return builder.toString()
    }

    companion object {
        @JvmField
        val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL)
            .withLocale(Locale.getDefault())
            .withZone(ZoneId.systemDefault())
    }
}
