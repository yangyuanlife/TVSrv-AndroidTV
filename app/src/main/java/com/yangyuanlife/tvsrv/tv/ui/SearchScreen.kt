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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yangyuanlife.tvsrv.tv.Pinyin
import com.yangyuanlife.tvsrv.tv.Series
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class IndexedSeries(
    val series: Series,
    val keys: Pinyin.Keys,
    val extra: String
)

private val LETTER_ROWS = listOf(
    listOf("A", "B", "C", "D", "E", "F"),
    listOf("G", "H", "I", "J", "K", "L"),
    listOf("M", "N", "O", "P", "Q", "R"),
    listOf("S", "T", "U", "V", "W", "X"),
    listOf("Y", "Z")
)

private val DIGIT_ROWS = listOf(
    listOf("0", "1", "2", "3", "4", "5"),
    listOf("6", "7", "8", "9")
)

@Composable
fun SearchScreen(
    allSeries: List<Series>,
    onBack: () -> Unit,
    onOpenSeries: (Series) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val inputFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { inputFocus.requestFocus() }

    val indexed by produceState(initialValue = emptyList<IndexedSeries>(), allSeries) {
        value = withContext(Dispatchers.Default) {
            allSeries.map { s ->
                IndexedSeries(
                    series = s,
                    keys = Pinyin.keys(s.name),
                    extra = s.folderName + " " + s.categoryName
                )
            }
        }
    }
    val results = remember(indexed, query) {
        if (query.isBlank()) indexed.map { it.series }
        else indexed.filter { Pinyin.matches(query, it.keys, it.extra) }.map { it.series }
    }

    Column(modifier = Modifier.fillMaxSize().background(Bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface)
                .padding(horizontal = 32.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FocusCard(onClick = onBack, modifier = Modifier.width(120.dp).height(44.dp), rounded = 8.dp) {
                Text("← 返回", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(20.dp))
            Text("搜索剧集", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(18.dp))
            Text(
                "支持片名 / 拼音首字母实时搜索，例如「zc」「GTAzc」「zuicheng」",
                color = TextMuted, fontSize = 14.sp, maxLines = 1
            )
        }

        Row(modifier = Modifier.fillMaxSize().weight(1f)) {
            // 左侧固定小键盘：宽度收窄，不占用右侧列表空间
            Column(
                modifier = Modifier
                    .width(268.dp)
                    .fillMaxHeight()
                    .background(Surface)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                TvTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "输入关键词 / 拼音首字母",
                    modifier = Modifier.fillMaxWidth(),
                    focusRequester = inputFocus
                )
                Spacer(Modifier.height(12.dp))
                KeyCaption("字母 A - Z")
                Spacer(Modifier.height(6.dp))
                LETTER_ROWS.forEach { row ->
                    KeyRow(row) { query += it }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(6.dp))
                KeyCaption("数字 0 - 9")
                Spacer(Modifier.height(6.dp))
                DIGIT_ROWS.forEach { row ->
                    KeyRow(row) { query += it }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusCard(
                        onClick = { if (query.isNotEmpty()) query = query.dropLast(1) },
                        modifier = Modifier.weight(1f).height(44.dp),
                        rounded = 6.dp
                    ) {
                        Text("⌫ 退格", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    FocusCard(
                        onClick = { query = "" },
                        modifier = Modifier.weight(1f).height(44.dp),
                        rounded = 6.dp
                    ) {
                        Text("清空", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 右侧实时搜索结果
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("搜索结果", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (query.isBlank()) "共 ${results.size} 部剧 · 输入关键词筛选"
                        else "「$query」匹配 ${results.size} 部剧",
                        color = if (results.isEmpty()) Color(0xFFFF6B6B) else TextMuted,
                        fontSize = 14.sp
                    )
                }
                if (results.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("没有找到匹配的剧集", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            Text("试试拼音首字母，或点「清空」重新输入", color = TextMuted, fontSize = 15.sp)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(168.dp),
                        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results, key = { it.id }) { series ->
                            PosterTile(series = series, onClick = { onOpenSeries(series) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCaption(text: String) {
    Text(text, color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun KeyRow(keys: List<String>, onKey: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        keys.forEach { key ->
            FocusCard(
                onClick = { onKey(key) },
                modifier = Modifier.weight(1f).height(42.dp),
                rounded = 6.dp
            ) {
                Text(key, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        repeat(6 - keys.size) { Spacer(Modifier.weight(1f)) }
    }
}
