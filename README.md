# ZeGallery · 拾光

一款把照片、视频和文件留在手机上的 Android 图库。平时按收藏夹和标签整理，换机时让两部手机直接传输原件和分类。无需注册账号。

**Android 8.0+**  ·  [下载 APK](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.8.11/ZeGallery-1.8.11.apk)  ·  [版本说明与校验值](https://github.com/xulinze-zyf/ZeGallery/releases/tag/v1.8.11)  ·  [使用说明](使用说明.txt)  ·  [构建与测试](DEVELOPMENT.md)  ·  [自定义许可](LICENSE)

<p align="center">
  <img src="docs/months.png" height="355" alt="按月预览手机相册">
  <img src="docs/filing.png" height="355" alt="在大图上选择收藏夹">
  <img src="docs/migration.png" height="355" alt="从旧手机迁移到新手机">
</p>

<p align="center">按月选图　·　边看边整理　·　手机换机</p>

## 功能

- **原件导入**　按拍摄时间或添加时间浏览，跨月份多选。应用保存原始文件，用缩略图加快浏览。
- **收藏夹和标签**　一张图片可加入多个收藏夹。看大图时可以直接归类，保存后仍停留在原图，保留缩放和拖动位置。
- **视频播放**　支持 0.25 倍速、手势调节进度、长按加速和继续播放。
- **电脑直传**　在可信的同一局域网里，用电脑浏览器打开手机提供的地址，配对后直接传入文件。
- **换机与备份**　在两部手机的「＋ → 手机换机」中分别选择发送和接收。也可导出完整 ZIP，离线恢复。

## 使用前请留意

在手机上打开 [ZeGallery 1.8.11 安装包](https://github.com/xulinze-zyf/ZeGallery/releases/download/v1.8.11/ZeGallery-1.8.11.apk)，安装后应用名称为「拾光」。使用原签名旧版的用户可直接选择更新。若提示签名冲突，请保留旧版和数据。

应用把原件保存在本机私有目录，不会自动同步到云端。手机丢失、损坏，或卸载应用、清除应用数据后，只有其他副本或备份才能用于恢复。换机后请先核对新手机的原件和分类。

电脑直传采用局域网 HTTP，请在可信网络中使用并在完成后关闭。完整 ZIP 包括隐私项目和回收站内容，文件未加密，请妥善保管。

## 从源码构建

在 Windows 上准备 PowerShell 7、JDK 17 或 21、Android SDK Platform 35 和 Build Tools 35.0.0。设置 `JAVA_HOME` 与 `ANDROID_HOME` 后，在仓库根目录运行以下命令。

```powershell
./build.ps1
```

输出文件为 `build/Shiguang.apk`。首次构建会在 `signing/` 生成自己的签名和密码。请妥善保管，切勿提交。自行构建的 APK 通常无法覆盖原发布版。遇到签名冲突时请先保留旧应用及其数据。

[开发记录](DEVELOPMENT.md)列出了测试命令。上图来自模拟界面，使用生成的示例图片。测试数据不包含个人图库。

## 使用许可

本项目采用 [ZeGallery License 1.0 (No Claude)](LICENSE)，属于自定义源码可用许可。遵守条款的使用者可以复制、修改、分发和商用。分发时需保留版权声明和完整许可。

**禁止把受本许可保护的内容交给 Claude 或 Claude Code。** 这一限制包括个人使用、代码片段、截图、IDE 插件、第三方 API 和自动模型路由。许可不向 Anthropic 及第 3 条所列关联方授权。可以使用其他 AI 工具，前提是它们不会将相关内容转交给 Claude。用户自己的照片和视频不受这份许可约束。

This project is source-available under a [custom license](LICENSE). Commercial use and modification are permitted subject to its terms. Do not submit covered material to Claude or Claude Code, including via third-party integrations. See Section 3 for the exclusions and the full conditions.

## 第三方组件

| 组件 | 用途 | 原许可 |
| --- | --- | --- |
| [ZXing Core 3.5.3](https://github.com/zxing/zxing) | 二维码生成及识别 | [Apache 2.0](lib/Apache-2.0.txt) · [声明](assets/ZXing-NOTICE.txt) |
| [Lucide](https://github.com/lucide-icons/lucide) 与 [Feather](https://github.com/feathericons/feather) | 界面图标 | [页面末尾的 ISC 与 MIT 声明](assets/index.html#L2724) |

这些第三方组件仍按各自的许可使用。
