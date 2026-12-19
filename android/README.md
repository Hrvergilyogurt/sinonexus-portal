# SinoNexus Android App

《中国政商生态、派系观察与二十一大推演全景门户》的安卓原生混合壳客户端（Kotlin + Jetpack Compose + WebView）。

## 核心特性

1. **离线内置 + 自动在线热更新**
   - 编译时通过 Gradle 任务 `syncPortalAsset` 自动将仓库根目录的 `../index.html` 打包进 APK（仓库内不重复提交 2.5 MB 副本）。
   - 断网可直接完整查阅全部 13 个板块与 68 份深度专报。
   - 冷启动后台静默向 `https://hrvergilyogurt.github.io/sinonexus-portal/index.html` 发起条件请求（`ETag` / `Last-Modified` + SHA-256 校验），仅在周日更新或内容变动时增量替换本地缓存；下载完成后弹出顶部刷新条，一键生效，且可在「更多」面板随时手动检查更新或回退至内置离线快照。
   - 通过 `WebViewAssetLoader` 挂载在统一虚拟域名 `https://appassets.androidplatform.net/portal/index.html`，确保 `localStorage` 与 `history.replaceState` 在离线版与热更新版之间无缝保留。

2. **原生底部导航栏 & 智能返回键**
   - 底部 5 栏直达：**总览 / 专报 / 落马 / 关系网 / 更多**。
   - 点击「更多」弹出深色抽屉面板，覆盖其余 9 个监测板块（二十一大、派系、政商网、房企化债、金融机构、风险评估、家族资本、宗教治理、数据测算）以及同步状态、版本标识、浏览器打开入口。
   - 返回键按层级逐级回退：**专报弹窗内部历史栈 → 关闭专报弹窗 → 关闭侧边抽屉 → 站内页面历史 → 返回总览 → 双击退出**。
   - 外部参考链接（L1/L2 报道）自动通过 Chrome Custom Tabs 打开，不污染站内会话。

3. **移动端深度排版适配**
   - 通过运行时注入 `assets/mobile_adapt.css` 与 `assets/mobile_bridge.js` 实现，**不改动桌面端 `index.html`**。
   - 优化窄屏单列网格、顶部快讯条与按钮横向滚动、数据表格自动包裹横向滚动容器（含专报弹窗内动态渲染的表格）、全屏化底部圆角专报弹窗及关系网手势缩放。

4. **GitHub Actions 自动编译**
   - 仓库已配置 `.github/workflows/build-android.yml`：每次推送 `android/**` 或 `index.html` 至 `main`（或手动触发），自动编译并上传 Debug 与 Release APK 构建产物（保留 30 天）。

## 本地编译

```bash
cd android
chmod +x gradlew
./gradlew assembleDebug
```

产物路径：`android/app/build/outputs/apk/debug/app-debug.apk`
