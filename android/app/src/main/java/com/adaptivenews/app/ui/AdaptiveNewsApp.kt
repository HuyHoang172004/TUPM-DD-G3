package com.adaptivenews.app.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size
import com.adaptivenews.app.core.contract.AnimationLevel
import com.adaptivenews.app.core.contract.ArticleSummary
import com.adaptivenews.app.core.contract.Mode
import com.adaptivenews.app.core.contract.Policy
import com.adaptivenews.app.core.contract.Variant
import com.adaptivenews.app.data.NewsImageUrls
import com.adaptivenews.app.telemetry.ImageLoadInfo
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AdaptiveNewsApp(
    viewModel: AppViewModel,
    onVariantSelected: (Variant) -> Unit,
    onExport: () -> Unit,
    onResetImageCache: () -> Unit,
    onResetAllData: () -> Unit,
) {
    val screen by viewModel.screen.collectAsState()
    val policy by viewModel.controller.policy.collectAsState()
    val diagnostics by viewModel.controller.diagnostics.collectAsState()
    val stats by viewModel.metrics.stats.collectAsState()
    val hudEnabled by viewModel.hudEnabled.collectAsState()
    val selectedHudMethod by viewModel.selectedHudMethod.collectAsState()
    val demoSlow3g by viewModel.demoSlow3g.collectAsState()
    val context = LocalContext.current
    val imageLoader = remember(policy.memoryCacheBytes, viewModel.newsData.imageCalls) {
        ImageLoaderHolder.get(
            context, policy.memoryCacheBytes, viewModel.newsData.imageCalls,
            viewModel.metrics, lazyMode = viewModel.variant != Variant.V1,
        )
    }
    val topLevel = listOf(AppScreen.FEED, AppScreen.SEARCH, AppScreen.SAVED, AppScreen.LAB)

    EditorialTheme {
        Scaffold(
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            containerColor = EditorialColors.PaperWhite,
            topBar = {
                EditorialModeTopBar(
                    variant = viewModel.variant,
                    policy = policy,
                    diagnostics = diagnostics,
                    stats = stats,
                    hudEnabled = hudEnabled,
                    demoSlow3g = demoSlow3g,
                    automatedRun = viewModel.automatedRun,
                    selectedMethod = selectedHudMethod,
                    onSelectMethod = viewModel::selectHudMethod,
                    onToggleHud = viewModel::toggleHud,
                    onToggleDemo3g = viewModel::toggleDemoSlow3g,
                    onOpenLab = { viewModel.navigate(AppScreen.LAB) },
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = EditorialColors.PaperWhite,
                    tonalElevation = 0.dp,
                ) {
                    topLevel.forEach { item ->
                        NavigationBarItem(
                            selected = screen == item || (screen == AppScreen.DETAIL && item == AppScreen.FEED),
                            onClick = { viewModel.navigate(item) },
                            icon = {
                                Text(
                                    text = when (item) {
                                        AppScreen.FEED -> "▤"
                                        AppScreen.SEARCH -> "⌕"
                                        AppScreen.SAVED -> "★"
                                        AppScreen.LAB -> "⚙"
                                        else -> ""
                                    },
                                    fontSize = 18.sp,
                                )
                            },
                            label = { Text(item.label(), fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EditorialColors.VnBurgundy,
                                selectedTextColor = EditorialColors.VnBurgundy,
                                indicatorColor = EditorialColors.VnBurgundySoft,
                                unselectedIconColor = EditorialColors.InkMuted,
                                unselectedTextColor = EditorialColors.InkMuted,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).background(EditorialColors.PaperWhite)) {
                when (screen) {
                    AppScreen.FEED, AppScreen.SEARCH -> FeedScreen(
                        viewModel = viewModel,
                        search = screen == AppScreen.SEARCH,
                        policy = policy,
                        imageLoader = imageLoader,
                        hudEnabled = hudEnabled && !viewModel.automatedRun,
                        imageMetaMap = stats.imageMetaByArticle,
                    )
                    AppScreen.DETAIL -> DetailScreen(
                        viewModel = viewModel,
                        policy = policy,
                        imageLoader = imageLoader,
                        hudEnabled = hudEnabled && !viewModel.automatedRun,
                        imageMetaMap = stats.imageMetaByArticle,
                    )
                    AppScreen.SAVED -> SavedScreen(
                        viewModel = viewModel,
                        policy = policy,
                        imageLoader = imageLoader,
                        hudEnabled = hudEnabled && !viewModel.automatedRun,
                        imageMetaMap = stats.imageMetaByArticle,
                    )
                    AppScreen.LAB -> LabScreen(
                        viewModel = viewModel,
                        onVariantSelected = onVariantSelected,
                        onExport = onExport,
                        onResetImageCache = onResetImageCache,
                        onResetAllData = onResetAllData,
                    )
                }
            }
        }
    }
}

private fun AppScreen.label() = when (this) {
    AppScreen.FEED -> "Tin mới"
    AppScreen.SEARCH -> "Tìm kiếm"
    AppScreen.SAVED -> "Đã lưu"
    AppScreen.LAB -> "Lab"
    AppScreen.DETAIL -> "Chi tiết"
}

@Composable
private fun FeedScreen(
    viewModel: AppViewModel,
    search: Boolean,
    policy: Policy,
    imageLoader: coil3.ImageLoader,
    hudEnabled: Boolean,
    imageMetaMap: Map<Long, ImageLoadInfo>,
) {
    if (hudEnabled) {
        SideEffect { viewModel.metrics.onFeedScreenComposed() }
    }
    val articles by viewModel.items.collectAsState()
    val query by viewModel.query.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val error by viewModel.error.collectAsState()
    val stats by viewModel.metrics.stats.collectAsState()
    val listState = remember(search) { LazyListState() }
    LaunchedEffect(query, search, selectedCategory) { listState.scrollToItem(0) }

    Column(Modifier.fillMaxSize().background(EditorialColors.PaperWhite)) {
        if (search) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                label = { Text("Tìm kiếm tin tức theo tiêu đề...") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("search_input"),
            )
            // Quick search suggestions for VNExpress-style UX & easy D3 demo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("công nghệ", "AI", "cà phê", "Hà Nội", "marathon", "điện gió").forEach { keyword ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = EditorialColors.PaperCanvas,
                        border = BorderStroke(1.dp, EditorialColors.Hairline),
                        modifier = Modifier.clickable { viewModel.setQuery(keyword) },
                    ) {
                        Text(
                            text = keyword,
                            style = MaterialTheme.typography.labelSmall,
                            color = EditorialColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            if (hudEnabled) {
                SearchDiagnosticsBanner(variant = viewModel.variant, stats = stats)
            }
        } else {
            // VNExpress-style horizontal category bar
            CategoryFilterStrip(
                selectedCategory = selectedCategory,
                onSelect = viewModel::selectCategory,
            )
        }

        if (viewModel.variant == Variant.V1) {
            val filtered = if (!search && selectedCategory != null) {
                articles.filter { it.category == selectedCategory }
            } else articles

            // U2 baseline contrast: reads firstVisibleItemIndex directly in composition
            LaunchedEffect(listState.firstVisibleItemIndex, articles.size, loading) {
                if (!loading && articles.isNotEmpty() && listState.firstVisibleItemIndex >= articles.size - 5) {
                    viewModel.loadMore()
                }
            }
            if (error != null) {
                EditorialErrorBanner(error ?: "Không thể tải bài viết", onRetry = { viewModel.refresh() })
            }
            if (!loading && filtered.isEmpty() && error == null) {
                Text("Không có bài viết phù hợp", color = EditorialColors.InkMuted, modifier = Modifier.padding(20.dp))
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag(if (search) "search_results" else "feed_list"),
            ) {
                // U1 baseline contrast: no stable key and no contentType
                itemsIndexed(filtered) { idx, article ->
                    val isHero = !search && idx == 0
                    EditorialArticleItem(
                        article = article,
                        isHero = isHero,
                        policy = policy,
                        imageLoader = imageLoader,
                        imageUrls = viewModel.newsData.imageUrls,
                        hudEnabled = hudEnabled,
                        imageInfo = imageMetaMap[article.id],
                        onComposed = { if (hudEnabled) viewModel.metrics.onItemComposed() },
                        onImageVisible = { elapsed, cacheSource, decW, decH, bmpCfg ->
                            viewModel.imageDisplayed(article, policy.imageWidth)
                            val (used, max) = ImageLoaderHolder.cacheStats()
                            viewModel.metrics.onImageRendered(
                                article.id, policy.imageWidth, decW, decH, cacheSource, used, max, bmpCfg,
                            )
                            viewModel.telemetry.record(
                                "image_visible", mode = policy.mode.name,
                                value = elapsed, unit = "ms",
                                attrs = mapOf("article_id" to article.id, "cache_source" to cacheSource),
                            )
                        },
                        onClick = { viewModel.openArticle(article.id) },
                    )
                }
                if (loading) item(contentType = "loading") {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = EditorialColors.VnBurgundy)
                    }
                }
            }
        } else {
            val paging = viewModel.pagedItems.collectAsLazyPagingItems()
            val refresh = paging.loadState.refresh
            LaunchedEffect(refresh, paging.itemCount) {
                if (refresh is LoadState.NotLoading) viewModel.onPagedReady(paging.itemCount)
                else if (paging.itemCount > 0) viewModel.metrics.onLoadedItems(paging.itemCount)
            }
            // U2 optimized: isolate scroll observation via snapshotFlow inside LaunchedEffect (no composition read!)
            LaunchedEffect(listState, search, policy.imageWidth, policy.prefetchCount) {
                snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                    .distinctUntilChanged()
                    .collect { lastVisible ->
                        val total = paging.itemCount
                        val upcoming = if (lastVisible < 0 || total == 0) emptyList() else
                            ((lastVisible + 1) until minOf(total, lastVisible + 1 + policy.prefetchCount))
                                .mapNotNull(paging::peek)
                        viewModel.updatePrefetch(upcoming)
                    }
            }
            if (refresh is LoadState.Error) {
                EditorialErrorBanner(refresh.error.message ?: "Không thể tải bài viết", onRetry = paging::retry)
            }
            if (refresh is LoadState.NotLoading && paging.itemCount == 0) {
                Text("Không có bài viết phù hợp", color = EditorialColors.InkMuted, modifier = Modifier.padding(20.dp))
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag(if (search) "search_results" else "feed_list"),
            ) {
                items(
                    count = paging.itemCount,
                    key = paging.itemKey { it.id },
                    contentType = { idx -> if (!search && idx == 0) "hero_article" else "article" },
                ) { index ->
                    paging[index]?.let { article ->
                        if (search || selectedCategory == null || article.category == selectedCategory) {
                            val isHero = !search && selectedCategory == null && index == 0
                            EditorialArticleItem(
                                article = article,
                                isHero = isHero,
                                policy = policy,
                                imageLoader = imageLoader,
                                imageUrls = viewModel.newsData.imageUrls,
                                hudEnabled = hudEnabled,
                                imageInfo = imageMetaMap[article.id],
                                onComposed = { if (hudEnabled) viewModel.metrics.onItemComposed() },
                                onImageVisible = { elapsed, cacheSource, decW, decH, bmpCfg ->
                                    viewModel.imageDisplayed(article, policy.imageWidth)
                                    val (used, max) = ImageLoaderHolder.cacheStats()
                                    viewModel.metrics.onImageRendered(
                                        article.id, policy.imageWidth, decW, decH, cacheSource, used, max, bmpCfg,
                                    )
                                    viewModel.telemetry.record(
                                        "image_visible", mode = policy.mode.name,
                                        value = elapsed, unit = "ms",
                                        attrs = mapOf("article_id" to article.id, "cache_source" to cacheSource),
                                    )
                                },
                                onClick = { viewModel.openArticle(article.id) },
                            )
                        }
                    }
                }
                if (paging.loadState.append is LoadState.Loading || refresh is LoadState.Loading) {
                    item(contentType = "loading") {
                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = EditorialColors.VnBurgundy)
                        }
                    }
                }
                if (paging.loadState.append is LoadState.Error) {
                    item(contentType = "retry") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            OutlinedButton(onClick = paging::retry) { Text("Thử tải tiếp") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterStrip(
    selectedCategory: String?,
    onSelect: (String?) -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(EditorialColors.PaperWhite)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ALL_CATEGORIES.forEach { (key, label) ->
                val selected = selectedCategory == key
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) EditorialColors.VnBurgundy else EditorialColors.PaperCanvas,
                    modifier = Modifier.clickable { onSelect(key) },
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else EditorialColors.InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = EditorialColors.Hairline, thickness = 0.75.dp)
    }
}

@Composable
private fun EditorialErrorBanner(message: String, onRetry: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        color = EditorialColors.BaselineSoft,
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, color = EditorialColors.BaselineRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onRetry) { Text("Thử lại") }
        }
    }
}

@Composable
private fun EditorialArticleItem(
    article: ArticleSummary,
    isHero: Boolean,
    policy: Policy,
    imageLoader: coil3.ImageLoader,
    imageUrls: NewsImageUrls,
    hudEnabled: Boolean,
    imageInfo: ImageLoadInfo?,
    onComposed: () -> Unit,
    onImageVisible: (Long, String, Int, Int, String) -> Unit,
    onClick: () -> Unit,
) {
    if (hudEnabled) {
        SideEffect { onComposed() }
    }
    var expanded by remember(article.id) { mutableStateOf(false) }

    // U5 Adaptive Animations: 3 visibly distinct levels (FULL spring / REDUCED fast tween / OFF instant)
    val animationModifier = when (policy.animationLevel) {
        AnimationLevel.FULL -> Modifier.animateContentSize(
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
        )
        AnimationLevel.REDUCED -> Modifier.animateContentSize(animationSpec = tween(durationMillis = 120))
        AnimationLevel.OFF -> Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EditorialColors.PaperWhite)
            .then(animationModifier)
            .testTag("article_${article.id}")
            .clickable(onClick = onClick)
    ) {
        if (isHero) {
            // VNExpress-style Lead Hero Story
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = categoryDisplayName(article.category).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = EditorialColors.VnBurgundy,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("·", color = EditorialColors.InkMuted)
                    Text(
                        text = formatEditorialDate(article.publishedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkMuted,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp - 32.dp
                ArticleImage(
                    article = article,
                    policy = policy,
                    imageLoader = imageLoader,
                    imageUrls = imageUrls,
                    targetWidthDp = screenWidthDp,
                    targetHeightDp = screenWidthDp * 2f / 3f,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.5f),
                    hudEnabled = hudEnabled,
                    imageInfo = imageInfo,
                    compactBadge = false,
                    onImageVisible = onImageVisible,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = article.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) 8 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (expanded) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Chế độ hiệu ứng U5: ${animationLevelLabel(policy.animationLevel)} · Ảnh tải ${policy.imageWidth}px WebP",
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.VnBurgundy,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tin tiêu điểm · #${article.id}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkMuted,
                    )
                    Text(
                        text = if (expanded) "Thu gọn ▲" else "Xem nhanh tóm tắt ▼",
                        style = MaterialTheme.typography.labelMedium,
                        color = EditorialColors.VnBurgundy,
                        modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 2.dp),
                    )
                }
            }
        } else {
            // VNExpress-style standard news row (Headline on top, 3:2 photo + sapo below)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    ArticleImage(
                        article = article,
                        policy = policy,
                        imageLoader = imageLoader,
                        imageUrls = imageUrls,
                        targetWidthDp = 126.dp,
                        targetHeightDp = 84.dp,
                        modifier = Modifier.size(width = 126.dp, height = 84.dp),
                        hudEnabled = hudEnabled,
                        imageInfo = imageInfo,
                        compactBadge = true,
                        onImageVisible = onImageVisible,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = article.summary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = if (expanded) 7 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (expanded) {
                            Text(
                                text = "Chuyên mục ${categoryDisplayName(article.category)} · ${formatEditorialDate(article.publishedAt)} · U5 ${policy.animationLevel.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EditorialColors.VnBurgundy,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${categoryDisplayName(article.category)} · #${article.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EditorialColors.VnBurgundy,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (expanded) "Thu gọn" else "Mở rộng",
                                style = MaterialTheme.typography.labelSmall,
                                color = EditorialColors.InkMuted,
                                modifier = Modifier.clickable { expanded = !expanded }.padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(
            color = EditorialColors.Hairline,
            thickness = if (isHero) 6.dp else 0.75.dp,
            modifier = Modifier.padding(horizontal = if (isHero) 0.dp else 16.dp),
        )
    }
}

@Composable
private fun ArticleImage(
    article: ArticleSummary,
    policy: Policy,
    imageLoader: coil3.ImageLoader,
    imageUrls: NewsImageUrls,
    targetWidthDp: Dp,
    targetHeightDp: Dp,
    modifier: Modifier,
    hudEnabled: Boolean,
    imageInfo: ImageLoadInfo?,
    compactBadge: Boolean,
    onImageVisible: (Long, String, Int, Int, String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetWidthPx = with(density) { targetWidthDp.roundToPx().coerceAtLeast(64) }
    val targetHeightPx = with(density) { targetHeightDp.roundToPx().coerceAtLeast(64) }
    val crossfadeMs = when (policy.animationLevel) {
        AnimationLevel.FULL -> 300
        AnimationLevel.REDUCED -> 100
        AnimationLevel.OFF -> 0
    }
    val bitmapConfigLabel = when {
        !policy.optimized -> "ARGB_8888"
        policy.mode == Mode.ECO -> "RGB_565"
        else -> "HARDWARE"
    }
    val boundAt = remember(article.id, policy.imageWidth, bitmapConfigLabel) { SystemClock.elapsedRealtime() }
    var logged by remember(article.id, policy.imageWidth, bitmapConfigLabel) { mutableStateOf(false) }
    val url = imageUrls.url(article, policy.imageWidth).toString()

    // M2 Graphics Pipeline contrast:
    // - V1 (!optimized): Size.ORIGINAL + software ARGB_8888 (4 bytes/px, ~3MB/thumbnail)
    // - V2 & V3 Perf/Bal: View-bounded subsampling + Hardware Bitmap (GPU GraphicBuffer)
    // - V3 ECO: View-bounded subsampling + RGB_565 (2 bytes/px -> 50% less bitmap RAM!)
    val request = if (policy.optimized) {
        remember(url, targetWidthPx, targetHeightPx, policy.allowNetwork, crossfadeMs, bitmapConfigLabel) {
            val builder = ImageRequest.Builder(context)
                .data(url)
                .size(Size(targetWidthPx, targetHeightPx))
                .precision(Precision.INEXACT)
                .crossfade(crossfadeMs)
                .networkCachePolicy(if (policy.allowNetwork) CachePolicy.ENABLED else CachePolicy.DISABLED)
            if (policy.mode == Mode.ECO) {
                builder.allowHardware(false).bitmapConfig(Bitmap.Config.RGB_565)
            } else {
                builder.allowHardware(true)
            }
            builder.build()
        }
    } else {
        ImageRequest.Builder(context)
            .data(url)
            .size(Size.ORIGINAL)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .crossfade(crossfadeMs)
            .networkCachePolicy(if (policy.allowNetwork) CachePolicy.ENABLED else CachePolicy.DISABLED)
            .build()
    }

    var isLoadingImage by remember(url) { mutableStateOf(true) }
    val showShimmer = policy.optimized && policy.animationLevel != AnimationLevel.OFF && isLoadingImage

    Box(modifier = modifier.clip(RoundedCornerShape(6.dp)).background(EditorialColors.PaperCanvas)) {
        if (showShimmer) {
            ShimmerSkeletonBox(Modifier.fillMaxSize())
        }
        AsyncImage(
            model = request,
            imageLoader = imageLoader,
            contentDescription = article.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onLoading = { isLoadingImage = true },
            onError = { isLoadingImage = false },
            onSuccess = { state ->
                isLoadingImage = false
                val decW = state.result.image.width
                val decH = state.result.image.height
                if (!logged) {
                    logged = true
                    onImageVisible(
                        SystemClock.elapsedRealtime() - boundAt,
                        state.result.dataSource.name,
                        decW,
                        decH,
                        bitmapConfigLabel,
                    )
                }
            },
        )
        if (hudEnabled) {
            ImageMetricsBadge(
                requestedWidth = policy.imageWidth,
                info = imageInfo,
                compact = compactBadge,
                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
            )
        }
    }
}

@Composable
private fun ShimmerSkeletonBox(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 700f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_shift",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFEAEAEA),
            Color(0xFFF7F7F7),
            Color(0xFFEAEAEA),
        ),
        start = Offset(shift - 250f, 0f),
        end = Offset(shift, 220f),
    )
    Box(modifier.background(brush))
}

@Composable
private fun DetailScreen(
    viewModel: AppViewModel,
    policy: Policy,
    imageLoader: coil3.ImageLoader,
    hudEnabled: Boolean,
    imageMetaMap: Map<Long, ImageLoadInfo>,
) {
    val detail by viewModel.detail.collectAsState()
    val saved by viewModel.saved.collectAsState()
    val error by viewModel.error.collectAsState()
    if (detail == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error == null) CircularProgressIndicator(color = EditorialColors.VnBurgundy) else Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(24.dp),
            ) {
                Text(error ?: "Không thể mở bài viết", color = EditorialColors.BaselineRed)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = viewModel::retryDetail) { Text("Thử lại") }
                    OutlinedButton(onClick = { viewModel.navigate(AppScreen.FEED) }) { Text("Về trang chủ") }
                }
            }
        }
        return
    }
    val article = requireNotNull(detail)
    val isSaved = saved.any { it.article.id == article.article.id }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp - 32.dp
    val imgInfo = imageMetaMap[article.article.id]

    LazyColumn(Modifier.fillMaxSize().background(EditorialColors.PaperWhite)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "← Quay lại",
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorialColors.InkSecondary,
                            modifier = Modifier.clickable { viewModel.navigate(AppScreen.FEED) }.padding(end = 6.dp),
                        )
                        Text(
                            text = categoryDisplayName(article.article.category).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorialColors.VnBurgundy,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = formatEditorialDate(article.article.publishedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkMuted,
                    )
                }

                Text(article.article.title, style = MaterialTheme.typography.headlineLarge)

                Text(
                    text = article.article.summary,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = EditorialColors.InkPrimary,
                )

                ArticleImage(
                    article = article.article,
                    policy = policy,
                    imageLoader = imageLoader,
                    imageUrls = viewModel.newsData.imageUrls,
                    targetWidthDp = screenWidthDp,
                    targetHeightDp = screenWidthDp * 2f / 3f,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.5f),
                    hudEnabled = hudEnabled,
                    imageInfo = imgInfo,
                    compactBadge = false,
                    onImageVisible = { _, cacheSource, decW, decH, bmpCfg ->
                        val (used, max) = ImageLoaderHolder.cacheStats()
                        viewModel.metrics.onImageRendered(
                            article.article.id, policy.imageWidth, decW, decH, cacheSource, used, max, bmpCfg,
                        )
                    },
                )

                Text(
                    text = "Ảnh minh họa · Chuyên mục ${categoryDisplayName(article.article.category)} (${policy.imageWidth}px WebP)",
                    style = MaterialTheme.typography.labelSmall,
                    color = EditorialColors.InkMuted,
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = viewModel::toggleSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSaved) EditorialColors.InkSecondary else EditorialColors.VnBurgundy
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("save_button"),
                    ) {
                        Text(if (isSaved) "★ Đã lưu (Bỏ lưu)" else "☆ Lưu đọc ngoại tuyến")
                    }
                    if (isSaved) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = EditorialColors.PerformanceSoft,
                        ) {
                            Text(
                                text = "D2 Room Offline Ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = EditorialColors.PerformanceGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = EditorialColors.Hairline)

                Text(
                    text = article.body,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag("detail_body"),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SavedScreen(
    viewModel: AppViewModel,
    policy: Policy,
    imageLoader: coil3.ImageLoader,
    hudEnabled: Boolean,
    imageMetaMap: Map<Long, ImageLoadInfo>,
) {
    val saved by viewModel.saved.collectAsState()
    val stats by viewModel.metrics.stats.collectAsState()
    LaunchedEffect(Unit) {
        if (!viewModel.automatedRun) viewModel.inspectSavedPlan()
    }
    Column(Modifier.fillMaxSize().background(EditorialColors.PaperWhite)) {
        if (hudEnabled) {
            SavedDiagnosticsBanner(stats = stats, savedCount = saved.size, allowNetwork = policy.allowNetwork)
        }
        if (saved.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp).testTag("saved_list"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Chưa có bài báo đã lưu", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Mở một bài báo và bấm \"Lưu đọc ngoại tuyến\" để kiểm thử đọc offline (D2 Room Index).",
                    style = MaterialTheme.typography.bodySmall,
                    color = EditorialColors.InkMuted,
                )
            }
            return
        }
        LazyColumn(Modifier.fillMaxSize().testTag("saved_list")) {
            items(saved.size, key = { saved[it].article.id }, contentType = { "saved_article" }) { index ->
                val detail = saved[index]
                EditorialArticleItem(
                    article = detail.article,
                    isHero = false,
                    policy = policy,
                    imageLoader = imageLoader,
                    imageUrls = viewModel.newsData.imageUrls,
                    hudEnabled = hudEnabled,
                    imageInfo = imageMetaMap[detail.article.id],
                    onComposed = { if (hudEnabled) viewModel.metrics.onItemComposed() },
                    onImageVisible = { _, _, _, _, _ -> },
                    onClick = { viewModel.openArticle(detail.article.id) },
                )
            }
        }
    }
}
