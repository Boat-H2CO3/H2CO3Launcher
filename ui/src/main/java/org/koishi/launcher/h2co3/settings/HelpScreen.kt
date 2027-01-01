package org.koishi.launcher.h2co3.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koishi.launcher.h2co3.ui.R
import org.koishi.launcher.h2co3.util.AppEnv

@Composable
fun HelpScreen(
    controller: HelpController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        controller.loadIfNeeded()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val sideBySide = maxWidth >= 600.dp
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 1400.dp)
                .fillMaxSize()
        ) {
            val categoriesPane: @Composable (Modifier, Boolean) -> Unit = { paneModifier, compact ->
                Column(modifier = paneModifier) {
                    Text(
                        text = AppEnv.getString("help_category"),
                        fontSize = 12.sp,
                        maxLines = 2,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    if (!controller.loading && !controller.failed) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 6.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)
                        ) {
                            itemsIndexed(
                                controller.categories,
                                key = { index, category -> "${category.displayName(context)}|$index" }
                            ) { _, category ->
                                val selected = category === controller.selectedCategory
                                Text(
                                    text = category.displayName(context),
                                    fontSize = 14.sp,
                                    maxLines = 3,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .clickable { controller.selectCategory(category) }
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (compact) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { controller.refresh() },
                                enabled = !controller.loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(AppEnv.getString("action_refresh"), textAlign = TextAlign.Center)
                            }
                            Button(
                                onClick = { controller.openWebsite() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(AppEnv.getString("help_website"), textAlign = TextAlign.Center)
                            }
                        }
                    } else {
                        Button(
                            onClick = { controller.refresh() },
                            enabled = !controller.loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(AppEnv.getString("action_refresh"), textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = { controller.openWebsite() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(AppEnv.getString("help_website"), textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            val articlesPane: @Composable (Modifier) -> Unit = { paneModifier ->
                Box(modifier = paneModifier) {
                    when {
                        controller.loading -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        controller.failed -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                IconButton(
                                    onClick = { controller.refresh() },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.feature_settings_ic_refresh),
                                        contentDescription = AppEnv.getString("action_refresh")
                                    )
                                }
                                Text(
                                    text = AppEnv.getString("action_refresh"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        controller.articles.isEmpty() -> {
                            Text(
                                text = stringResource(R.string.ui_state_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    controller.articles,
                                    key = { index, item -> "${item.path}|${item.title}|$index" }
                                ) { _, article ->
                                    ArticleRow(
                                        item = article,
                                        onClick = { controller.openArticle(article) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (sideBySide) {
                Row(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    categoriesPane(
                        Modifier
                            .weight(0.3f)
                            .widthIn(min = 150.dp, max = 280.dp)
                            .fillMaxHeight(),
                        false
                    )
                    Spacer(Modifier.width(10.dp))
                    articlesPane(
                        Modifier
                            .weight(0.7f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    categoriesPane(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp),
                        true
                    )
                    Spacer(Modifier.height(6.dp))
                    articlesPane(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ArticleRow(
    item: DocItem,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title.orEmpty(),
                    fontSize = 14.sp,
                    maxLines = 2,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (item.subtitle.orEmpty().isNotEmpty()) {
                    Text(
                        text = item.subtitle.orEmpty(),
                        fontSize = 12.sp,
                        maxLines = 3,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                painter = painterResource(R.drawable.feature_settings_ic_jump),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
