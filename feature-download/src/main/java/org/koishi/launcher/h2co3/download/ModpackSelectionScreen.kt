package org.koishi.launcher.h2co3.download

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import org.koishi.launcher.h2co3.feature.download.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun ModpackSelectionScreen(
    onChooseLocal: () -> Unit,
    onChooseRemote: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ModpackSelectionItem(
            label = AppEnv.getString("modpack_choose_local"),
            onClick = onChooseLocal
        )
        ModpackSelectionItem(
            label = AppEnv.getString("modpack_choose_remote"),
            onClick = onChooseRemote
        )
    }
}

@Composable
private fun ModpackSelectionItem(
    label: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label)
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                painter = painterResource(R.drawable.feature_download_ic_arrow_forward),
                contentDescription = null
            )
        }
    }
}
