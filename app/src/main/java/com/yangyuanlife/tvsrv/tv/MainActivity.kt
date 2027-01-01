package com.yangyuanlife.tvsrv.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yangyuanlife.tvsrv.tv.ui.DeleteConfirmDialog
import com.yangyuanlife.tvsrv.tv.ui.DetailScreen
import com.yangyuanlife.tvsrv.tv.ui.ExitConfirmDialog
import com.yangyuanlife.tvsrv.tv.ui.HistoryScreen
import com.yangyuanlife.tvsrv.tv.ui.HomeScreen
import com.yangyuanlife.tvsrv.tv.ui.LoginScreen
import com.yangyuanlife.tvsrv.tv.ui.SearchScreen
import com.yangyuanlife.tvsrv.tv.ui.TextMain
import com.yangyuanlife.tvsrv.tv.ui.TvTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface DeleteTarget {
    data class SeriesTarget(val series: Series) : DeleteTarget
    data class EpisodeTarget(val series: Series, val episode: Episode) : DeleteTarget
}

private data class DeletePrompt(
    val target: DeleteTarget,
    val title: String,
    val name: String,
    val detail: String
)

class MainActivity : ComponentActivity() {
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        setContent {
            TvTheme { App(prefs) }
        }
    }
}

@Composable
private fun App(prefs: Prefs) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var account by remember { mutableStateOf<SavedAccount?>(null) }
    var selectedCategory by remember { mutableStateOf<Category?>(null) }
    var selectedSeries by remember { mutableStateOf<Series?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var allSeries by remember { mutableStateOf<List<Series>>(emptyList()) }
    var history by remember { mutableStateOf<List<Progress>>(emptyList()) }
    var ratings by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var sortMode by remember { mutableStateOf("default") }
    var coverLayout by remember { mutableStateOf("portrait") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var refreshKey by remember { mutableStateOf(0) }
    var deletePrompt by remember { mutableStateOf<DeletePrompt?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }
    var statusToast by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(statusToast) {
        if (statusToast.isNotBlank()) {
            delay(3200)
            statusToast = ""
        }
    }

    fun openDeleteConfirm(acc: SavedAccount, target: DeleteTarget) {
        if (deleteBusy) return
        deleteBusy = true
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    val api = TvApi(acc.server, acc.token)
                    when (target) {
                        is DeleteTarget.SeriesTarget -> api.deleteSeriesPreview(target.series)
                        is DeleteTarget.EpisodeTarget -> api.deleteEpisodePreview(target.series, target.episode)
                    }
                }
                val mb = info.totalBytes / (1024.0 * 1024.0)
                val sizeText = if (mb >= 1.0) "%.1f MB".format(mb) else "${info.totalBytes / 1024} KB"
                val fallbackName = when (target) {
                    is DeleteTarget.SeriesTarget -> target.series.name
                    is DeleteTarget.EpisodeTarget -> target.episode.label
                }
                deletePrompt = DeletePrompt(
                    target = target,
                    title = if (target is DeleteTarget.SeriesTarget) "删除整部剧集" else "删除选集",
                    name = info.name.ifBlank { fallbackName },
                    detail = "共 ${info.fileCount} 个文件 · $sizeText"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                statusToast = "无法读取删除预览：${e.message ?: "请求失败"}"
            } finally {
                deleteBusy = false
            }
        }
    }

    fun executeDelete(acc: SavedAccount, prompt: DeletePrompt) {
        if (deleteBusy) return
        deleteBusy = true
        scope.launch {
            try {
                val msg = withContext(Dispatchers.IO) {
                    val api = TvApi(acc.server, acc.token)
                    when (val t = prompt.target) {
                        is DeleteTarget.SeriesTarget -> api.deleteSeries(t.series)
                        is DeleteTarget.EpisodeTarget -> api.deleteEpisode(t.series, t.episode)
                    }
                }
                when (val t = prompt.target) {
                    is DeleteTarget.SeriesTarget -> {
                        prefs.deleteProgressForSeries(acc.server, acc.username, t.series.id)
                        ratings = ratings - t.series.id
                        prefs.cacheRatings(acc.server, acc.username, ratings)
                    }
                    is DeleteTarget.EpisodeTarget ->
                        prefs.deleteProgressForSeries(acc.server, acc.username, t.series.id, t.episode.label)
                }
                deletePrompt = null
                selectedSeries = null
                history = prefs.history(acc.server, acc.username)
                statusToast = msg
                refreshKey += 1
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deletePrompt = null
                statusToast = "删除失败：${e.message ?: "请求失败"}"
            } finally {
                deleteBusy = false
            }
        }
    }

    DisposableEffect(lifecycleOwner, account) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && account != null) {
                refreshKey += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(account, refreshKey) {
        val acc = account ?: return@LaunchedEffect
        loading = true
        error = ""
        try {
            val (c, s) = withContext(Dispatchers.IO) {
                val api = TvApi(acc.server, acc.token)
                Pair(api.categories(), api.library())
            }
            categories = c
            allSeries = s
        } catch (e: CancellationException) {
            // 账号切换或刷新导致协程取消，不是加载失败
            throw e
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
        // 历史记录只读本机；评分来自服务端（与 Web 端共享），断网时回退本机缓存
        history = prefs.history(acc.server, acc.username)
        sortMode = prefs.sortMode(acc.server, acc.username)
        coverLayout = prefs.coverLayout(acc.server, acc.username)
        try {
            val cloud = withContext(Dispatchers.IO) { TvApi(acc.server, acc.token).ratings() }
            ratings = cloud
            prefs.cacheRatings(acc.server, acc.username, cloud)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ratings = prefs.ratings(acc.server, acc.username)
        }
    }

    // 遥控器返回键统一处理：先退子页面，到首页/登录页时弹窗确认是否退出 App
    BackHandler(enabled = showExitConfirm) { showExitConfirm = false }
    BackHandler(enabled = deletePrompt != null) { deletePrompt = null }
    BackHandler(enabled = !showExitConfirm && deletePrompt == null) {
        when {
            selectedSeries != null -> selectedSeries = null
            showHistory -> showHistory = false
            showSearch -> showSearch = false
            else -> showExitConfirm = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val current = account
        if (current == null) {
            LoginScreen(prefs = prefs, onLogin = { acc ->
                account = acc
                selectedCategory = null
                selectedSeries = null
                showHistory = false
                showSearch = false
                showExitConfirm = false
                refreshKey += 1
            })
        } else {
            val series = selectedSeries
            if (series != null) {
                DetailScreen(
                    series = series,
                    history = history,
                    coverLayout = coverLayout,
                    rating = ratings[series.id] ?: 0,
                    onRate = { stars ->
                        val prev = ratings
                        val next = if (prev[series.id] == stars) 0 else stars
                        ratings = if (next == 0) prev - series.id else prev + (series.id to next)
                        scope.launch {
                            try {
                                val cloud = withContext(Dispatchers.IO) {
                                    TvApi(current.server, current.token).setRating(series.id, next)
                                }
                                ratings = cloud
                                prefs.cacheRatings(current.server, current.username, cloud)
                                statusToast = if (next > 0) "已评分 $next 星" else "已取消评分"
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                ratings = prev
                                statusToast = "评分保存失败：${e.message ?: "请求失败"}"
                            }
                        }
                    },
                    canDelete = current.isAdmin,
                    onDeleteSeries = { s -> openDeleteConfirm(current, DeleteTarget.SeriesTarget(s)) },
                    onDeleteEpisode = { s, ep -> openDeleteConfirm(current, DeleteTarget.EpisodeTarget(s, ep)) },
                    onBack = { selectedSeries = null },
                    onPlay = { s, ep, resumeSec ->
                        val intent = Intent(ctx, PlayerActivity::class.java).apply {
                            putExtra("url", ep.playUrl)
                            putExtra("server", current.server)
                            putExtra("username", current.username)
                            putExtra("seriesId", s.id)
                            putExtra("seriesName", s.name)
                            putExtra("categoryId", s.categoryId)
                            putExtra("episodeLabel", ep.label)
                            putExtra("resumeMs", (resumeSec * 1000).toLong())
                            putStringArrayListExtra("episodeLabels", ArrayList(s.episodes.map { it.label }))
                            putStringArrayListExtra("episodeUrls", ArrayList(s.episodes.map { it.playUrl }))
                            putExtra("episodeIndex", s.episodes.indexOfFirst { it.label == ep.label && it.fileName == ep.fileName }.coerceAtLeast(0))
                        }
                        ctx.startActivity(intent)
                    }
                )
            } else if (showHistory) {
                HistoryScreen(
                    history = history,
                    allSeries = allSeries,
                    onBack = { showHistory = false },
                    onOpenSeries = { selectedSeries = it },
                    onDelete = { rec ->
                        prefs.deleteProgress(current.server, current.username, rec)
                        history = prefs.history(current.server, current.username)
                    },
                    onClear = {
                        prefs.clearHistory(current.server, current.username)
                        history = prefs.history(current.server, current.username)
                    }
                )
            } else if (showSearch) {
                SearchScreen(
                    allSeries = allSeries,
                    onBack = { showSearch = false },
                    onOpenSeries = { selectedSeries = it }
                )
            } else {
                val hasSavedPassword = prefs.savedPassword(current.server, current.username).isNotBlank()
                HomeScreen(
                    account = current,
                    categories = categories,
                    allSeries = allSeries,
                    history = history,
                    loading = loading,
                    error = error,
                    switchLabel = if (hasSavedPassword) "切换账号" else "退出登录",
                    selectedCategory = selectedCategory,
                    ratings = ratings,
                    sortMode = sortMode,
                    coverLayout = coverLayout,
                    onSelectCategory = { selectedCategory = it },
                    onOpenSeries = { selectedSeries = it },
                    onOpenHistory = { showHistory = true },
                    onOpenSearch = { showSearch = true },
                    onSortModeChange = { mode ->
                        prefs.saveSortMode(current.server, current.username, mode)
                        sortMode = mode
                    },
                    onCoverLayoutChange = { layout ->
                        prefs.saveCoverLayout(current.server, current.username, layout)
                        coverLayout = layout
                    },
                    onRetry = { refreshKey += 1 },
                    onSwitchAccount = {
                        // 未保存密码时等同于退出登录：清掉该账号与 token，快速切换列表不再可一键进入
                        if (!hasSavedPassword) {
                            prefs.removeAccount(current.server, current.username)
                        }
                        account = null
                        selectedCategory = null
                        selectedSeries = null
                        showHistory = false
                        showSearch = false
                    }
                )
            }
        }

        val prompt = deletePrompt
        if (prompt != null && current != null) {
            DeleteConfirmDialog(
                title = prompt.title,
                target = prompt.name,
                detail = prompt.detail,
                busy = deleteBusy,
                onConfirm = { executeDelete(current, prompt) },
                onCancel = { deletePrompt = null }
            )
        }

        if (showExitConfirm) {
            ExitConfirmDialog(
                onConfirm = { (ctx as? ComponentActivity)?.finish() },
                onCancel = { showExitConfirm = false }
            )
        }

        if (statusToast.isNotBlank()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 36.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(
                    statusToast,
                    color = TextMain,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xDD2E1A22))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}
