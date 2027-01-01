package org.koishi.launcher.h2co3.ui.account

import android.content.Context
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.koishi.launcher.h2co3.R
import org.koishi.launcher.h2co3.activity.H2CO3MainActivity
import org.koishi.launcher.h2co3.compose.dialog.H2ComposeDialog
import org.koishi.launcher.h2co3.game.TexturesLoader.getDefaultSkin
import org.koishi.launcher.h2co3core.auth.offline.OfflineAccount
import org.koishi.launcher.h2co3core.auth.offline.Skin
import org.koishi.launcher.h2co3core.auth.yggdrasil.TextureModel
import org.koishi.launcher.h2co3core.task.Schedulers
import org.koishi.launcher.h2co3core.task.Task
import org.koishi.launcher.h2co3core.util.Logging
import org.koishi.launcher.h2co3core.util.StringUtils
import org.koishi.launcher.h2co3library.R as UiKitR
import org.koishi.launcher.h2co3library.browser.FileBrowser
import org.koishi.launcher.h2co3library.browser.options.LibMode
import org.koishi.launcher.h2co3library.browser.options.SelectionMode
import org.koishi.launcher.h2co3library.skin.SkinCanvas
import org.koishi.launcher.h2co3library.skin.SkinRenderer
import java.util.logging.Level

/**
 * Pure Compose skin editor replacing the legacy XML form dialog.
 * Keeps the 3D GL preview (SkinCanvas + SkinRenderer) via AndroidView and
 * refreshes the preview automatically when skin type, local paths or CSL URL change.
 */
class OfflineAccountSkinDialog(
    context: Context,
    private val account: OfflineAccount
) : H2ComposeDialog(context) {

    private val skinRenderer: SkinRenderer = SkinRenderer(context)

    init {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        window.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.MATCH_PARENT)

        val initialSkin = account.skin
        val initType = initialSkin?.type ?: Skin.Type.DEFAULT
        val initSkinPath = initialSkin?.localSkinPath ?: ""
        val initCapePath = initialSkin?.localCapePath ?: ""
        val initCslUrl = initialSkin?.cslApi ?: ""

        setDialogContent {
            OfflineSkinEditorContent(
                initialType = initType,
                initialSkinPath = initSkinPath,
                initialCapePath = initCapePath,
                initialCslUrl = initCslUrl,
                skinRenderer = skinRenderer,
                onRenderPreview = { type, cslUrl, skinPath, capePath ->
                    val skin = Skin(
                        type,
                        cslUrl.ifEmpty { "" },
                        null,
                        if (StringUtils.isBlank(skinPath)) null else skinPath,
                        if (StringUtils.isBlank(capePath)) null else capePath
                    )
                    skin.load(account.username).whenComplete(
                        Schedulers.androidUIThread(),
                        Task.FinalizedCallbackWithResult<Skin.LoadedSkin> { result, exception ->
                            if (exception != null) {
                                Logging.LOG.log(Level.WARNING, "Failed to load skin", exception)
                                Toast.makeText(context, R.string.message_failed, Toast.LENGTH_SHORT).show()
                            } else {
                                val defaultSkin = getDefaultSkin(TextureModel.detectUUID(account.getUUID())).image()
                                if (result == null || (result.skin == null && result.cape == null)) {
                                    skinRenderer.setTexture(defaultSkin, null)
                                } else {
                                    skinRenderer.setTexture(
                                        if (result.skin != null) result.skin.image else defaultSkin,
                                        if (result.cape != null) result.cape.image else null
                                    )
                                }
                            }
                        }
                    ).start()
                },
                onPickSkin = { onPicked -> pickLocalFile(context, onPicked) },
                onPickCape = { onPicked -> pickLocalFile(context, onPicked) },
                onConfirm = { type, cslUrl, skinPath, capePath ->
                    account.skin = Skin(
                        type,
                        cslUrl.ifEmpty { "" },
                        null,
                        if (StringUtils.isBlank(skinPath)) null else skinPath,
                        if (StringUtils.isBlank(capePath)) null else capePath
                    )
                    AccountActions.refreshAvatar(account)
                    dismiss()
                },
                onCancel = { dismiss() }
            )
        }
    }

    private fun pickLocalFile(context: Context, onPicked: (String) -> Unit) {
        val builder = FileBrowser.Builder(context)
        builder.setLibMode(LibMode.FILE_CHOOSER)
        builder.setSelectionMode(SelectionMode.SINGLE_SELECTION)
        builder.setSuffix(arrayListOf(".png"))
        builder.setExternalFileImport(false)
        builder.create().browse(H2CO3MainActivity.getInstance(), { paths ->
            if (paths.isNotEmpty()) onPicked(paths[0])
        })
    }
}

@Composable
private fun OfflineSkinEditorContent(
    initialType: Skin.Type,
    initialSkinPath: String,
    initialCapePath: String,
    initialCslUrl: String,
    skinRenderer: SkinRenderer,
    onRenderPreview: (Skin.Type, String, String, String) -> Unit,
    onPickSkin: ((String) -> Unit) -> Unit,
    onPickCape: ((String) -> Unit) -> Unit,
    onConfirm: (Skin.Type, String, String, String) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var selectedType by remember { mutableStateOf(initialType) }
    var skinPath by remember { mutableStateOf(initialSkinPath) }
    var capePath by remember { mutableStateOf(initialCapePath) }
    var cslUrl by remember { mutableStateOf(initialCslUrl) }

    val skinCanvas = remember { SkinCanvas(context).apply { setRenderer(skinRenderer, 5f) } }

    DisposableEffect(skinCanvas) {
        onDispose {
            runCatching { skinCanvas.onPause() }
        }
    }

    LaunchedEffect(selectedType, cslUrl, skinPath, capePath) {
        onRenderPreview(selectedType, cslUrl, skinPath, capePath)
    }

    val options = listOf(
        Skin.Type.DEFAULT to stringResource(R.string.account_skin_type_default),
        Skin.Type.STEVE to stringResource(R.string.account_skin_type_steve),
        Skin.Type.ALEX to stringResource(R.string.account_skin_type_alex),
        Skin.Type.LOCAL_FILE to stringResource(R.string.account_skin_type_local_file),
        Skin.Type.CUSTOM_SKIN_LOADER_API to stringResource(R.string.account_skin_type_csl_api)
    )

    Column(
        modifier = Modifier
            .widthIn(min = 560.dp)
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.account_skin),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(Modifier.size(10.dp))

        val previewSize = ((LocalConfiguration.current.screenHeightDp - 190).coerceIn(180, 300)).dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AndroidView(
                factory = { skinCanvas },
                modifier = Modifier.size(previewSize)
            )

            Column(
                modifier = Modifier
                    .width(240.dp)
                    .heightIn(max = previewSize)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEach { (type, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedType = type }
                    ) {
                        RadioButton(selected = selectedType == type, onClick = { selectedType = type })
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (selectedType == Skin.Type.LOCAL_FILE) {
                    Spacer(Modifier.size(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.account_skin),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Image(
                            painter = painterResource(id = R.drawable.ic_baseline_edit_24),
                            contentDescription = stringResource(R.string.account_skin),
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { onPickSkin { picked -> skinPath = picked } }
                                .padding(2.dp)
                        )
                    }
                    Text(
                        text = skinPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(8.dp)
                    )

                    Spacer(Modifier.size(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.account_cape),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Image(
                            painter = painterResource(id = R.drawable.ic_baseline_edit_24),
                            contentDescription = stringResource(R.string.account_cape),
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { onPickCape { picked -> capePath = picked } }
                                .padding(2.dp)
                        )
                    }
                    Text(
                        text = capePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(8.dp)
                    )
                }

                if (selectedType == Skin.Type.CUSTOM_SKIN_LOADER_API) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.account_skin_type_csl_api_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(10.dp)
                    )
                    OutlinedTextField(
                        value = cslUrl,
                        onValueChange = { cslUrl = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.account_skin_type_csl_api_location_hint),
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.size(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Button(onClick = { onConfirm(selectedType, cslUrl, skinPath, capePath) }) {
                Text(stringResource(UiKitR.string.dialog_positive))
            }
            OutlinedButton(onClick = onCancel) {
                Text(stringResource(UiKitR.string.dialog_negative))
            }
        }
    }
}
