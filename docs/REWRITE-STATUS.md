# Miuix OS4 重写进度

> 这份文件给后续继续开发的会话/贡献者看：记录已完成、约定与剩余工作。
> 更新日期：2026-12-06

## 已完成

- 仓库骨架：`top.youzix.gal` 包名、AGP 9.5.3 / Kotlin 2.5.0 / Gradle 9.6.1 / compileSdk 37.2 / minSdk 28 / JDK 21
- 依赖：Miuix 0.9.5-rc04（ui / glass / nav / icons-symbol / preference / material / blur / squircle）
- 数据层、core、service、worker、local-patch 原样保留（仅包名替换）
- 许可：GPLv3（`LICENSE`）+ 上游 MIT 声明（`NOTICE`）
- CI：`.github/workflows/build.yml`，GitHub Actions 构建固定签名 release APK 并上传 artifact
  - 固定签名 keystore 通过仓库 Secrets 注入：`GALNOOK_KEYSTORE_BASE64`（base64 文本）/ `GALNOOK_STORE_PASSWORD` / `GALNOOK_KEY_ALIAS` / `GALNOOK_KEY_PASSWORD`
  - 注意：secret 必须存 **base64 文本**；直接存二进制会让 workflow 启动阶段失败
- 导航：`miuix-nav` + Android predictive back（`ui/navigation/GalNavHost.kt`）、`GalRoute` 全量路由、`GalTabs` 底栏
- 主题：`ui/theme/GalTheme.kt`（Miuix ThemeController；动态取色 / 5 套内置 palette）
- 通用组件：`ui/components/GalUi.kt`（图标、顶栏、卡片、评分、封面、错误弹窗、chip、空/加载态）
- 图标：`ui/icons/GalIcons.kt`（全部 Miuix Symbol 图标，含转 ImageVector 的 Vectors）
- 页面（Miuix 重写完成）：
  - 首页 `ui/screens/home/HomeScreen.kt`（编辑推荐 pager + 最近/本周/高分三排）
  - 作品页 `ui/screens/works/WorksScreen.kt`（搜索/模式 chip/排序/3 列网格/分页/筛选面板/R18 提示）
  - 标签作品页 `ui/screens/works/TagWorksScreen.kt`
  - 作品详情 `ui/screens/detail/*`（模糊背景 + 封面信息 + 5 tab：概览/画廊/角色/关联/攻略；下载弹窗/测速/资源站折叠、已安装检测、推送、walkthrough 预览导入、角色详情/表情包、全屏图片查看）
  - 攻略页 `ui/screens/routes/RoutesScreen.kt`（全部路线/作品路线、节点卡、新增节点/删除路线、悬浮查看权限）
  - 悬浮攻略窗 `service/RouteOverlayService.kt`（Compose+Miuix 重写：拖动/长按缩放/常驻通知）
  - 卡片→详情使用 `miuix-nav` Component expansion（`navTransitionSource` + `NavTransitions.expansion`）
- 全局：Splash、免责声明、崩溃弹窗、更新弹窗、状态栏沉浸（`ui/GalApp.kt`）

## 待重写（当前为 `GalPlaceholderScreen` 占位）

1. 我的 `ProfileScreen` + 用户中心/我的文件/上传/兑换 `UserCenterScreen` + `AuthScreen`
2. 设置套件 `SettingsScreen`（外观/内容/通用/权限/网盘解析/网盘账号/代理/关于/致谢）
3. 下载管理 `DownloadsScreen`
4. 应用内浏览器 `BrowserScreen` + 网盘解析 `PanResolveScreen` + 网盘账号登录
5. 全局覆盖层：第三方站点提示、应用内浏览器、网盘解析、剪贴板分享（ShareClipboardHost）
6. OS4 玻璃化 polish 阶段：
   - 顶栏/底栏 → `GlassTopAppBar` / `GlassNavigationBar`（backdrop 采样）
   - 详情/弹层用 `GlassCard`、`GlassBottomSheet`、`GlassDialog`、`GlassPopup`
   - 列表卡片按压反馈统一 Miuix 风格
7. 收尾：README 截图/功能说明、应用图标适配、Release 发布说明

## 约定

- 所有 UI 文案保持简体中文，与旧版行为对齐（详见 `galnook-specs` 规格，若不存在则直接读旧源码 `galnook-src`）
- 数据层 API 不随意改动；需要新状态时在 `GalViewModel` 中补充
- 不使用 Material3 / material-icons（依赖已移除）；图标走 `GalIcons`，不要直接 import symbol 文件
- 页面骨架统一 `GalPageScaffold`；错误统一 `GalErrorDialog`；空态 `GalEmptyState`；加载 `GalLoadingBox`
- 进度/状态字段见 `GalViewModel` 的 StateFlow（home/works/tagWorks/detail/routes/profile/settings/downloads/update/local）
