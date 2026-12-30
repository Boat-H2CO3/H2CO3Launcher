package org.koishi.launcher.h2co3.welcome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koishi.launcher.h2co3.feature.welcome.R
import org.koishi.launcher.h2co3core.util.io.IOUtils
import java.io.IOException

@Composable
fun EulaScreen(
    busy: Boolean,
    onAgree: () -> Unit
) {
    val context = LocalContext.current
    var eulaText by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val content = withContext(Dispatchers.IO) {
            try {
                IOUtils.readFullyAsString(context.assets.open("eula.txt"))
            } catch (e: IOException) {
                null
            }
        }
        eulaText = content ?: context.getString(R.string.splash_eula_error)
        loading = false
    }

    WelcomeScaffold(
        title = stringResource(R.string.splash_eula_next),
        progress = 2,
        nextEnabled = !loading && !busy,
        onNext = onAgree
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .width(50.dp)
                        .align(Alignment.Center)
                )
            } else {
                Text(
                    text = eulaText.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                )
            }
        }
    }
}
