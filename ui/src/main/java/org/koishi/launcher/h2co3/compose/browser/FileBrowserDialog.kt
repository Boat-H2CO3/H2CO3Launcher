package org.koishi.launcher.h2co3.compose.browser

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Environment
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.FileOperator
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import java.io.File
import java.nio.file.Path
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class BrowserEntry(
    val file: File,
    val description: String
)

private data class BrowserListState(
    val loading: Boolean = true,
    val entries: List<BrowserEntry> = emptyList(),
    val failed: Boolean = false
)

/**
 * Entry bridge used by FileBrowser.browse(...) to show the Compose file
 * browser inside a compose-tree Dialog window on the given Activity.
 */
object FileBrowserDialogLauncher {

    @JvmStatic
    fun show(activity: Activity, config: FileBrowser, listener: FileBrowser.OnFilesSelectedListener?, onCancel: Runnable? = null) {
        val dialog = object : H2ComposeDialog(activity) {
            init {
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                setDialogContent {
                    FileBrowserScreen(
                        config = config,
                        onClose = {
                            dismiss()
                            onCancel?.run()
                        },
                        onSelected = { paths ->
                            dismiss()
                            listener?.onSelected(paths)
                        }
                    )
                }
            }
        }
        dialog.show()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileBrowserScreen(
    config: FileBrowser,
    onClose: () -> Unit,
    onSelected: (ArrayList<String>) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val externalRoot = remember { Environment.getExternalStorageDirectory().absolutePath }

    var currentPath by remember {
        mutableStateOf(resolveInitialDir(config.initDir))
    }
    var selectedFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var shareTarget by remember { mutableStateOf<File?>(null) }
    var refreshTick by remember { mutableStateOf(0) }

    fun enterDirectory(path: Path) {
        if (config.libMode == LibMode.FOLDER_CHOOSER && !selectedFiles.contains(path.toString())) {
            selectedFiles = listOf(path.toString())
        }
        currentPath = path
        refreshTick++
    }

    fun goUpOrClose() {
        val parent = currentPath.parent
        if (parent != null && currentPath.toString() != externalRoot) {
            enterDirectory(parent)
        } else {
            onClose()
        }
    }

    BackHandler(enabled = true) { goUpOrClose() }

    val externalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val uris = ArrayList<String>()
            val clip: ClipData? = data.clipData
            if (clip != null && clip.itemCount > 0) {
                for (i in 0 until clip.itemCount) {
                    val uri = clip.getItemAt(i)?.uri
                    if (uri != null) uris.add(uri.toString())
                }
            } else if (data.data != null) {
                uris.add(data.data!!.toString())
            }
            if (uris.isNotEmpty()) {
                onSelected(uris)
            }
        }
    }

    // Directory IO and size/date stat run off the main thread instead of inside composition.
    val listState by produceState(
        BrowserListState(loading = true),
        currentPath,
        refreshTick,
        config.libMode,
        config.suffix
    ) {
        value = BrowserListState(loading = true)
        val next = withContext(Dispatchers.IO) {
            val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            runCatching {
                FileOperator.getFileList(currentPath, config).map { file ->
                    BrowserEntry(file = file, description = buildDescription(file, formatter))
                }
            }
        }
        value = next.fold(
            onSuccess = { BrowserListState(loading = false, entries = it, failed = false) },
            onFailure = { BrowserListState(loading = false, entries = emptyList(), failed = true) }
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.title ?: stringResource(R.string.file_browser_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    val modeLabel = when (config.libMode) {
                        LibMode.FILE_CHOOSER -> stringResource(R.string.file_browser_mode_file)
                        LibMode.FOLDER_CHOOSER -> stringResource(R.string.file_browser_mode_folder)
                        else -> stringResource(R.string.file_browser_mode_browse)
                    }
                    val selLabel = if (config.selectionMode == SelectionMode.SINGLE_SELECTION) {
                        stringResource(R.string.file_browser_selection_simple)
                    } else {
                        stringResource(R.string.file_browser_selection_multiple)
                    }
                    Text(
                        text = "${stringResource(R.string.file_browser_mode)} $modeLabel  ·  ${stringResource(R.string.file_browser_selection)} $selLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { goUpOrClose() },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.file_browser_back), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.width(4.dp))
                TextButton(
                    onClick = onClose,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.file_browser_close), textAlign = TextAlign.Center)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Current path & quick actions (always visible, never scrolled away by the file list)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = currentPath.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { enterDirectory(Environment.getExternalStorageDirectory().toPath()) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.file_browser_shared), textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = {
                            val externalCache = context.getExternalCacheDir()
                            val privateDir = externalCache?.parentFile
                            if (privateDir != null) {
                                enterDirectory(privateDir.toPath())
                            } else {
                                Toast.makeText(context, R.string.file_browser_private_alert, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.file_browser_private), textAlign = TextAlign.Center)
                    }
                    if (config.libMode == LibMode.FILE_BROWSER && config.isExternalSelection) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val target = if (currentPath.toFile().absolutePath == externalRoot) {
                                        currentPath.resolve("H2CO3Launcher").toFile()
                                    } else {
                                        currentPath.toFile()
                                    }
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        context.getString(R.string.file_browser_provider),
                                        target
                                    )
                                    val intent = Intent(Intent.ACTION_SEND)
                                    intent.setDataAndType(uri, "*/*")
                                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                                    context.startActivity(
                                        Intent.createChooser(intent, context.getString(R.string.file_browser_open_external))
                                    )
                                }.onFailure {
                                    Toast.makeText(context, it.message ?: "", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.file_browser_open_external), textAlign = TextAlign.Center)
                        }
                    }
                    if (config.libMode == LibMode.FILE_CHOOSER &&
                        config.isExternalSelection &&
                        config.isExternalFileImport
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_GET_CONTENT)
                                intent.addCategory(Intent.CATEGORY_OPENABLE)
                                intent.type = "*/*"
                                intent.putExtra(
                                    Intent.EXTRA_ALLOW_MULTIPLE,
                                    config.selectionMode == SelectionMode.MULTIPLE_SELECTION
                                )
                                runCatching { externalLauncher.launch(intent) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.file_browser_select_external), textAlign = TextAlign.Center)
                        }
                    }
                    Button(
                        onClick = {
                            if (selectedFiles.isEmpty() && config.libMode != LibMode.FILE_BROWSER) {
                                Toast.makeText(context, R.string.file_browser_positive_alert, Toast.LENGTH_SHORT).show()
                            } else {
                                onSelected(ArrayList(selectedFiles))
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.file_browser_positive), textAlign = TextAlign.Center)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // File list owns the remaining height via weight(1f); no unbounded/fillMaxSize overflow.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    listState.loading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    listState.failed -> {
                        Text(
                            text = stringResource(R.string.file_browser_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }
                    listState.entries.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.file_browser_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }
                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(listState.entries, key = { it.file.absolutePath }) { entry ->
                                val file = entry.file
                                val absPath = file.absolutePath
                                val isSelected = selectedFiles.contains(absPath)
                                FileRowItem(
                                    file = file,
                                    isSelected = isSelected,
                                    description = entry.description,
                                    onClick = {
                                        if (file.isDirectory) {
                                            enterDirectory(file.toPath())
                                        }
                                        if (config.libMode != LibMode.FILE_BROWSER &&
                                            config.libMode != LibMode.FOLDER_CHOOSER &&
                                            file.isFile
                                        ) {
                                            selectedFiles = if (selectedFiles.contains(absPath)) {
                                                selectedFiles.filterNot { it == absPath }
                                            } else {
                                                if (config.selectionMode == SelectionMode.SINGLE_SELECTION) {
                                                    listOf(absPath)
                                                } else {
                                                    selectedFiles + absPath
                                                }
                                            }
                                        }
                                    },
                                    onLongClick = {
                                        if (file.isFile) shareTarget = file
                                    }
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val targetFile = shareTarget
    if (targetFile != null) {
        AlertDialog(
            onDismissRequest = { shareTarget = null },
            modifier = Modifier.widthIn(min = 280.dp, max = 440.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = { Text(stringResource(R.string.file_browser_share_title)) },
            text = { Text(stringResource(R.string.file_browser_share_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        shareTarget = null
                        runCatching {
                            val uri = FileProvider.getUriForFile(
                                context,
                                context.getString(R.string.file_browser_provider),
                                targetFile
                            )
                            val intent = Intent(Intent.ACTION_SEND)
                            intent.type = "*/*"
                            intent.putExtra(Intent.EXTRA_STREAM, uri)
                            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(
                                Intent.createChooser(intent, context.getString(R.string.file_browser_share_title))
                            )
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.dialog_positive))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { shareTarget = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.dialog_negative))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRowItem(
    file: File,
    isSelected: Boolean,
    description: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(
                    id = if (file.isFile) R.drawable.ic_baseline_file_24 else R.drawable.ic_baseline_folder_24
                ),
                contentDescription = null,
                colorFilter = ColorFilter.tint(
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun resolveInitialDir(initDir: String?): Path {
    val fallback = Environment.getExternalStorageDirectory()
    if (initDir.isNullOrBlank()) return fallback.toPath()
    return runCatching {
        val f = File(initDir)
        when {
            f.isDirectory -> f.toPath()
            f.parentFile != null && f.parentFile.isDirectory -> f.parentFile.toPath()
            else -> fallback.toPath()
        }
    }.getOrDefault(fallback.toPath())
}

private fun buildDescription(file: File, formatter: SimpleDateFormat): String {
    val timeStr = runCatching {
        formatter.format(Date(org.apache.commons.io.FileUtils.lastModified(file!!)))
    }.getOrDefault("Unknown")
    return if (file.isFile) {
        val size = runCatching { org.apache.commons.io.FileUtils.byteCountToDisplaySize(org.apache.commons.io.FileUtils.sizeOf(file!!)) }.getOrDefault("")
        "$timeStr    $size"
    } else {
        timeStr
    }
}
