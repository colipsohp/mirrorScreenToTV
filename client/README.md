# 投屏助手（MirrorScreenToTV）

基于 **DLNA/UPnP Media Renderer** 的安卓机顶盒电视投屏接收端软件。手机视频 App（B站 / 优酷 / 爱奇艺 / 腾讯视频 / 芒果TV 等）点击「投屏」即可发现本设备并投屏播放。

需求来源：[PRD/0-电视投屏软件产品需求.md](../PRD/0-电视投屏软件产品需求.md)

## 功能

- SSDP 设备发现（应答 M-SEARCH、周期 NOTIFY alive / byebye）
- UPnP AVTransport / ConnectionManager / RenderingControl 服务
- GENA 事件订阅与 LastChange 状态上报（进度/状态/音量）
- Media3 ExoPlayer 播放（HLS / MP4 / DASH，支持自定义请求头）
- 前台服务保活 + 开机自启
- TV 端界面：设备状态卡 / 全屏播放 / OSD / 设置页

## 目录结构

```
client/                      Android 工程
├── app/src/main/java/com/example/mirrortv/
│   ├── ssdp/                SSDP 发现（PRD §8.1）
│   ├── upnp/                设备描述 / SCPD（PRD §8.2 / §8.4）
│   ├── soap/                SOAP 解析 / 响应（PRD §8.3）
│   ├── service/             AVTransport 状态机 / CM / RC / LastChange（PRD §8.3 / §8.5）
│   ├── eventing/            GENA 事件管理（PRD §8.5）
│   ├── http/                迷你 HTTP 服务器 + UPnP 控制路由
│   ├── player/              ExoPlayer 桥接（PRD §9）
│   ├── engine/              引擎协调（§5.3 / §6）
│   ├── service/             前台服务 / 开机自启
│   └── ui/                  主界面 / 设置（PRD §10）
└── app/src/test/            JVM 单元测试（协议逻辑）
```

## 构建

要求：JDK 17、Android SDK（compileSdk 35）。

```bash
cd client
gradle wrapper        # 首次：生成 wrapper（或用系统 gradle）
./gradlew assembleDebug
./gradlew testDebugUnitTest     # 运行单元测试
```

产物：`app/build/outputs/apk/debug/app-debug.apk`，安装到安卓机顶盒即可。

## 使用

1. 在机顶盒上打开「投屏助手」（或开机自启），电视显示设备名称与 IP。
2. 手机与机顶盒连接**同一 WiFi**（同一网段；路由器不能开 AP 隔离）。
3. 手机视频 App 播放页点击「投屏」，选择设备名称（默认「客厅电视」）。
4. 电视开始播放，手机端可暂停 / 继续 / 拖动进度 / 调音量 / 退出投屏。

## 常见问题

- **手机搜不到设备**：检查手机与机顶盒是否同一 WiFi / 网段；路由器是否开启「AP 隔离 / 客户端隔离」。
- **部分内容无法投屏**：受 DRM 版权保护或厂商私有协议的内容（如部分直播）可能无法播放，属正常限制。
- **服务被杀**：在盒子系统设置中允许本应用自启动 / 后台运行。
