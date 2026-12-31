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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yangyuanlife.tvsrv.tv.Progress
import com.yangyuanlife.tvsrv.tv.Series

@Composable
fun HistoryScreen(
    history: List<Progress>,
    allSeries: List<Series>,
    onBack: () -> Unit,
    onOpenSeries: (Series) -> Unit,
    onDelete: (Progress) -> Unit,
    onClear: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val seriesMap = remember(allSeries) { allSeries.associateBy { it.id } }

    Box(modifier = Modifier.fillMaxSize().background(Bg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Surface)
                    .padding(horizontal = 44.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FocusCard(onClick = onBack, modifier = Modifier.width(140.dp).height(46.dp), rounded = 8.dp) {
                        Text("← 返回", color = Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(20.dp))
                    Text("观看历史", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text("${history.size} 条 · 仅保存在本机", color = TextMuted, fontSize = 14.sp)
                }
                if (history.isNotEmpty()) {
                    FocusCard(
                        onClick = { confirmClear = true },
                        modifier = Modifier.width(132.dp).height(44.dp),
                        rounded = 8.dp
                    ) {
                        Text("清空历史", color = Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (history.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("暂无观看历史", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("播放剧集后会自动记录在当前设备上", color = TextMuted, fontSize = 16.sp)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(190.dp),
                    contentPadding = PaddingValues(horizontal = 44.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(history, key = { it.seriesId + "|" + it.episodeLabel }) { rec ->
                        val series = seriesMap[rec.seriesId]
                        val pct = if (rec.duration > 0)
                            (rec.position / rec.duration).coerceIn(0.0, 1.0).toFloat()
                        else 0f
                        val finished = pct >= 0.98f
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FocusCard(
                                onClick = { series?.let(onOpenSeries) },
                                modifier = Modifier.width(190.dp),
                                rounded = 10.dp
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .background(SurfaceHi),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val pic = series?.picUrl.orEmpty()
                                        if (pic.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(LocalContext.current)
                                                    .data(pic)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = rec.seriesName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("🎬", fontSize = 38.sp, color = TextMuted)
                                        }
                                    }
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            rec.seriesName.ifBlank { series?.name ?: "未知剧集" },
                                            color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            if (finished) "${rec.episodeLabel} · 已看完"
                                            else "${rec.episodeLabel} · 已看 ${formatTime(rec.position.toLong())} / ${formatTime(rec.duration.toLong())}",
                                            color = TextMuted, fontSize = 12.sp, maxLines = 1
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(BorderColor)
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth(if (finished) 1f else pct)
                                                    .height(4.dp)
                                                    .background(if (finished) OkColor else Accent)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            FocusCard(
                                onClick = { onDelete(rec) },
                                modifier = Modifier.width(190.dp).height(38.dp),
                                rounded = 8.dp
                            ) {
                                Text("✕ 删除这条", color = Color(0xFFFF6B6B), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (confirmClear) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xCC0B0D12)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Surface)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("清空全部观看历史？", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text("将删除当前账号在本机保存的所有 ${history.size} 条记录", color = TextMuted, fontSize = 15.sp)
                    Spacer(Modifier.height(24.dp))
                    Row {
                        FocusCard(
                            onClick = {
                                confirmClear = false
                                onClear()
                            },
                            modifier = Modifier.width(150.dp).height(48.dp),
                            rounded = 8.dp
                        ) {
                            Text("确定清空", color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(16.dp))
                        FocusCard(
                            onClick = { confirmClear = false },
                            modifier = Modifier.width(120.dp).height(48.dp),
                            rounded = 8.dp
                        ) {
                            Text("取消", color = TextMain, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}
