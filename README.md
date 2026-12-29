<div align="center">

# 鼠兜

**鼠群的安卓 App：论坛的讨论、保研的截止时间和往届经验，合在一起**

[![版本](https://img.shields.io/github/v/release/mousebaoyan/mousepocket?label=%E7%89%88%E6%9C%AC&color=2b7a6b)](https://github.com/mousebaoyan/mousepocket/releases/latest)
[![安卓](https://img.shields.io/badge/%E5%AE%89%E5%8D%93-10%20%E5%8F%8A%E4%BB%A5%E4%B8%8A-2b7a6b)](#下载)
[![许可证](https://img.shields.io/badge/%E8%AE%B8%E5%8F%AF%E8%AF%81-MIT-ef9f70)](LICENSE)

[下载](#下载) · [更新日志](CHANGELOG.md) · [鼠洞论坛](https://bbs.mousebaoyan.cn) · [鼠钟](https://ddl.mousebaoyan.cn) · [鼠群官网](https://mousebaoyan.cn/)

<img src="docs/images/today-peak.webp" width="24%" alt="今天：日期条、今天截止的项目、收到的回复和最新话题">
<img src="docs/images/thread-chat.webp" width="24%" alt="帖子：回复按对话排列，标出上次读到的位置">
<img src="docs/images/time.webp" width="24%" alt="院校：按截止日期排列的项目">
<img src="docs/images/plan.webp" width="24%" alt="计划：活动日历和各项目的下一步，标出时间冲突">

</div>

## 简介

鼠兜将[鼠洞](https://bbs.mousebaoyan.cn)的讨论、[鼠钟](https://ddl.mousebaoyan.cn)的截止时间和[官网](https://mousebaoyan.cn)的经验按同学们要做的事重新组织，在手机上用一个 App 完成，不必在几个网页之间切换。

- **不漏截止**：想报的项目到期前响铃提醒，断网时同样有效；学院更改时间后及时通知。
- **跟上讨论**：「今天」汇总上次打开之后的新话题，几分钟即可看完；帖子像聊天记录一样排列，从上次读到的位置继续。
- **查询经验**：每所学校一页，招生通知、相关讨论和往届经验放在一起；一次搜索同时查找学校、项目、帖子和保研资料。
- **记录进度**：记录每个项目的报名进度，在日历上查看后续活动，时间冲突时标出。
- **轻便**：安装包约 3MB，不接入第三方 SDK；看过的内容断网时仍可查看，未发出的回复联网后自动发送。

回复、发帖、投票、收藏等论坛功能均可在 App 内完成；版主和管理员也可以在 App 内管理帖子和成员。

## 下载

正在公测，支持 Android 10 及以上的手机。

| 来源 | 说明 |
| --- | --- |
| [GitHub](https://github.com/mousebaoyan/mousepocket/releases/latest) | 首选 |
| [AtomGit](https://atomgit.com/mousebaoyan/mousepocket/releases) | GitHub 无法打开或下载较慢时使用 |

安装后使用鼠洞账号登录，登录一次即可同时使用鼠洞和鼠钟；未登录时可以查看公开内容。后续版本在 App 内提示更新。意见和问题请发布到鼠洞的[反馈建议](https://bbs.mousebaoyan.cn/b/feedback)版块。

## 本地开发

需要 JDK 21 和 Android SDK 37.1，运行全部检查还需要 Node.js 22.18 及以上。

```sh
./gradlew :app:assembleDebug   # 开发用的安装包，连接本机的网站
./gradlew :core:test           # 业务逻辑的测试，几秒完成
./check.sh                     # 测试、lint 和安装包大小，提交前需要通过
```

开发用的安装包只连接本机的[鼠洞](https://github.com/mousebaoyan/mousehole)、[鼠钟](https://github.com/mousebaoyan/mouseclock)和[官网](https://github.com/mousebaoyan/mousebaoyan.github.io)，端口和其他命令见 [AGENTS.md](AGENTS.md#命令)。代码分为两部分：`core` 是不依赖安卓的 Kotlin，负责数据、同步和合并；`app` 是 Jetpack Compose 界面和系统功能。

## 文档

| 文档 | 内容 |
| --- | --- |
| [总体设计](docs/design.md) | 目标、决策、架构、数据的合并、登录、技术选型、接口兼容、发布、安全与隐私、性能、路线图 |
| [体验设计](docs/experience.md) | 每个页面的内容、操作、颜色、动效和文案 |
| [通知与提醒](docs/reminders.md) | 闹钟、后台连接和通知的规则 |
| [更新日志](CHANGELOG.md) | 每个版本的变化 |
| [AGENTS.md](AGENTS.md) | 开发规范：文档索引、命令、代码要求，适用于开发者和编码 agent |

## 相关项目

- [鼠洞](https://github.com/mousebaoyan/mousehole)：鼠群的论坛和账号中心
- [鼠钟](https://github.com/mousebaoyan/mouseclock)：收集各学院的保研通知和截止时间
- [鼠群官网](https://mousebaoyan.cn/)（[源码](https://github.com/mousebaoyan/mousebaoyan.github.io)）：保研日历、资源和往届经验

## 许可证

代码按 [MIT](LICENSE) 开源。安装包中包含以下开源项目：Kotlin、kotlinx 的几个库、AndroidX、OkHttp、Coil、ZXing（均为 [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0)）。
