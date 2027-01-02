package org.koishi.launcher.h2co3.ui.manage

import org.koishi.launcher.h2co3core.mod.Datapack
import java.nio.file.Path

/**
 * One datapack row. [active] mirrors [Datapack.Pack.activeProperty] (checkbox),
 * [selected] is the bulk-action selection toggled by clicking the row.
 */
data class DatapackRow(
    val pack: Datapack.Pack,
    val title: String,
    val subtitle: String,
    val active: Boolean,
    val selected: Boolean
)

/**
 * Host bridge for datapack file picker, install progress dialog and the
 * remove-confirmation dialog.
 */
interface DatapackListHost {
    fun addDatapacks(worldDir: Path, onFinished: Runnable)
    fun confirmRemove(onConfirm: Runnable)
}
