# GalNook-Miuix

> 用 [Miuix](https://github.com/compose-miuix-ui/miuix)（OS4 玻璃设计语言）把 GalNook 的界面**全部推倒重写**的 Android 客户端。

[![Build APK](https://github.com/Youzix-Star/GalNook-Miuix/actions/workflows/build.yml/badge.svg)](https://github.com/Youzix-Star/GalNook-Miuix/actions/workflows/build.yml)

## 这是什么

GalNook 是一个 Galgame 信息索引与个人记录 App（作品/会社/标签/角色/评分/攻略/资源/云盘/本地库……）。
本项目保留它的数据层与业务逻辑，**删除全部原有 Compose/Material3 界面**，基于 Miuix 0.9.5-rc04 的 OS4 玻璃组件重新实现：

- 全部页面使用 Miuix 组件重写（顶栏、卡片、Preference、下拉、弹窗、底部抽屉……）
- 大量使用 Miuix 内置 Symbol 图标（可变字重）与 Miuix 动效：`DialogMotion` / `SheetMotion` / 展开过渡等
- 使用 `miuix-nav` 的预测性返回（predictive back）与共享展开（Component expansion）过渡：例如从作品卡片展开进入详情页
- 玻璃顶栏 / 玻璃底栏 / 玻璃弹层，在 Android 13 以下自动退化为不透明表面

## 构建

项目**只在 GitHub Actions 上构建**，不在本地运行任何构建命令。

1. 推送代码到 `main` 分支（或手动触发 `Build APK` workflow）。
2. 在 Actions 运行详情里下载 `GalNook-Miuix-apk` artifact。
3. 安装 APK 即可。

### 固定签名（可选但推荐）

在仓库 Secrets 里配置（workflow 会自动生成 `keystore.properties`）：

| Secret | 说明 |
| --- | --- |
| `GALNOOK_KEYSTORE_BASE64` | keystore 的 base64 |
| `GALNOOK_STORE_PASSWORD` | keystore 密码 |
| `GALNOOK_KEY_ALIAS` | key alias |
| `GALNOOK_KEY_PASSWORD` | key 密码 |

没有配置时，release APK 会用 CI 的 debug keystore 签名（可安装，但不保证跨次覆盖升级）。

### 服务端配置（可选）

界面上账号 / 云同步 / 部分元数据源需要服务端点。仓库里不内置端点；需要时在构建环境注入（对应功能留空即停用）：

`GALNOOK_SUPABASE_URL`、`GALNOOK_SUPABASE_KEY`、`GALNOOK_WORKER_URL`、`GALNOOK_VNDB_URL`、`GALNOOK_CNGAL_URL`、`GALNOOK_YMGAL_URL`
（也支持本地 `local.properties` 的 `galnook.*` 键。）

## 当前阶段（精简重写）

正在以 Melox 的代码与设计语言为底子重做：先从首页和动画做起，其他功能暂时精简。

- ✅ 首页：玻璃大标题顶栏（真实背景采样）、推荐大图轮播（镜像倒影 + 缩放跟手）、
  按压回弹、交错入场动画、骨架屏/空态/错误态
- ✅ 设置（极简）：动态取色、5 套内置配色、深色模式、预测性返回、关于
- ✅ 启动欢迎动画、免责声明、崩溃弹窗
- ⏳ 下一阶段：作品列表/详情页动画、搜索、其余功能按需加回

## 已重写页面

首页、作品、标签作品、作品详情（概览/画廊/角色/关联/攻略 + 下载/测速/推送/已安装检测）、攻略路线与悬浮攻略窗、我的、用户中心、我的资源、上传、口令兑换、登录注册、权限、设置全家桶（外观/内容/通用/网盘解析/代理/关于/致谢）、下载管理、应用内浏览器、网盘账号登录与解析结果、更新/免责声明/崩溃/启动页/剪贴板分享。

Miuix / OS4 使用点：预测性返回、组件展开转场（卡片→详情）、玻璃顶栏、玻璃悬浮底栏、可变字重 Symbol 图标、Miuix 弹窗/抽屉动效。

## 技术栈

- Kotlin 2.5.0 / AGP 9.5.3 / Gradle 9.6.1 / JDK 21
- compileSdk 37.2，minSdk 28，targetSdk 37
- Compose + Miuix 0.9.5-rc04（`miuix-ui` / `glass` / `nav` / `icons-symbol` / `preference` / `material` / `blur`）
- Supabase（账号/云存储，可选）、Coil 3、OkHttp

## 来源与协议

- 原项目：[Xiao-youyu/GalNook](https://github.com/Xiao-youyu/GalNook)，MIT License，Copyright (c) 2026 Youyun。
- 本项目整体以 **GNU GPL v3.0** 发布；原项目的 MIT 声明保留在 [NOTICE](NOTICE) 中。
- Miuix 以 Apache-2.0 授权。

## 免责声明

本应用仅提供作品元数据（标题、会社、标签、角色、简介、评分、攻略文本等）的索引与个人记录功能，不存储、不托管、不传播任何游戏本体、破解补丁或汉化补丁。数据版权归各权利方所有。本项目与上游 GalNook 作者及小米公司无隶属关系。
