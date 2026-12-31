package com.yangyuanlife.tvsrv.tv.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yangyuanlife.tvsrv.tv.Category
import com.yangyuanlife.tvsrv.tv.Progress
import com.yangyuanlife.tvsrv.tv.SavedAccount
import com.yangyuanlife.tvsrv.tv.Series

@Composable
fun HomeScreen(
    account: SavedAccount,
    categories: List<Category>,
    allSeries: List<Series>,
    history: List<Progress>,
    loading: Boolean,
    error: String,
    switchLabel: String = "切换账号",
    selectedCategory: Category? = null,
    ratings: Map<String, Int> = emptyMap(),
    sortMode: String = "default",
    coverLayout: String = "portrait",
    onSelectCategory: (Category?) -> Unit,
    onOpenSeries: (Series) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
    onSortModeChange: (String) -> Unit,
    onCoverLayoutChange: (String) -> Unit,
    onRetry: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    var showSortMenu by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxSize().background(Bg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBar(
                username = account.username,
                category = selectedCategory,
                switchLabel = switchLabel,
                sortMode = sortMode,
                coverLayout = coverLayout,
                onBack = { onSelectCategory(null) },
                onOpenHistory = onOpenHistory,
                onOpenSearch = onOpenSearch,
                onOpenSort = { showSortMenu = true },
                onToggleLayout = {
                    // 竖版 → 横版 → 方块 → 竖版
                    val next = when (coverLayout) {
                        "wide" -> "square"
                        "square" -> "portrait"
                        else -> "wide"
                    }
                    onCoverLayoutChange(next)
                },
                onSwitchAccount = onSwitchAccount
            )

        if (loading) {
            LoadingBox("正在读取媒体库…")
            return@Column
        }
        if (error.isNotBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MessageText("加载失败：$error", color = Color(0xFFFF6B6B), size = 16)
                Spacer(Modifier.height(16.dp))
                PrimaryButton(text = "重试", onClick = onRetry)
            }
            return@Column
        }

        val cat = selectedCategory
        if (cat != null) {
            val catSeries = allSeries.filter { it.categoryId == cat.id }.let { list ->
                when (sortMode) {
                    "rating" -> list.sortedWith(
                        compareByDescending<Series> { ratings[it.id] ?: 0 }
                            .thenByDescending { it.updatedAt }
                            .thenBy { it.name }
                    )
                    "recent" -> list.sortedByDescending {
                        if (it.updatedAt > 0) it.updatedAt else (it.year.toIntOrNull() ?: 0).toLong()
                    }
                    else -> list
                }
            }
            if (catSeries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("该分类下暂无内容", color = TextMuted, fontSize = 18.sp)
                }
            } else if (coverLayout == "wide") {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 44.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(catSeries, key = { it.id }) { series ->
                        WideTile(
                            series = series,
                            rating = ratings[series.id] ?: 0,
                            onClick = { onOpenSeries(series) }
                        )
                    }
                }
            } else if (coverLayout == "square") {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(horizontal = 44.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(catSeries, key = { it.id }) { series ->
                        SquareTile(
                            series = series,
                            rating = ratings[series.id] ?: 0,
                            onClick = { onOpenSeries(series) }
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(168.dp),
                    contentPadding = PaddingValues(horizontal = 44.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(catSeries, key = { it.id }) { series ->
                        PosterTile(
                            series = series,
                            rating = ratings[series.id] ?: 0,
                            onClick = { onOpenSeries(series) }
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 44.dp, vertical = 20.dp)
            ) {
                val continueItems = history.filter { it.position > 5 && it.duration > 0 &&
                    it.position < it.duration * 0.98 }.take(6)
                if (continueItems.isNotEmpty()) {
                    SectionTitle("继续观看")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(continueItems, key = { it.seriesId + it.episodeLabel }) { rec ->
                            ContinueCard(
                                rec = rec,
                                onClick = {
                                    allSeries.firstOrNull { it.id == rec.seriesId }?.let(onOpenSeries)
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                }

                SectionTitle("分类")
                if (categories.isEmpty()) {
                    MessageText("尚未配置分类，请先在 TVSrv 网页端「服务端配置」添加分类与目录。", size = 16)
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(categories, key = { it.id }) { category ->
                            CategoryCard(
                                category = category,
                                onClick = { onSelectCategory(category) }
                            )
                        }
                    }
                }
            }
        }
        }
        if (showSortMenu) {
            SortMenu(
                current = sortMode,
                onSelect = { mode ->
                    onSortModeChange(mode)
                    showSortMenu = false
                },
                onDismiss = { showSortMenu = false }
            )
        }
    }
}

@Composable
private fun TopBar(
    username: String,
    category: Category?,
    switchLabel: String,
    sortMode: String,
    coverLayout: String,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSort: () -> Unit,
    onToggleLayout: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 44.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (category != null) {
                    FocusCard(onClick = onBack, modifier = Modifier.width(140.dp).height(46.dp), rounded = 8.dp) {
                        Text("← 返回", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(20.dp))
                    Text(category.name, color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text("${category.seriesCount} 部 · ${category.episodeCount} 个视频", color = TextMuted, fontSize = 14.sp)
                } else {
                    Text(
                        "TVSrv",
                        color = Accent,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(Modifier.width(20.dp))
                    Text("家庭影视库", color = TextMuted, fontSize = 15.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("当前账号：$username", color = TextMuted, fontSize = 15.sp)
                Spacer(Modifier.width(16.dp))
                if (category != null) {
                    val sortText = when (sortMode) {
                        "rating" -> "排序·高分"
                        "recent" -> "排序·最新"
                        else -> "排序·默认"
                    }
                    FocusCard(
                        onClick = onOpenSort,
                        modifier = Modifier.width(126.dp).height(44.dp),
                        rounded = 8.dp
                    ) {
                        Text(sortText, color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    FocusCard(
                        onClick = onToggleLayout,
                        modifier = Modifier.width(132.dp).height(44.dp),
                        rounded = 8.dp
                    ) {
                        Text(
                            when (coverLayout) {
                                "wide" -> "版面·横版"
                                "square" -> "版面·方块"
                                else -> "版面·竖版"
                            },
                            color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                }
                FocusCard(onClick = onOpenSearch, modifier = Modifier.width(106.dp).height(44.dp), rounded = 8.dp) {
                    Text("🔍 搜索", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                FocusCard(onClick = onOpenHistory, modifier = Modifier.width(120.dp).height(44.dp), rounded = 8.dp) {
                    Text("历史记录", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                FocusCard(onClick = onSwitchAccount, modifier = Modifier.width(120.dp).height(44.dp), rounded = 8.dp) {
                    Text(switchLabel, color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
    }
}

@Composable
private fun SortMenu(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC0B0D12)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Surface)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("排序方式", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
            val options = listOf(
                "default" to "默认顺序",
                "rating" to "高分优先",
                "recent" to "最新优先"
            )
            options.forEach { (mode, label) ->
                FocusCard(
                    onClick = { onSelect(mode) },
                    modifier = Modifier
                        .let { m -> if (mode == current) m.focusRequester(focus) else m }
                        .width(240.dp)
                        .height(54.dp),
                    rounded = 8.dp
                ) {
                    Text(
                        if (mode == current) "● $label" else label,
                        color = if (mode == current) Accent else TextMain,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(4.dp))
            FocusCard(
                onClick = onDismiss,
                modifier = Modifier.width(160.dp).height(44.dp),
                rounded = 8.dp
            ) {
                Text("取消", color = TextMuted, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun CategoryCard(category: Category, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = Modifier.size(width = 258.dp, height = 128.dp)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                category.name,
                color = TextMain,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${category.seriesCount} 部 · ${category.episodeCount} 个视频",
                color = TextMuted, fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.35f)
                    .height(3.dp)
                    .background(Accent)
            )
        }
    }
}

@Composable
private fun ContinueCard(rec: Progress, onClick: () -> Unit) {
    val pct = (rec.position / rec.duration).coerceIn(0.0, 1.0).toFloat()
    FocusCard(onClick = onClick, modifier = Modifier.size(width = 260.dp, height = 112.dp)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    rec.seriesName.ifBlank { "继续观看" },
                    color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${rec.episodeLabel} · 已看 ${formatTime(rec.position.toLong())} / ${formatTime(rec.duration.toLong())}",
                    color = TextMuted, fontSize = 12.sp, maxLines = 1
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(BorderColor)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(pct)
                        .height(5.dp)
                        .background(Accent)
                )
            }
        }
    }
}

@Composable
private fun WideTile(
    series: Series,
    rating: Int,
    onClick: () -> Unit
) {
    FocusCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(SurfaceHi),
                contentAlignment = Alignment.Center
            ) {
                if (series.picUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(series.picUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = series.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("🎬", fontSize = 42.sp, color = TextMuted)
                }
                if (rating > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xDD0B0D12))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("★ $rating", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    series.name,
                    color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val summary = series.plot.trim().replace('\n', ' ').ifBlank { series.remarks }
                Text(
                    summary,
                    color = TextMuted, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SquareTile(
    series: Series,
    rating: Int,
    onClick: () -> Unit
) {
    FocusCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(SurfaceHi),
                contentAlignment = Alignment.Center
            ) {
                if (series.picUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(series.picUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = series.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("🎬", fontSize = 42.sp, color = TextMuted)
                }
                if (rating > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xDD0B0D12))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("★ $rating", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    series.name,
                    color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                val summary = series.plot.trim().replace('\n', ' ').ifBlank { series.remarks }
                Text(
                    summary,
                    color = TextMuted, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PosterTile(
    series: Series,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rating: Int = 0
) {
    FocusCard(onClick = onClick, modifier = modifier.width(168.dp)) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp)
                    .background(SurfaceHi),
                contentAlignment = Alignment.Center
            ) {
                if (series.picUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(series.picUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = series.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("🎬", fontSize = 42.sp, color = TextMuted)
                }
                if (rating > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xDD0B0D12))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("★ $rating", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    series.name,
                    color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    series.remarks,
                    color = TextMuted, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (series.plot.isNotBlank()) {
                    Text(
                        series.plot.trim().replace('\n', ' '),
                        color = TextMuted, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

fun formatTime(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}
