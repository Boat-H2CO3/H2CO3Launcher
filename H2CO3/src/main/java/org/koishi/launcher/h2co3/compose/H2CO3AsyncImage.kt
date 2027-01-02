package org.koishi.launcher.h2co3.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest

/**
 * Compose-native image component backed by Coil, replacing legacy
 * AndroidView + ImageView + Glide bridges. Supports Drawable and String/Uri
 * models, optional retry keys and state callbacks.
 */
@Composable
fun H2CO3AsyncImage(
    model: Any?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center,
    retryKey: Any? = null,
    onState: ((AsyncImagePainter.State) -> Unit)? = null
) {
    val context = LocalContext.current
    val resolvedModel: Any? = if (retryKey != null && model != null) {
        ImageRequest.Builder(context)
            .data(model)
            .memoryCacheKey("$model#$retryKey")
            .build()
    } else {
        model
    }
    AsyncImage(
        model = resolvedModel,
        contentDescription = contentDescription,
        modifier = modifier,
        alignment = alignment,
        contentScale = contentScale,
        transform = { it },
        onState = onState
    )
}
