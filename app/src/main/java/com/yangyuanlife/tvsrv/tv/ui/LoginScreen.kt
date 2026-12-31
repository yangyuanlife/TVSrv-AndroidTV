package com.yangyuanlife.tvsrv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yangyuanlife.tvsrv.tv.ApiException
import com.yangyuanlife.tvsrv.tv.DiscoveredServer
import com.yangyuanlife.tvsrv.tv.LoginResult
import com.yangyuanlife.tvsrv.tv.Prefs
import com.yangyuanlife.tvsrv.tv.SavedAccount
import com.yangyuanlife.tvsrv.tv.ServerDiscovery
import com.yangyuanlife.tvsrv.tv.TvApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LoginScreen(
    prefs: Prefs,
    onLogin: (SavedAccount) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // 默认不保存密码：每次进入登录页密码框为空、保存密码开关关闭，不自动回填
    var server by remember { mutableStateOf(prefs.lastServer()) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rememberPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var discovered by remember { mutableStateOf<List<DiscoveredServer>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var scanHint by remember { mutableStateOf("正在扫描同一局域网的服务端…") }
    val accounts = remember { prefs.accounts().toMutableList() }
    var accountVersion by remember { mutableStateOf(0) }

    fun scanServers() {
        if (scanning) return
        scanning = true
        scanHint = "正在扫描同一局域网的服务端…"
        scope.launch {
            val list = withContext(Dispatchers.IO) { ServerDiscovery.discover(ctx) }
            discovered = list
            if (list.isNotEmpty()) {
                if (server.isBlank()) server = list.first().address
                scanHint = "发现 ${list.size} 个服务端，点选后输入账号密码即可登录"
            } else {
                scanHint = "未自动发现服务端，请确认 TVSrv 已启动且在同一局域网，或手动填写地址"
            }
            scanning = false
        }
    }

    LaunchedEffect(Unit) { scanServers() }

    fun tryQuickLogin(account: SavedAccount) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                val (ok, res) = withContext(Dispatchers.IO) {
                    val api = TvApi(account.server, account.token)
                    if (account.password.isNotBlank()) {
                        val r = api.login(account.username, account.password)
                        true to r
                    } else {
                        val valid = try {
                            api.me()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            false
                        }
                        valid to LoginResult(account.token, account.username, account.isAdmin)
                    }
                }
                if (ok) {
                    val acc = SavedAccount(
                        account.server, res.username, res.token, res.isAdmin, account.password
                    )
                    prefs.rememberServer(account.server)
                    prefs.saveAccount(acc)
                    onLogin(acc)
                } else {
                    error = "「${account.username}」的登录已过期，请在下方重新输入密码"
                    server = account.server
                    username = account.username
                    password = ""
                    rememberPassword = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when (e) {
                    is ApiException -> e.message.orEmpty()
                    else -> "无法连接 ${account.server}：${e.message ?: "未知错误"}"
                }
            } finally {
                busy = false
            }
        }
    }

    fun doLogin() {
        if (busy) return
        val addr = server.trim().let {
            when {
                it.startsWith("http://") || it.startsWith("https://") -> it.trimEnd('/')
                it.isBlank() -> ""
                else -> "http://$it".trimEnd('/')
            }
        }
        if (addr.isBlank() || username.isBlank() || password.isBlank()) {
            error = "请填写服务器地址、用户名和密码"
            return
        }
        busy = true
        error = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val probe = TvApi(addr)
                    if (!probe.ping()) throw ApiException("不是 TVSrv 服务")
                    probe.login(username.trim(), password)
                }
                val account = SavedAccount(
                    addr, result.username, result.token, result.isAdmin,
                    if (rememberPassword) password else ""
                )
                prefs.rememberServer(addr)
                prefs.saveAccount(account)
                onLogin(account)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when (e) {
                    is ApiException -> e.message.orEmpty()
                    else -> {
                        val detail = e.message ?: e.cause?.message ?: "未知错误"
                        "无法连接 $addr：$detail（检查 TCP 8899 是否放行、是否同网段、IP 是否冲突）"
                    }
                }
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 56.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            "TVSrv",
            color = Color.White,
            fontSize = 44.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
        Text("家庭影视服务 · 电视客户端", color = TextMuted, fontSize = 16.sp)
        Spacer(Modifier.height(28.dp))

        accounts.let { list ->
            if (list.isNotEmpty()) {
                Text("快速切换账号", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(list, key = { accountVersion.toString() + it.server + it.username }) { acc ->
                        FocusCard(
                            onClick = { tryQuickLogin(acc) },
                            modifier = Modifier.width(220.dp).height(94.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.Start
                            ) {
                                Text(acc.username, color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    if (acc.isAdmin) "管理员" else "家庭成员",
                                    color = Accent, fontSize = 12.sp
                                )
                                Text(
                                    acc.server.substringAfter("://").take(32),
                                    color = TextMuted, fontSize = 11.sp, maxLines = 1
                                )
                                if (acc.password.isNotBlank()) {
                                    Text("已保存密码", color = OkColor, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (list.any { it.password.isNotBlank() }) {
                        TvActionButton(
                            text = "清除已保存密码",
                            onClick = {
                                prefs.clearAllPasswords()
                                accounts.clear()
                                accounts.addAll(prefs.accounts())
                                accountVersion += 1
                                rememberPassword = false
                                password = ""
                            },
                            modifier = Modifier.width(200.dp),
                            textColor = OkColor
                        )
                    }
                    TvActionButton(
                        text = "清除已保存账号",
                        onClick = {
                            prefs.accounts().forEach { prefs.removeAccount(it.server, it.username) }
                            accounts.clear()
                            accountVersion += 1
                            rememberPassword = false
                            password = ""
                        },
                        modifier = Modifier.width(200.dp),
                        textColor = TextMuted
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        Text("自动发现服务端", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvActionButton(
                text = if (scanning) "扫描中…" else "重新扫描",
                onClick = { scanServers() },
                modifier = Modifier.width(150.dp)
            )
            Spacer(Modifier.width(16.dp))
            Text(scanHint, color = TextMuted, fontSize = 13.sp, maxLines = 2)
        }
        if (discovered.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(discovered, key = { it.address }) { srv ->
                    FocusCard(
                        onClick = {
                            server = srv.address
                            error = ""
                        },
                        modifier = Modifier.width(260.dp).height(86.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                if (server == srv.address) "● ${srv.name}" else srv.name,
                                color = if (server == srv.address) Accent else TextMain,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(srv.address, color = TextMuted, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(22.dp))

        Text("登录到服务器", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.fillMaxWidth(0.52f)) {
            TvTextField(
                value = server,
                onValueChange = { server = it },
                label = "服务器地址（自动发现，或手动输入 http://地址:8899）",
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = "用户名",
                    modifier = Modifier.weight(1f)
                )
                TvTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = "密码",
                    password = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(14.dp))
            RememberPasswordRow(checked = rememberPassword, onToggle = { rememberPassword = !rememberPassword })
            Spacer(Modifier.height(18.dp))
            val canLogin = server.isNotBlank() && username.isNotBlank() && password.isNotBlank() && !busy
            Row(verticalAlignment = Alignment.CenterVertically) {
                LoginButton(ready = canLogin, busy = busy, onClick = { doLogin() })
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(
                        when {
                            busy -> "正在连接服务器…"
                            canLogin -> "已就绪 · 按确认键登录"
                            else -> "填写地址、账号和密码后即可登录"
                        },
                        color = if (canLogin) OkColor else TextMuted,
                        fontSize = 13.sp
                    )
                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, color = Color(0xFFFF6B6B), fontSize = 13.sp, maxLines = 3)
                    }
                }
            }
        }
    }
}

@Composable
private fun RememberPasswordRow(checked: Boolean, onToggle: () -> Unit) {
    FocusCard(onClick = onToggle, modifier = Modifier.width(320.dp).height(72.dp), rounded = 10.dp) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(2.dp, if (checked) Accent else BorderColor, RoundedCornerShape(6.dp))
                    .background(if (checked) Accent else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Text("✓", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("保存密码", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("默认不保存 · 仅存于本机", color = TextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LoginButton(ready: Boolean, busy: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val active = ready && !busy
    Box(
        modifier = Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .graphicsLayer {
                scaleX = if (focused) 1.06f else 1f
                scaleY = if (focused) 1.06f else 1f
            }
            .shadow(
                if (focused) 22.dp else 8.dp,
                shape = RoundedCornerShape(12.dp),
                ambientColor = Accent,
                spotColor = Accent,
                clip = false
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    if (active) listOf(Accent, AccentEnd) else listOf(Surface, SurfaceHi)
                )
            )
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    active -> Accent
                    else -> BorderColor
                },
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 40.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (busy) "正在连接…" else if (active) "▶ 登录" else "登录",
            color = if (active) Color.White else TextMuted,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
