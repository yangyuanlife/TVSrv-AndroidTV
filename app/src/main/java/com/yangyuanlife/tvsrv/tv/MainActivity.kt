package com.yangyuanlife.tvsrv.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yangyuanlife.tvsrv.tv.ui.DetailScreen
import com.yangyuanlife.tvsrv.tv.ui.HomeScreen
import com.yangyuanlife.tvsrv.tv.ui.LoginScreen
import com.yangyuanlife.tvsrv.tv.ui.LoadingBox
import com.yangyuanlife.tvsrv.tv.ui.TvTheme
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
    var checked by remember { mutableStateOf(false) }
    var selectedSeries by remember { mutableStateOf<Series?>(null) }
    var history by remember { mutableStateOf<List<Progress>>(emptyList()) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val saved = prefs.activeAccount()
        if (saved != null) {
            val ok = withContext(Dispatchers.IO) {
                try { TvApi(saved.server, saved.token).me() } catch (_: Exception) { false }
            }
            if (ok) account = saved else prefs.setActive(null)
        }
        checked = true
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
        val h = withContext(Dispatchers.IO) {
            try { TvApi(acc.server, acc.token).history() } catch (_: Exception) { emptyList() }
        }
        history = h
    }

    val current = account
    if (!checked) {
        LoadingBox("正在启动 TVSrv…")
    } else if (current == null) {
        LoginScreen(prefs = prefs, onLogin = { acc ->
            account = acc
            selectedSeries = null
            refreshKey += 1
        })
    } else {
        val series = selectedSeries
        if (series != null) {
            BackHandler { selectedSeries = null }
            DetailScreen(
                series = series,
                history = history,
                onBack = { selectedSeries = null },
                onPlay = { s, ep, resumeSec ->
                    val intent = Intent(ctx, PlayerActivity::class.java).apply {
                        putExtra("url", ep.url)
                        putExtra("server", current.server)
                        putExtra("token", current.token)
                        putExtra("seriesId", s.id)
                        putExtra("seriesName", s.name)
                        putExtra("categoryId", s.categoryId)
                        putExtra("episodeLabel", ep.label)
                        putExtra("resumeMs", (resumeSec * 1000).toLong())
                    }
                    ctx.startActivity(intent)
                }
            )
        } else {
            BackHandler { (ctx as? ComponentActivity)?.finish() }
            HomeScreen(
                account = current,
                refreshKey = refreshKey,
                onOpenSeries = { selectedSeries = it },
                onSwitchAccount = {
                    prefs.setActive(null)
                    account = null
                    selectedSeries = null
                }
            )
        }
    }
}
