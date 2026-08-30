# 投屏助手（MirrorScreenToTV）

基于 **DLNA/UPnP Media Renderer** 的安卓机顶盒电视投屏接收端软件：手机视频 App（B站 / 优酷 / 爱奇艺 / 腾讯视频 / 芒果TV 等）点击「投屏」即可发现本设备并投屏播放。

## 目录

| 路径 | 说明 |
|---|---|
| [`PRD/`](PRD/0-电视投屏软件产品需求.md) | 产品需求文档（含 DLNA/UPnP 协议实现规格） |
| [`client/`](client/) | Android 机顶盒 App 工程（Kotlin + Media3 ExoPlayer） |
| `tests/` | 测试目录 |

## 使用

1. 构建：`cd client && ./gradlew assembleDebug`（需 JDK 17 + Android SDK，compileSdk 35）
2. APK 产物：`client/app/build/outputs/apk/debug/app-debug.apk`
3. 安装到安卓机顶盒，手机与本机连接同一 WiFi，在视频 App 里点「投屏」选择「客厅电视」即可
4. 单元测试：`cd client && ./gradlew testDebugUnitTest`

详见 [client/README.md](client/README.md) 与 [PRD](PRD/0-电视投屏软件产品需求.md)。
