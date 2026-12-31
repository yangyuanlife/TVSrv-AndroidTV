package com.yangyuanlife.tvsrv.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yangyuanlife.tvsrv.tv.ui.DetailScreen
import com.yangyuanlife.tvsrv.tv.ui.ExitConfirmDialog
import com.yangyuanlife.tvsrv.tv.ui.HistoryScreen
import com.yangyuanlife.tvsrv.tv.ui.HomeScreen
import com.yangyuanlife.tvsrv.tv.ui.LoginScreen
import com.yangyuanlife.tvsrv.tv.ui.SearchScreen
import com.yangyuanlife.tvsrv.tv.ui.TvTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var refreshKey by remember { mutableStateOf(0) }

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
        // 历史记录与评分只读本机，不请求服务端
        history = prefs.history(acc.server, acc.username)
        ratings = prefs.ratings(acc.server, acc.username)
        sortMode = prefs.sortMode(acc.server, acc.username)
    }

    // 遥控器返回键统一处理：先退子页面，到首页/登录页时弹窗确认是否退出 App
    BackHandler(enabled = showExitConfirm) { showExitConfirm = false }
    BackHandler(enabled = !showExitConfirm) {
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
                    rating = ratings[series.id] ?: 0,
                    onRate = { stars ->
                        prefs.saveRating(current.server, current.username, series.id, stars)
                        ratings = prefs.ratings(current.server, current.username)
                    },
                    onBack = { selectedSeries = null },
                    onPlay = { s, ep, resumeSec ->
                        val intent = Intent(ctx, PlayerActivity::class.java).apply {
                            putExtra("url", ep.url)
                            putExtra("server", current.server)
                            putExtra("username", current.username)
                            putExtra("seriesId", s.id)
                            putExtra("seriesName", s.name)
                            putExtra("categoryId", s.categoryId)
                            putExtra("episodeLabel", ep.label)
                            putExtra("resumeMs", (resumeSec * 1000).toLong())
                            putStringArrayListExtra("episodeLabels", ArrayList(s.episodes.map { it.label }))
                            putStringArrayListExtra("episodeUrls", ArrayList(s.episodes.map { it.url }))
                            putExtra("episodeIndex", s.episodes.indexOfFirst { it.url == ep.url }.coerceAtLeast(0))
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
                    onSelectCategory = { selectedCategory = it },
                    onOpenSeries = { selectedSeries = it },
                    onOpenHistory = { showHistory = true },
                    onOpenSearch = { showSearch = true },
                    onSortModeChange = { mode ->
                        prefs.saveSortMode(current.server, current.username, mode)
                        sortMode = mode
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

        if (showExitConfirm) {
            ExitConfirmDialog(
                onConfirm = { (ctx as? ComponentActivity)?.finish() },
                onCancel = { showExitConfirm = false }
            )
        }
    }
}
