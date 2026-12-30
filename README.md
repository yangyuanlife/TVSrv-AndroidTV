# TVSrv Android TV 客户端

面向 TVSrv 服务端的原生 Android TV 客户端，解决家庭单台电视多成员各自登录、各自播放进度与历史独立的问题。

## 功能

- 局域网自动发现 TVSrv 服务端（UDP 8898 广播），免手工输入地址；同时保留手动填写兜底
- 多账号登录与一键切换（本地保存 token，不保存明文密码）
- 分类首页 → 剧集海报墙 → 详情页（海报、年份/类型、剧情简介、选集）
- 继续观看、选集进度条与已看标记
- Media3 / ExoPlayer 硬解直出，支持 Range，自动断点续播，每 5 秒回传进度到服务端
- 遥控器 D-pad 焦点导航与返回键导航

## 与 TVSrv 服务端的接口对应

| 功能 | 接口 |
|---|---|
| 局域网发现 | `UDP 8898` 广播 `TVSRV_DISCOVER` → 返回服务名/地址/端口 |
| 连接探测 | `GET /api/ping` |
| 登录 / 会话校验 | `POST /api/auth/login`、`GET /api/auth/me` |
| 分类与剧集 | `GET /api/categories`、`GET /api/library?category=` |
| 播放历史 | `GET /api/history`、`POST /api/history` |
| 海报与视频 | `/media/...?token=`（服务端已支持 Range 206） |

## 云端构建 APK

推送到 GitHub 后，Actions 自动构建带 debug 签名的可安装 APK（`app-debug.apk`），可直接在 Android TV / 盒子上安装。

- 每次 push 到主分支：在 Actions 页面下载 Artifact
- 打 tag（如 `v1.0.0`）：自动创建 Release 并挂载 APK

## 本地构建

需要 JDK 17 与 Android SDK（可通过 Android Studio 安装）：

```bash
./gradlew assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 使用

1. 用新版 TVSrv 启动服务（默认同时监听 TCP 8899 与 UDP 8898 发现端口），在网页端创建家庭成员账号并配置分类目录
2. 电视安装 APK 后打开，会自动扫描并列出同一局域网的 TVSrv，点选服务端后只需输入用户名和密码；若跨网段或发现失败，可手动填写地址（如 `http://<服务器IP>:8899`）
3. 每位家庭成员登录后即拥有独立的播放历史与续播进度；回到登录页可一键切换账号

## 说明

- 自动发现要求服务端与电视在同一局域网；Windows/macOS 首次启动若弹防火墙提示，请允许 UDP 8898 与 TCP 8899 访问专用网络
- 本项目不含任何服务器地址、账号密码或密钥；连接信息仅保存在电视本机
- debug 签名 APK 可供家庭自用侧载安装；如需正式发布，可自行配置固定 keystore 并通过 GitHub Secrets 注入签名
