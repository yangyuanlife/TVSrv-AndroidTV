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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
    onSelectCategory: (Category?) -> Unit,
    onOpenSeries: (Series) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
    onRetry: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(Bg)) {
        TopBar(
            username = account.username,
            category = selectedCategory,
            switchLabel = switchLabel,
            onBack = { onSelectCategory(null) },
            onOpenHistory = onOpenHistory,
            onOpenSearch = onOpenSearch,
            onSwitchAccount = onSwitchAccount
        )

        if (loading) {
            LoadingBox("正在读取剧集库…")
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
            val catSeries = allSeries.filter { it.categoryId == cat.id }
            if (catSeries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("该分类下暂无剧集", color = TextMuted, fontSize = 18.sp)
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
                        PosterTile(series = series, onClick = { onOpenSeries(series) })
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
}

@Composable
private fun TopBar(
    username: String,
    category: Category?,
    switchLabel: String,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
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
                Text("${category.seriesCount} 部剧 · ${category.episodeCount} 选集", color = TextMuted, fontSize = 14.sp)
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
                "${category.seriesCount} 部剧 · ${category.episodeCount} 选集",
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
fun PosterTile(series: Series, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
