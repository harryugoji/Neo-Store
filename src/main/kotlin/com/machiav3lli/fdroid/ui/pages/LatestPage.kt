package com.machiav3lli.fdroid.ui.pages

import android.annotation.SuppressLint
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.machiav3lli.fdroid.NeoActivity
import com.machiav3lli.fdroid.NeoApp
import com.machiav3lli.fdroid.R
import com.machiav3lli.fdroid.data.content.Preferences
import com.machiav3lli.fdroid.data.database.entity.Installed
import com.machiav3lli.fdroid.data.database.entity.Repository
import com.machiav3lli.fdroid.data.entity.DialogKey
import com.machiav3lli.fdroid.data.entity.ProductItem
import com.machiav3lli.fdroid.manager.network.createIconUri
import com.machiav3lli.fdroid.ui.components.NetworkImage
import com.machiav3lli.fdroid.ui.components.SortFilterChip
import com.machiav3lli.fdroid.ui.dialog.BaseDialog
import com.machiav3lli.fdroid.ui.dialog.KeyDialogUI
import com.machiav3lli.fdroid.ui.navigation.NavItem
import com.machiav3lli.fdroid.utils.extension.koinNeoViewModel
import com.machiav3lli.fdroid.utils.onLaunchClick
import com.machiav3lli.fdroid.viewmodels.LatestVM
import com.machiav3lli.fdroid.viewmodels.MainVM
import kotlin.math.abs

// Vibrant two-stop gradients used as the feature-card banner. The list data
// carries no screenshots, so each app gets a stable colour picked from its
// package name — reproducing the Play "For you" card hierarchy.
private val CARD_GRADIENTS = listOf(
    listOf(Color(0xFF3F7D53), Color(0xFF1C3F2E)),
    listOf(Color(0xFF3C5CB0), Color(0xFF1E2C57)),
    listOf(Color(0xFF7E4CB8), Color(0xFF3B2560)),
    listOf(Color(0xFFC1594E), Color(0xFF6E2A24)),
    listOf(Color(0xFF2C8C8C), Color(0xFF124747)),
    listOf(Color(0xFFB2802F), Color(0xFF61441A)),
    listOf(Color(0xFFB74B7A), Color(0xFF5F2340)),
)

private fun gradientFor(packageName: String): List<Color> =
    CARD_GRADIENTS[abs(packageName.hashCode()) % CARD_GRADIENTS.size]

@Composable
private fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}

@Composable
private fun BannerBadge(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

@Composable
private fun ActionPill(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 9.dp),
    )
}

/**
 * Google-Play-style feature card: a wide gradient banner featuring the app
 * icon, then an icon + name + status row with a pill action on the right.
 */
@Composable
private fun PlayFeatureCard(
    item: ProductItem,
    repo: Repository?,
    installed: Installed?,
    badge: String?,
    modifier: Modifier = Modifier,
    onOpen: (ProductItem) -> Unit,
    onAction: (ProductItem) -> Unit,
) {
    val iconPair = remember(item, repo) {
        createIconUri(item.icon, repo?.address, repo?.authentication)
    }
    val gradient = remember(item.packageName) { gradientFor(item.packageName) }

    val isInstalled = item.installedVersion.isNotEmpty()
    val statusText = when {
        item.canUpdate -> "Update available"
        isInstalled    -> "Installed"
        else           -> item.developer.ifBlank { item.summary }.ifBlank { "Version ${item.version}" }
    }
    val actionLabel = when {
        item.canUpdate                 -> "Update"
        isInstalled && item.launchable -> "Open"
        isInstalled                    -> "Installed"
        else                           -> "Install"
    }
    val actionIsInstall = item.canUpdate || !isInstalled

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable { onOpen(item) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(Brush.linearGradient(gradient)),
        ) {
            NetworkImage(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(76.dp),
                data = iconPair.first,
                fallbackData = iconPair.second,
                shape = RoundedCornerShape(18.dp),
            )
            if (badge != null) {
                Box(modifier = Modifier.padding(12.dp)) {
                    BannerBadge(badge)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetworkImage(
                modifier = Modifier.size(44.dp),
                data = iconPair.first,
                fallbackData = iconPair.second,
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            ActionPill(label = actionLabel) {
                if (actionIsInstall) onAction(item) else onOpen(item)
            }
        }
    }
}

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LatestPage(
    viewModel: LatestVM = koinNeoViewModel(),
    mainVM: MainVM = koinNeoViewModel(),
) {
    val context = LocalContext.current
    val neoActivity = LocalActivity.current as NeoActivity
    val scope = rememberCoroutineScope()

    val pageState by viewModel.pageState.collectAsStateWithLifecycle()
    val dataState by mainVM.dataState.collectAsStateWithLifecycle()

    val openDialog = remember { mutableStateOf(false) }
    val dialogKey: MutableState<DialogKey?> = remember { mutableStateOf(null) }
    val notModifiedSortFilter by remember(pageState.sortFilter) {
        derivedStateOf {
            Preferences[Preferences.Key.SortOrderAscendingLatest] == Preferences.Key.SortOrderAscendingLatest.default.value &&
                    Preferences[Preferences.Key.ReposFilterLatest] == Preferences.Key.ReposFilterLatest.default.value &&
                    Preferences[Preferences.Key.CategoriesFilterLatest] == Preferences.Key.CategoriesFilterLatest.default.value &&
                    Preferences[Preferences.Key.LicensesFilterLatest] == Preferences.Key.LicensesFilterLatest.default.value &&
                    Preferences[Preferences.Key.AntifeaturesFilterLatest] == Preferences.Key.AntifeaturesFilterLatest.default.value &&
                    Preferences[Preferences.Key.TargetSDKLatest] == Preferences.Key.TargetSDKLatest.default.value &&
                    Preferences[Preferences.Key.MinSDKLatest] == Preferences.Key.MinSDKLatest.default.value
        }
    }

    LaunchedEffect(Unit) {
        Preferences.addPreferencesChangeListener {
            when (it) {
                Preferences.Key.ReposFilterLatest,
                Preferences.Key.CategoriesFilterLatest,
                Preferences.Key.AntifeaturesFilterLatest,
                Preferences.Key.LicensesFilterLatest,
                Preferences.Key.SortOrderLatest,
                Preferences.Key.SortOrderAscendingLatest,
                Preferences.Key.TargetSDKLatest,
                Preferences.Key.MinSDKLatest,
                    -> viewModel.setSortFilter(
                    listOf(
                        Preferences[Preferences.Key.ReposFilterLatest],
                        Preferences[Preferences.Key.CategoriesFilterLatest],
                        Preferences[Preferences.Key.AntifeaturesFilterLatest],
                        Preferences[Preferences.Key.LicensesFilterLatest],
                        Preferences[Preferences.Key.SortOrderLatest],
                        Preferences[Preferences.Key.SortOrderAscendingLatest],
                        Preferences[Preferences.Key.TargetSDKLatest],
                        Preferences[Preferences.Key.MinSDKLatest],
                    ).toString()
                )

                else -> {}
            }
        }
    }

    // Start an install (gated by the optional download-confirm dialog).
    val startInstall: (ProductItem) -> Unit = { item ->
        val installFun = { NeoApp.wm.install(Pair(item.packageName, item.repositoryId)) }
        if (Preferences[Preferences.Key.DownloadShowDialog]) {
            dialogKey.value = DialogKey.Download(item.name, installFun)
            openDialog.value = true
        } else installFun()
    }
    // Launch an installed app (falls back to install when not yet installed).
    val startOpen: (ProductItem) -> Unit = { item ->
        val installedItem = pageState.installedMap[item.packageName]
        if (installedItem != null && installedItem.launcherActivities.isNotEmpty())
            context.onLaunchClick(installedItem, neoActivity.supportFragmentManager)
        else startInstall(item)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!Preferences[Preferences.Key.HideNewApps] && pageState.newProducts.isNotEmpty()) {
            item(key = "featuredTitle") {
                SectionTitle(text = "For you")
            }
            item(key = "featuredPager") {
                val pagerState = rememberPagerState { pageState.newProducts.size }
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(start = 16.dp, end = 44.dp),
                    pageSpacing = 12.dp,
                ) { page ->
                    val item = pageState.newProducts[page]
                    PlayFeatureCard(
                        item = item,
                        repo = dataState.reposMap[item.repositoryId],
                        installed = pageState.installedMap[item.packageName],
                        badge = "New",
                        onOpen = startOpen,
                        onAction = startInstall,
                    )
                }
            }
        }

        item(key = "updatedTitle") {
            SectionTitle(text = stringResource(id = R.string.recently_updated)) {
                SortFilterChip(notModified = notModifiedSortFilter) {
                    neoActivity.navigateSortFilterSheet(NavItem.Latest)
                }
            }
        }
        items(
            items = pageState.updatedProducts,
            key = { it.packageName },
        ) { item ->
            PlayFeatureCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                item = item,
                repo = dataState.reposMap[item.repositoryId],
                installed = pageState.installedMap[item.packageName],
                badge = if (item.canUpdate) "Update available" else null,
                onOpen = startOpen,
                onAction = startInstall,
            )
        }
    }

    if (openDialog.value) {
        BaseDialog(openDialogCustom = openDialog) {
            when (dialogKey.value) {
                is DialogKey.Download -> KeyDialogUI(
                    key = dialogKey.value,
                    openDialog = openDialog,
                    primaryAction = {
                        if (Preferences[Preferences.Key.ActionLockDialog] != Preferences.ActionLock.None)
                            neoActivity.launchLockPrompt {
                                (dialogKey.value as DialogKey.Download).action()
                                openDialog.value = false
                            }
                        else {
                            (dialogKey.value as DialogKey.Download).action()
                            openDialog.value = false
                        }
                    },
                    onDismiss = {
                        dialogKey.value = null
                        openDialog.value = false
                    }
                )

                else                  -> {}
            }
        }
    }
}
