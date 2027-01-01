# ZeGallery · 拾光

一款把照片、视频和文件留在手机上的 Android 图库。平时按收藏夹和标签整理，换机时让两部手机直接传输原件和分类。无需注册账号。

A local-first Android gallery for photos, videos and files. Organize media offline and transfer your library directly between phones. No account required.

**Android 8.0+**　·　[使用说明](使用说明.txt)　·　[构建与测试](DEVELOPMENT.md)　·　[自定义许可](LICENSE)

## 下载安装

> [!WARNING]
> **1.14.0 是预发布版，尚未经过安卓真机测试。** 更新前请在应用外保留重要原件，导出并验证备份，再覆盖安装。请勿卸载旧版或清除数据。旧版曾收到荣耀 MagicOS 安全告警反馈，本版尚未在该系统上复核。如果设备提示风险，请保留系统防护并暂停安装。[查看更新与测试范围](docs/v1.14.0.md)
>
> **1.14.0 is a pre-release. It has not been tested on a physical Android device.** Keep a separate copy of important files and verify your backup before updating in place. Do not uninstall the existing app or clear its data. A MagicOS alert was reported for an earlier build. This release has not been checked on MagicOS. If your device warns you, pause installation and keep its protections enabled.

| 版本 | APK | 适用范围 |
| --- | --- | --- |
| [1.14.0 预发布版](https://github.com/xulinze-zyf/ZeGallery/releases/tag/v1.14.0) | [下载 1.14.0](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.14.0/ZeGallery-1.14.0.apk) | 收藏夹可选 2 至 5 列，支持点选移位和拖动排序。尚未经过安卓真机测试 |
| [1.8.11 正式版](https://github.com/xulinze-zyf/ZeGallery/releases/tag/v1.8.11) | [下载 1.8.11](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.8.11/ZeGallery-1.8.11.apk) | 继续使用原有功能 |

[1.14.0 校验值](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.14.0/SHA256SUMS.txt) · [历史版本](https://github.com/xulinze-zyf/ZeGallery/releases)

## 界面预览

<p align="center">
  <img src="docs/gallery.png" width="23%" alt="按日期浏览图库">
  <img src="docs/v114-four.png" width="23%" alt="四列紧凑收藏夹">
  <img src="docs/months.png" width="23%" alt="按月预览手机相册">
  <img src="docs/v113-albums.png" width="23%" alt="同时管理多个收藏夹">
</p>

<p align="center">图库　·　收藏夹　·　按月选图　·　大图归类</p>

<p align="center">
  <img src="docs/player.png" width="23%" alt="选择视频播放速度">
  <img src="docs/safety.png" width="23%" alt="数据安全中心">
  <img src="docs/privacy.png" width="23%" alt="隐私保护开关">
  <img src="docs/migration.png" width="23%" alt="从旧手机迁移到新手机">
</p>

<p align="center">视频播放　·　数据安全中心　·　隐私保护　·　手机换机</p>

以上为应用页面在模拟环境中的预览。示例文件、检查记录和开关状态均为演示数据。

## 功能

- **原件导入**　按拍摄时间或添加时间浏览，跨月份多选。应用保存原始文件，用缩略图加快浏览。
- **仅留拾光（1.11.0 测试版）**　照片和视频在普通图库照常分类。Android 11 及以上可在核对完整原件后请求系统从手机相册移出。普通导入保留相册原图。对于能确认仅缺拍摄地点信息的照片，可自行选择是否补全。永久删除前会提示完整备份记录。回收站、其他副本和云端请分别检查。详见[使用方法和数据安全说明](使用说明.txt)。尚未经过安卓真机测试。
- **收藏夹和标签**　大图和批量选择都能一次改多个收藏夹。取消勾选只解除对应分类，保存后留在当前原图，保留缩放和拖动位置。
- **视频播放**　支持 0.25 倍速、手势调节进度、长按加速和继续播放。
- **电脑直传**　在可信的同一局域网里，用电脑浏览器打开手机提供的地址，配对后直接传入文件。
- **换机与备份**　在两部手机的「设置 → 手机换机」中分别选择发送和接收。也可导出完整 ZIP，离线恢复。1.9.x 用户可从「＋」进入换机。

### 1.14.0 一屏看更多收藏夹

默认每行 3 个。点顶部的「3 列」选择 2、3、4 或 5 列，也能在收藏夹上双指缩放。子收藏夹沿用同一设置，图库和导入页保持原来的列数。

<p align="center">
  <img src="docs/v114-three.png" width="30%" alt="默认三列的收藏夹">
  <img src="docs/v114-select.png" width="30%" alt="四列排序页中选中第六格的摄影练习">
  <img src="docs/v114-moved.png" width="30%" alt="摄影练习移到第三格后等待保存">
</p>

长按「摄影练习」，再点第 3 格，它就会移到第 3 位，原先第 3 至 5 位依次后移。也可以点「排序」，按住封面右下角的手柄拖动。点「保存」才会改动顺序。[查看子收藏夹、置顶和撤销的操作方法](docs/v1.14.0.md)

### 1.13.0 看图时就能完成的事

打开普通图片或视频详情，点底部「分享」，选择分享原件、放回系统相册或另存到指定位置。点「收藏夹」可勾选或移出分类。误移到拾光回收站后，6 秒内可以撤销。

<p align="center">
  <img src="docs/v113-share.png" width="30%" alt="大图里的分享与保存">
  <img src="docs/v113-months.png" width="30%" alt="已导入图库的按月预览">
  <img src="docs/v113-groups.png" width="30%" alt="536 个文件分成三批">
</p>

- **查找旧照片**　点任意日期标题，按年份和月份预览。普通图库会记住两种时间顺序各自的浏览位置，长列表滑动时可拖右侧日期滑块。
- **检查隐私原件**　从「设置 → 隐私收藏夹」验证后点「检查」。明细留在隐私页面。若发现异常，请先保留本机数据和旧备份，再按指引验证 ZIP、合并恢复。
- **电脑直传**　允许粘贴带空格的 8 位码。重试全部失败项前可以核对目标手机、原保存位置和标签。
- **视频播放**　铺满或缩放后，画面超出屏幕时可单指拖动画面，用下方滑条调进度。点缩放按钮或按返回恢复适应。

[查看 1.13.0 的使用说明和测试范围](docs/v1.13.0.md)

### 单项与批量放回、分享

在普通图库或普通收藏夹长按缩略图，勾选文件后点右下角的「更多」。超过 200 项时按勾选顺序分组，每批需单独确认。分享返回后仍保留选择，请在接收应用里确认发送结果。

- **放回系统相册**　为照片和视频创建可见副本，保留拾光里的原件和分类。能读到的相同内容会跳过，同名不同内容会另取文件名。先查重再核对空间，空间不足时停止后续写入。中途停止后可只选未完成项重试。
- **分享原件**　直接选择接收应用，也能混选文档、音频等文件。拾光不会把它们写进系统相册，收藏夹、标签和备注也不会随文件发送。

两种操作都保留原文件里已有的拍摄信息。放回后云相册可能同步副本，分享后接收应用可以保存或压缩文件。[了解可见范围、重试和权限](docs/v1.12.0.md)。

### 1.11.0 仅留拾光

新文件从「＋ → 从手机导入图片或视频」勾选后点「仅留拾光」。已导入的照片或视频可在查看页点「仅留拾光」，也可多选后点「更多 → 从手机相册移出」。普通导入会保留相册原图。

移到系统回收站后，「最近删除」仍可查看。「更多处理方式」里的永久删除相册原图可能让拾光中的文件成为唯一副本。请先打开副本并验证独立备份。Android 8 至 10 需要手动处理相册原图。详见[操作步骤与限制](docs/v1.11.0.md)。

### 1.10.0 试用指南

- **换新手机**　首次打开点「从旧手机或备份恢复」。从旧手机直接接收，或选择可信的 ZIP。导入后会提示本机副本占用的空间和卸载的影响。
- **查找照片**　点图库日期标题，选择「拍摄月份」并快速跳转。旧图库可从原件补读日期，读不到的放在「日期未知」。手动排过序的收藏夹保留自己的顺序。
- **整理资料**　手机选图向下浏览时收起筛选栏。图库里有文档才出现「文件」。用「＋」添加，在收藏夹右上角的「…」管理分类。
- **看清恢复结果**　导出与合并恢复显示分阶段进度，最终写入前可以取消。结果会列出新增和更新数量，区分找回回收站项目、补标签、恢复喜欢和修复原件等变化。

带拍摄日期的新备份请用 1.10.0 或更新版恢复。推荐两部手机都升级到同一版本。给旧版接收端发送时，可以在换机页勾选兼容旧版，本次省略拍摄日期索引。详见[兼容性与测试范围](docs/v1.10.0.md)。

### 1.9.2 预发布版改进

- 换机和恢复备份在合并前再次核对原件。进度停留在 99% 时，请让两端保持在换机页面，等双方都确认完成。
- 从喜欢、标签或搜索结果打开图片，加入收藏夹或修改标签后仍停留在当前图片。照片访问权限缩小时可以保留导入草稿。
- 降低大图库编辑、恢复和电脑浏览时的内存占用。修复旧版 WebView 下照片方向、底部导航和视频控件的显示问题。
- 包含 [1.9.1 的修复](docs/v1.9.1.md)。具体复现条件与验证结果见 [1.9.2 测试说明](docs/v1.9.2.md)。

### 1.9.0 起提供的数据安全与隐私功能

- 在「设置 → 数据安全中心」检查本机原件，或只读验证一份已导出的 ZIP。导出与读回验证分别记录。
- 可选择完整备份或仅备份普通图库。后者会排除隐私收藏、回收站及未使用的收藏夹，保留普通原件的标签和备注。
- 在「设置 → 隐私保护」可启用全局防截屏和敏感操作验证，也能清除未提交的导入草稿与浏览位置。

## 使用前请留意

安装后应用名称为「拾光」。使用原签名旧版的用户可尝试直接更新。若提示签名冲突，请保留旧应用，勿卸载或清除数据。

应用把原件保存在本机私有目录，不会自动同步到云端。手机丢失、损坏，或卸载应用、清除应用数据后，只有其他副本或备份才能用于恢复。换机后请先核对新手机的原件和分类。

电脑直传采用局域网 HTTP，请在可信网络中使用并在完成后关闭。完整 ZIP 包括隐私项目和回收站内容。两种备份均未加密，请妥善保管。隐私收藏使用系统身份验证，原件未单独加密。

## 从源码构建

在 Windows 上准备 PowerShell 7、JDK 17 或 21、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME` 与 `ANDROID_HOME` 后，在仓库根目录运行以下命令。

```powershell
./build.ps1
```

输出文件为 `build/Shiguang.apk`。首次构建会在 `signing/` 生成自己的签名和密码。请妥善保管，切勿提交。自行构建的 APK 通常无法覆盖原发布版。遇到签名冲突时请先保留旧应用及其数据。

[开发记录](DEVELOPMENT.md)列出了测试命令。如需[反馈问题](https://github.com/xulinze-zyf/ZeGallery/issues)，请说明机型、系统版本和操作步骤，避免上传私人照片、配对码或备份文件。

## 使用许可

本项目采用 [ZeGallery License 1.0 (No Claude)](LICENSE)，属于自定义源码可用许可。遵守条款的使用者可以复制、修改、分发和商用。分发时需保留版权声明和完整许可。

**禁止把受本许可保护的内容交给 Claude 或 Claude Code。** 这一限制包括个人使用、代码片段、截图、IDE 插件、第三方 API 和自动模型路由。许可不向 Anthropic 及第 3 条所列关联方授权。可以使用其他 AI 工具，前提是它们不会将相关内容转交给 Claude。用户自己的照片和视频不受这份许可约束。

This project is source-available under a [custom license](LICENSE). Commercial use and modification are permitted subject to its terms. Do not submit covered material to Claude or Claude Code, including via third-party integrations. See Section 3 for the exclusions and the full conditions.

## 第三方组件

| 组件 | 用途 | 原许可 |
| --- | --- | --- |
| [ZXing Core 3.5.3](https://github.com/zxing/zxing) | 二维码生成及识别 | [Apache 2.0](lib/Apache-2.0.txt) · [声明](assets/ZXing-NOTICE.txt) |
| [Lucide](https://github.com/lucide-icons/lucide) 与 [Feather](https://github.com/feathericons/feather) | 界面图标 | [页面末尾的 ISC 与 MIT 声明](assets/index.html#L3952) |

这些第三方组件仍按各自的许可使用。
