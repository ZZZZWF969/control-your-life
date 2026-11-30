# 每日掌控 · control-your-life

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84.svg)]()
[![Language](https://img.shields.io/badge/Kotlin%20%2B%20Jetpack%20Compose-2.3-7F52FF.svg)]()

把手机变成掌控生活的工具：记录饮食与运动，到点提醒三餐、每天固定的任务（背单词、吃营养保健品……随你添加）与次日安排，用「系统闹钟 + 应用震动」双保险把你从床上叫起来。

> 仓库主人大学专业为集成电路（IC），并非计算机科班出身；本工程从零到一纯 vibe coding 完成，存在诸多不专业之处，虚心接受批评和建议。

一款个人生活管理 Android 应用——数据全部存在本地，无账号、无云同步、不追踪。唯一的网络出口是你自己配置的 AI 接口（仅用于每日汇总生成建议报告）。数据存哪、怎么备份带走见 [docs/data-storage.md](docs/data-storage.md)（应用内置一键导出/恢复与每周自动备份）。

## 最近更新

### v0.5.0（2026-11-30）· 包装食品能记了，每日任务随你加

**新增**

- **饮食「包装 / 非包装」**：正餐和零食都能选。非包装按饭量三档记，包装填净含量——早餐的盒装奶、面包不必再借「零食」的身份记录，三餐统计与 AI 分析也随之正确
- **每日固定任务**（设置 → 每日固定任务）：自助添加每天要做的事，比如「吃营养保健品」。一个任务可设多个提醒时刻、每个时刻单独打卡，可选「只提醒一次」或「循环到确认」，还能从手机已装应用里点选跳转目标。背单词自动成为其中一条
- **完成时自动记录**：给任务预设一条饮食或运动记录的内容，在今日页点「已完成」时自动补上，免去重复录入；点错了可「取消完成」，自动补的那条一并撤销

**改进与修复**

- 通知渠道「背单词」更名「每日任务」，通知显示任务名（如「该吃营养保健品啦」）
- 今日页日期随回到前台刷新（修：应用在后台过夜后停在昨天）
- 发给 AI 的饮食数据带「包装食品」标记与「常吃包装食品」概要；固定任务数据不发送

> 0.4 系列各版本的完整更新与开发记录：[docs/release-notes/0.4.md](docs/release-notes/0.4.md) · 0.5 系列：[docs/release-notes/0.5.md](docs/release-notes/0.5.md) · 全部历史版本：[CHANGELOG.md](CHANGELOG.md) · 第一次使用？看[新手上手指南](docs/getting-started.md)

## 接下来的计划

- 报告质量与追问质量持续观察调优（提示词在应用内即可定制，无需改代码）
- 真机验收 0.5.0：包装食品录入、每日固定任务的到点提醒与自动记录
- 待办池：NRV 包装食品营养成分表录入（包装标记已落地，剩营养成分表本体）、UI 精修专项、AI 压缩滚动档案等

> 更多待办与远景规划见 [docs/roadmap.md](docs/roadmap.md)。

## 界面

| 今日概览 | 记录与滚轮时间 |
|:---:|:---:|
| ![今日页](docs/screenshots/readme/home-today.png) | ![记录页](docs/screenshots/readme/record.png) |

| 滚轮时间选择 | 起床双保险引导 |
|:---:|:---:|
| ![滚轮](docs/screenshots/readme/time-wheel.png) | ![双保险](docs/screenshots/readme/wake-guide.png) |

| AI 每日报告：分点总评 + 四大板块 | 展开建议：行动摘要 + 依据折叠 |
|:---:|:---:|
| ![AI报告](docs/screenshots/readme/ai-report.png) | ![展开建议](docs/screenshots/readme/ai-report-expanded.png) |

## 构建与安装

| 方式 | 适合谁 |
|---|---|
| Android Studio 打开运行 | 想看代码、改代码的开发者（最省事） |
| 命令行 Gradle 构建 + adb 安装 | 熟悉终端的开发者 |
| 直接安装 APK | 只想用的普通用户（正式版将挂 GitHub Releases） |

> 每种方式的逐步操作、每一步的预期输出、可预见的非预期行为与解决办法，见 **[docs/build-and-install.md](docs/build-and-install.md)**；装好后怎么开始用，看[新手上手指南](docs/getting-started.md)。想省事：双击仓库里的 `script/check-env.bat` 一键自检环境，双击 `script/build-app.bat` 一键构建出 APK。设备要求：Android 15 及以上。

## 技术栈与工程

- Kotlin + Jetpack Compose + Material 3；单模块、无第三方 UI 依赖
- Room（数据库，显式迁移）+ DataStore（轻量设置）
- AlarmManager 精确闹钟 + 通知深链导航

工程分层与模块关系见 [docs/architecture.md](docs/architecture.md)，更多文档索引见 [docs/README.md](docs/README.md)。项目按阶段开发，阶段报告存于 [docs/reports/](docs/reports/)，更新日志见 [CHANGELOG.md](CHANGELOG.md)。

## 开发模型

本工程由仓库主人与 AI 结对完成（vibe coding）。使用过的模型：

- **GLM-5.3** —— 0.4.1 及之前全部代码与文档均与其协作完成
- **GLM-5.4** —— 0.5.0（包装食品录入与每日固定任务）

## 许可

[MIT](LICENSE)
