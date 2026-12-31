package com.yangyuanlife.tvsrv.tv.ui

// TV 焦点高亮规范（所有新页面/新功能必须遵守）：
// 1. 可交互元素一律复用本文件的 FocusCard / PrimaryButton / TvActionButton / TvTextField，
//    不要在页面里自行拼装 Modifier.clickable / Button / OutlinedTextField。
// 2. 焦点状态必须由单一 MutableInteractionSource + collectIsFocusedAsState() 驱动，
//    配合 Modifier.clickable(interactionSource = ..., indication = null)。
// 3. 严禁把 .focusable().onFocusChanged{} 与未传 interactionSource 的 .clickable{} 叠加：
//    clickable 会创建独立焦点节点，onFocusChanged 监听不到，遥控器移动将完全没有高亮。
// 4. 焦点反馈必须「移动即高亮」：橙色粗边框 + SurfaceFocus 提亮 + 橙色发光阴影 + 放大；
//    不要等到点击/激活态才变化。

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0B0D12)
val Surface = Color(0xFF161B26)
val SurfaceHi = Color(0xFF222A3A)
val SurfaceFocus = Color(0xFF2E3B54)
val Accent = Color(0xFFFF7A3D)
val AccentEnd = Color(0xFFE8453C)
val TextMain = Color(0xFFF5F6FA)
val TextMuted = Color(0xFF9AA3B5)
val BorderColor = Color(0xFF2C3546)
val OkColor = Color(0xFF52C41A)

private val TvColors = darkColorScheme(
    primary = Accent,
    background = Bg,
    surface = Surface,
    onBackground = TextMain,
    onSurface = TextMain,
    onPrimary = Color.White,
    error = Color(0xFFFF6B6B)
)

@Composable
fun TvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TvColors, content = content)
}

@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rounded: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = modifier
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
                if (focused) 22.dp else 0.dp,
                shape = RoundedCornerShape(rounded),
                ambientColor = Accent,
                spotColor = Accent,
                clip = false
            )
            .clip(RoundedCornerShape(rounded))
            .border(
                width = if (focused) 4.dp else 1.dp,
                color = if (focused) Accent else BorderColor,
                shape = RoundedCornerShape(rounded)
            )
            .background(if (focused) SurfaceFocus else Surface),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .graphicsLayer {
                scaleX = if (focused) 1.05f else 1f
                scaleY = if (focused) 1.05f else 1f
            }
            .shadow(
                if (focused) 22.dp else 8.dp,
                shape = RoundedCornerShape(10.dp),
                ambientColor = Accent,
                spotColor = Accent,
                clip = false
            )
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.horizontalGradient(
                    if (!enabled) listOf(BorderColor, BorderColor)
                    else listOf(Accent, AccentEnd)
                )
            )
            .border(
                width = if (focused) 3.dp else 0.dp,
                color = Color.White,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 32.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TvActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = Accent
) {
    FocusCard(onClick = onClick, modifier = modifier.height(46.dp), rounded = 8.dp) {
        Text(text, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = if (focused) 1.02f else 1f
                scaleY = if (focused) 1.02f else 1f
            }
            .shadow(
                if (focused) 18.dp else 0.dp,
                shape = RoundedCornerShape(10.dp),
                ambientColor = Accent,
                spotColor = Accent,
                clip = false
            )
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) Accent else BorderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .background(if (focused) SurfaceFocus else Surface)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 13.sp) },
            singleLine = true,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                disabledBorderColor = Color.Transparent,
                errorBorderColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = TextMain,
                unfocusedTextColor = TextMain,
                cursorColor = Accent,
                focusedLabelColor = Accent,
                unfocusedLabelColor = TextMuted
            ),
            textStyle = TextStyle(fontSize = 16.sp, color = TextMain),
            interactionSource = interactionSource,
            modifier = Modifier.fillMaxWidth().let { m ->
                if (focusRequester != null) m.focusRequester(focusRequester) else m
            }
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = TextMain,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(bottom = 12.dp)
    )
}

@Composable
fun LoadingBox(text: String = "正在加载…") {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(32.dp)
    ) {
        CircularProgressIndicator(color = Accent, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(12.dp))
        Text(text, color = TextMuted, fontSize = 14.sp)
    }
}

@Composable
fun MessageText(text: String, color: Color = TextMuted, size: Int = 14) {
    Text(
        text = text,
        color = color,
        fontSize = size.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Start
    )
}

/** 遥控器返回键退出确认：默认焦点在「否」，避免误按直接退出。 */
@Composable
fun ExitConfirmDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancelFocus.requestFocus() }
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
            Text("确定要退出 TVSrv 吗？", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text("按遥控器「是」退出应用，「否」继续观看", color = TextMuted, fontSize = 15.sp)
            Spacer(Modifier.height(24.dp))
            Row {
                FocusCard(
                    onClick = onConfirm,
                    modifier = Modifier.width(140.dp).height(48.dp),
                    rounded = 8.dp
                ) {
                    Text("是 · 退出", color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(16.dp))
                FocusCard(
                    onClick = onCancel,
                    modifier = Modifier
                        .focusRequester(cancelFocus)
                        .width(140.dp).height(48.dp),
                    rounded = 8.dp
                ) {
                    Text("否 · 继续", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** 物理删除确认：默认焦点在「取消」，防止遥控器误按；确认后删除服务端磁盘文件，不可恢复。 */
@Composable
fun DeleteConfirmDialog(
    title: String,
    target: String,
    detail: String,
    busy: Boolean = false,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancelFocus.requestFocus() }
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xDD0B0D12)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(620.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Surface)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, color = Color(0xFFFF6B6B), fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                target,
                color = TextMain,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(detail, color = TextMuted, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            Text("将永久删除服务端磁盘上的物理文件，无法恢复！", color = Color(0xFFFF9B9B), fontSize = 15.sp)
            Spacer(Modifier.height(24.dp))
            Row {
                FocusCard(
                    onClick = onConfirm,
                    modifier = Modifier.width(160.dp).height(50.dp),
                    rounded = 8.dp
                ) {
                    Text(
                        if (busy) "删除中…" else "永久删除",
                        color = Color(0xFFFF6B6B),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(18.dp))
                FocusCard(
                    onClick = onCancel,
                    modifier = Modifier
                        .focusRequester(cancelFocus)
                        .width(160.dp).height(50.dp),
                    rounded = 8.dp
                ) {
                    Text("取消", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
