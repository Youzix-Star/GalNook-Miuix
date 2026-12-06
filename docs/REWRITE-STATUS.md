# Miuix OS4 重写状态

> 更新：2026-12-06。全部页面已从 Material3 迁移到 Miuix 0.9.5-rc04（OS4 玻璃语言）。

## 总览

- 包名 `top.youzix.gal`，应用名 GalNook，minSdk 28 / compileSdk 37.2 / targetSdk 37
- AGP 9.5.3 · Kotlin 2.5.0 · Gradle 9.6.1 · JDK 21
- 依赖：Miuix 0.9.5-rc04（ui / glass / nav / icons-symbol / preference / material / blur / squircle）
- 业务层（data / core / service / 数据库 / 下载引擎 / Supabase / 网盘解析 / worker / local-patch）原样保留，仅包名替换
- 许可：GPLv3（`LICENSE`）+ 上游 MIT 声明与署名（`NOTICE`）
- 构建：仅 GitHub Actions（`.github/workflows/build.yml`），固定签名 release APK + artifact，本地不构建

## 页面迁移对照

| 旧 UI（Material3） | 新 UI（Miuix / OS4） |
|---|---|
| MainActivity + navigation-compose | `ui/GalApp.kt` + `ui/navigation/GalNavHost.kt`（miuix-nav） |
| M3 主题 / Palette / Tokens | `ui/theme/GalTheme.kt` + `GalPalettes.kt`（动态取色 / 5 套内置配色） |
| HomeScreen | `ui/screens/home/HomeScreen.kt`（推荐 pager + 三排横滑） |
| WorksScreen / TagWorksScreen | `ui/screens/works/*`（搜索/筛选/分页/R18 提示/标签页） |
| DetailScreen | `ui/screens/detail/*`（模糊背景 + 5 tab + 下载/推送/预览/已安装弹窗） |
| RoutesScreen + RouteOverlayService | `ui/screens/routes/RoutesScreen.kt` + Compose 悬浮窗（拖动/长按缩放） |
| ProfileScreen + UserCenter/MyFiles/Upload/Redeem + Auth | `ui/screens/profile/*` |
| PermissionsScreen | `ui/screens/settings/PermissionsScreen.kt` |
| SettingsScreen 全家桶 | `ui/screens/settings/*`（外观/内容/通用/权限/网盘/代理/关于/致谢） |
| DownloadsScreen | `ui/screens/downloads/DownloadsScreen.kt` |
| BrowserScreen + PanResolveScreen + PanAccounts/PanLogin | `ui/screens/browser/*`、`ui/screens/pan/*` |
| GlobalUpdateDialog / 免责声明 / 崩溃弹窗 / Splash / 剪贴板分享 | `ui/GalApp.kt` + `ui/screens/profile/ShareClipboardHost.kt` |
| Components.kt / Theme.kt / Palette.kt | `ui/components/*`、`ui/icons/GalIcons.kt`、`ui/theme/*` |

旧项目里的死代码/未接线页面没有迁移（与新实现一致）：
- `SupabaseConnectionScreen`（旧版未注册任何路由）
- `BuiltLauncherDialog` / `LocalSplashScreen` / `LocalState` UI（旧版本地模式已拆分到独立 App，入口恒为 false）
- `ProxySettingsScreen` 现在补了设置主页入口（旧版不可达）

## Miuix / OS4 使用点

- **预测性返回**：`miuix-nav` 驱动，Android 预测返回手势与页面转场共享同一 float；浏览器/网盘解析层打开时自动让出返回手势
- **组件展开动画**：作品卡片 → 详情页使用 `Component expansion`（`Modifier.navTransitionSource` + `NavTransitions.expansion`）
- **玻璃顶栏**：`GlassTopAppBar`（Android 13+；低版本自动退化标准栏），带折叠标题动画与胶囊按钮
- **玻璃底栏**：`GlassNavigationBar` 悬浮胶囊（带拖动指示器动画）
- **图标**：全部使用 `MiuixIcons.Symbol.*`（可变字重），`GalIcons` 统一映射
- **动效**：页面转场、Dialog/Sheet 动效、按压反馈、Tab 指示器均为 Miuix 内置动画
- 全屏层（浏览器/网盘解析）与全局弹窗走根 Scaffold 的 popup host，保证从任意页面打开都能显示

## 构建 / 签名

- Actions 工作流：`.github/workflows/build.yml`（push/PR/手动触发）
- 固定签名 secrets：`GALNOOK_KEYSTORE_BASE64`（base64 文本）、`GALNOOK_STORE_PASSWORD`、`GALNOOK_KEY_ALIAS`、`GALNOOK_KEY_PASSWORD`
- 产物：Actions run 里的 `GalNook-Miuix-apk` artifact（release、minify、固定证书 `CN=GalNook-Miuix`）
- 服务端点可用仓库/环境变量注入（Supabase / Worker / VNDB / CnGal / Ymgal），留空则对应功能停用

## 已知取舍

- 玻璃背景模糊需要 backdrop 采样；当前玻璃顶栏/底栏使用 null backdrop 的玻璃材质回退（低版本与无采样时呈现半透明表面），未对所有页面建立整页 backdrop 采样
- 旧版“本地模式”相关 UI 属于已拆分到 GalBuilt 的死代码，未恢复
- 评论/收藏/评分输入在旧版详情页没有 UI，本次未新增
