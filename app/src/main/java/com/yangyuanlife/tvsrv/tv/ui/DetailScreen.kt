package com.yangyuanlife.tvsrv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import com.yangyuanlife.tvsrv.tv.Episode
import com.yangyuanlife.tvsrv.tv.Progress
import com.yangyuanlife.tvsrv.tv.Series

@Composable
fun DetailScreen(
    series: Series,
    history: List<Progress>,
    coverLayout: String = "portrait",
    rating: Int = 0,
    onRate: (Int) -> Unit = {},
    canDelete: Boolean = false,
    onDeleteSeries: (Series) -> Unit = { _ -> },
    onDeleteEpisode: (Series, Episode) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onPlay: (Series, Episode, Double) -> Unit
) {
    var manageEpisodes by remember { mutableStateOf(false) }
    val progressMap = history.associateBy { it.seriesId + "|" + it.episodeLabel }
    val isSingleVideo = series.kind == "video" || series.episodes.size <= 1
    val firstResume = history
        .filter { it.seriesId == series.id && it.duration > 0 && it.position > 5 && it.position < it.duration * 0.98 }
        .maxByOrNull { it.updatedAt }
    val mainEpisode = series.episodes.firstOrNull { it.label == firstResume?.episodeLabel }
        ?: series.episodes.firstOrNull()

    Column(modifier = Modifier.fillMaxSize().background(Bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface)
                .padding(horizontal = 44.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusCard(onClick = onBack, modifier = Modifier.width(140.dp).height(46.dp), rounded = 8.dp) {
                Text("← 返回", color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(20.dp))
            Text(
                series.name,
                color = TextMain,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (canDelete) {
                Spacer(Modifier.width(16.dp))
                TvActionButton(
                    text = "🗑 删除整部",
                    onClick = { onDeleteSeries(series) },
                    modifier = Modifier.width(150.dp),
                    textColor = Color(0xFFFF6B6B)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 44.dp, vertical = 22.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                val coverModifier = when (coverLayout) {
                    "wide" -> Modifier.width(440.dp).aspectRatio(16f / 9f)
                    "square" -> Modifier.width(300.dp).aspectRatio(1f)
                    else -> Modifier.width(196.dp).height(268.dp)
                }
                Box(
                    modifier = coverModifier
                        .clip(RoundedCornerShape(12.dp))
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
                        Text("🎬", fontSize = 54.sp, color = TextMuted)
                    }
                }
                Spacer(Modifier.width(28.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        series.name,
                        color = TextMain,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    val tags = listOfNotNull(
                        series.year.ifBlank { null },
                        series.genre.ifBlank { null },
                        if (isSingleVideo) "视频" else "${series.episodeCount} 集",
                        series.categoryName.ifBlank { null }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tags.forEach { tag ->
                            Text(
                                tag,
                                color = TextMuted,
                                fontSize = 17.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Surface)
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (isSingleVideo) "简介" else "剧情简介",
                        color = Accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        series.plot.ifBlank {
                            if (isSingleVideo) "暂无简介，可在 TVSrv 网页端编辑或生成同名 .nfo。"
                            else "暂无剧情简介，可在 TVSrv 网页端编辑或生成 tvshow.nfo。"
                        },
                        color = TextMuted,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(18.dp))
                    if (mainEpisode != null) {
                        val playFocus = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            playFocus.requestFocus()
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PrimaryButton(
                                text = if (firstResume != null) "▶ 继续观看 ${firstResume.episodeLabel}" else "▶ 立即观看",
                                onClick = {
                                    onPlay(series, mainEpisode, firstResume?.position ?: 0.0)
                                },
                                modifier = Modifier.focusRequester(playFocus)
                            )
                            if (firstResume != null) {
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    "上次看到 ${formatTime(firstResume.position.toLong())}",
                                    color = TextMuted, fontSize = 16.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("我的评分", color = Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(14.dp))
                            (1..5).forEach { n ->
                                FocusCard(
                                    onClick = { onRate(if (rating == n) 0 else n) },
                                    modifier = Modifier.width(48.dp).height(44.dp),
                                    rounded = 6.dp
                                ) {
                                    Text("★", color = if (n <= rating) Accent else TextMuted, fontSize = 24.sp)
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (rating > 0) "$rating 分 · 再点同一颗星取消" else "未评分 · 点星星打分",
                                color = TextMuted, fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            if (!isSingleVideo) {
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("选集")
                    if (canDelete) {
                        Spacer(Modifier.width(20.dp))
                        TvActionButton(
                            text = if (manageEpisodes) "✓ 完成管理" else "🗑 管理选集（删除）",
                            onClick = { manageEpisodes = !manageEpisodes },
                            modifier = Modifier.width(200.dp),
                            textColor = if (manageEpisodes) Accent else TextMuted
                        )
                    }
                }
            }
        }

        if (!isSingleVideo) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(128.dp),
                contentPadding = PaddingValues(horizontal = 44.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(series.episodes, key = { _, ep -> ep.label + ep.url }) { _, ep ->
                    val rec = progressMap[series.id + "|" + ep.label]
                    val pct = if (rec != null && rec.duration > 0)
                        (rec.position / rec.duration).coerceIn(0.0, 1.0).toFloat()
                    else 0f
                    val finished = pct >= 0.98f
                    FocusCard(
                        onClick = {
                            if (manageEpisodes) onDeleteEpisode(series, ep)
                            else onPlay(series, ep, if (finished) 0.0 else rec?.position ?: 0.0)
                        },
                        modifier = Modifier.height(66.dp),
                        rounded = 8.dp
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    ep.label,
                                    color = if (manageEpisodes) Color(0xFFFF9B9B)
                                    else if (finished) OkColor else TextMain,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (pct > 0f) {
                                    Spacer(Modifier.height(5.dp))
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(BorderColor)
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(if (finished) 1f else pct)
                                                .height(3.dp)
                                                .background(if (finished) OkColor else Accent)
                                        )
                                    }
                                }
                            }
                            if (manageEpisodes) {
                                Text(
                                    "🗑",
                                    color = Color(0xFFFF6B6B),
                                    fontSize = 14.sp,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
