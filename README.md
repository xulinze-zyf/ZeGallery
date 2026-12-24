# ZeGallery · 拾光

一款把照片、视频和文件留在手机上的 Android 图库。平时按收藏夹和标签整理，换机时让两部手机直接传输原件和分类。无需注册账号。

A local-first Android gallery for photos, videos and files. Organize media offline and transfer your library directly between phones. No account required.

**Android 8.0+**　·　[使用说明](使用说明.txt)　·　[构建与测试](DEVELOPMENT.md)　·　[自定义许可](LICENSE)

## 下载安装

| 版本 | APK | 适用范围 |
| --- | --- | --- |
| [1.8.11 正式版](https://github.com/xulinze-zyf/ZeGallery/releases/tag/v1.8.11) | [下载 1.8.11](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.8.11/ZeGallery-1.8.11.apk) | 继续使用原有功能 |
| [1.9.0 预发布版](https://github.com/xulinze-zyf/ZeGallery/releases/tag/v1.9.0) | [下载 1.9.0](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.9.0/ZeGallery-1.9.0.apk) | 试用数据安全中心、备份验证和隐私保护 |

> **1.9.0 尚未在安卓真机上完成测试。** 已通过 JVM、浏览器模拟接口和 APK 签名检查。系统验证、防截屏、覆盖安装、系统文件读写和双机换机仍待实测。重要原件请先另存可读取的副本。详见[本次测试范围与已知限制](docs/v1.9.0.md)。

## 界面预览

<p align="center">
  <img src="docs/gallery.png" width="23%" alt="按日期浏览图库">
  <img src="docs/albums.png" width="23%" alt="整理收藏夹">
  <img src="docs/months.png" width="23%" alt="按月预览手机相册">
  <img src="docs/filing.png" width="23%" alt="在大图上选择收藏夹">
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
- **收藏夹和标签**　一张图片可加入多个收藏夹。看大图时可以直接归类，保存后仍停留在原图，保留缩放和拖动位置。
- **视频播放**　支持 0.25 倍速、手势调节进度、长按加速和继续播放。
- **电脑直传**　在可信的同一局域网里，用电脑浏览器打开手机提供的地址，配对后直接传入文件。
- **换机与备份**　在两部手机的「＋ → 手机换机」中分别选择发送和接收。也可导出完整 ZIP，离线恢复。

### 1.9.0 预发布版新增功能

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
| [Lucide](https://github.com/lucide-icons/lucide) 与 [Feather](https://github.com/feathericons/feather) | 界面图标 | [页面末尾的 ISC 与 MIT 声明](assets/index.html#L2898) |

这些第三方组件仍按各自的许可使用。
