# 精简重写（Melox 风格）状态

> 更新：2026-12-06。上一版全功能 Miuix 重写保留在 tag `v1-custom-rewrite`。

## 方向

用户要求：直接以 Inefy-03/Melox（GPL-3.0）的代码与设计为底子重写，删除/精简 GalNook 功能，
先把最核心的首页与各种动画做出来。

## 已完成（本阶段）

- 新根壳 `ui/GalNookRoot.kt`：单 Compose 层级、玻璃底栏（真实 backdrop 采样）、
  欢迎动画、免责声明/崩溃弹窗走根 Scaffold popup host
- 新首页 `ui/home/GalHomeScreen.kt`：
  - `GlassTopAppBar` 大标题玻璃顶栏，采样滚动内容（真实模糊）
  - 编辑推荐 Hero 轮播：翻页缩放/透明度跟手、封面镜像倒影、按压回弹
  - 三排横向书架（最近游玩/本周热门/高分作品），交错入场动画
  - 骨架屏、空态、错误态、刷新
- 新欢迎页 `ui/welcome/GalWelcomeScreen.kt`：图标弹簧入场 + 呼吸光晕
- 极简设置 `ui/settings/GalSettingsScreen.kt`：动态取色/5 配色/深色模式/预测返回/关于
- 复用 Melox 思路改写的动画：按压回弹、交错入场、镜像倒影、玻璃顶栏/底栏采样
- 保留 GalNook 数据层 / core / service / ViewModel（其他 UI 功能暂时删除）

## 与 Melox 的关系

- 设计语言、玻璃结构、交互/动画模式参考 Melox；相关代码已按 GalNook 数据模型改写
- Melox 为 GPLv3，本项目 GPLv3，兼容；已在 NOTICE 中署名

## 下一步

1. 作品列表/详情页的转场与展开动画（Component expansion）
2. 搜索与筛选（精简版）
3. 按需恢复下载/攻略等模块
