# 拾光 1.14.0 开发与测试记录

返回 [ZeGallery 首页](README.md)。本仓库的构建脚本会将根目录的 [LICENSE](LICENSE) 放入 APK 的 `assets/ZeGallery-LICENSE.txt`。仓库不含原版发布签名。请用自己的签名构建，并将私钥和密码保存在安全位置。

本版本沿用原包名 app.shiguang.local，versionName 为 1.14.0，versionCode 为 31，可从同签名构建 30 升级。Android 8.0 起可安装，推荐更新系统 WebView。ZXing core 3.5.3 来自 Maven Central，许可见 lib/Apache-2.0.txt。手机相机仅用于 Scanner 页面。

## 1.14.0 预发布版 · 尚未经过安卓真机测试

- 收藏夹使用单独的 `folderColumns` 设置，默认 3 列，仅接受 2 至 5 列。双指缩放时保留触摸节点，手势结束后写入本机偏好并更新标题。子收藏夹和顶层共用列数，图库与导入设置独立。
- 排序草稿按当前上级记录同级路径、置顶分组和图库版本。支持点选后插入、手柄拖动、边缘滚动、组内首尾和撤销。返回、取消或中断拖动时不提交。保存时在界面和 Vault 同步写入入口复核图库版本，继续使用已有顺序和置顶记录，索引与备份格式不变。
- 归类列表按上级和同组顺序显示，底层仍用原收藏夹编号关联。遇到上级记录缺失的旧数据，保留可选项。封面、原件、照片在收藏夹内的单独顺序沿用旧格式。

### 构建 31 的验证范围

- 2027 年 1 月 1 日，35 次 JVM 运行和 19 组浏览器测试通过。新增 `test/FolderGridCheck.java` 和 `test/folders.cjs`。先运行完整脚本，修复旧归类用例发现的缺少上级记录问题后，保留未变更的 JVM 结果，重跑全部浏览器套件。
- 用 36 个顶层收藏夹、13 个子收藏夹、1 个下级收藏夹和同一份多重归类原件，验证重开、拒绝过期保存、向空库恢复 ZIP 及模拟换机。浏览器测试另覆盖滑动、缩放、误触、置顶边界、失败重试、横竖屏和暗色模式。
- Android 8.0 模拟器用最终 APK 从 1.13.0 覆盖升级，检查五列拖动及重启。Android 15 模拟器检查四列点移、拖动、子收藏夹展开、重启和再次安装。两个模拟器中安装的 APK 均与发布文件 SHA-256 一致。详情见[本版说明](docs/v1.14.0.md)。未在荣耀 MagicOS 上复核旧版安全告警。

## 1.13.0 预发布版 · 尚未经过安卓真机测试

- 大图的「分享与保存」和分类面板叠在查看器上。普通原件经相同的版本核对、校验与系统验证流程送出。分享面板返回只提示保留选择，接收情况需在目标应用确认。
- 日期标题使用当前筛选结果生成按年、按月的封面。时间滑块定位长列表。普通首页只保存两种排序各自的普通项目 ID 和垂直偏移。重新打开时不可见的项目不会恢复。
- 多收藏夹编辑以一次目录提交生效。对所有 ID、目录版本、目标分类和可见范围先做核对。部分勾选未修改时不改原关联。短时撤销复用回收站原件校验，并在提交前再次核对目录版本。
- 系统相册写入先比较可访问文件的内容，再估算净增空间。识别 ENOSPC 和配额耗尽，停止未开始的写入。提供方未返回可用空间时仍保留逐项检查。部分权限可能使相同内容无法被识别。每次原生提交仍限制 200 项。
- 隐私页的核对结果保存在已解锁活动内存中，异常原因分 30 项一页提供。离开时取消并清除。回到普通页面的恢复入口只接收打开指引的信号。恢复仍核对整份 ZIP 并合并，统计标明本次变化中普通图库可见的数量。目录和迁移协议不变。
- 电脑配对允许输入空格。最后一块请求按总大小等待 3 到 10 分钟，其他块仍等待 60 秒。重配对后手动确认重试，沿用各文件原来的分类和标签。同一会话继续分块，不将过期会话的进度带到另一台手机。

### 构建 30 的验证范围

- `test/run-audit.ps1` 包含 34 次 JVM 运行和 18 组浏览器测试。新增 `Release113Check.java` 与 `release113.cjs`。覆盖批量归类回滚、隐私文件受损/缺失及备份补回、空间耗尽前后清理和保留待处理项、536 项分组、分享取消、滚动定位和大图缩放。
- `transfer.cjs` 通过本地传输服务核对带空格配对、重复提交、过期、重连和确认重试。播放器测试核对铺满时的手势提示与返回顺序。完整回归后，原生播放页改用视图缩放和平移，解决暂停时纹理变换等待下一帧才生效的问题。最后重新运行 PlaybackCheck 与 player.cjs，在两台模拟器上比对暂停时切换画幅、平移和返回的结果。
- 使用 Android 8.0 和 15 模拟器分项验证，详情见[版本说明](docs/v1.13.0.md)。系统相册空间不足由可控的测试提供方模拟，未填满设备。相册云同步、实际社交应用接收限制、双真机换机及不同厂商的锁屏行为仍需实机验证。

## 1.12.0 预发布版 · 尚未经过安卓真机测试

### 批量放回与分享

- 普通图库中的选择在页面确认后交给 `Outgoing`。原生层复核目录版本、项目范围、类型、重复编号和 200 项上限。隐私内容与回收站项目都不能加入。两项操作沿用敏感操作验证，准备过程中离开前台会请求停止。图库、备份与换机数据格式保持不变。
- `MediaAlbum` 按类型和大小筛选当前可读的相册条目，逐字节读取并比较 SHA-256。只跳过匹配结果，同名文件分开保存。位置脱敏、权限不足及媒体索引延迟都可能导致重复。写入时校验拾光原件，独立读回副本并比对后再发布。Android 10 起使用 [MediaStore 的待发布条目和相对目录](https://developer.android.com/training/data-storage/shared/media)。Android 8、9 按需请求旧版写入权限，在目标目录临时写入，核对后改名并请求扫描。取消时保留此前已发布的文件，尝试清理当前未完成的副本。系统强制终止进程时，旧系统上可能留下隐藏的临时文件。
- 分享前逐项复核原件。通过 [Android 分享面板](https://developer.android.com/training/sharing/send) 发送单项或多项，提供 `EXTRA_STREAM` 和 `ClipData`，排除本应用的接收入口。非导出的 `SharedOriginals` 仅对所选内容发出[临时只读 URI 授权](https://developer.android.com/training/secure-file-sharing)，不在公共目录生成分享副本。每次打开都检查可见性、内容标识和大小。进程仅保留最近 1,000 条随机链接，最长一小时。接收方已打开的文件和已保存的副本无法由此收回。打开面板后不报告发送成功。

### 构建 29 的验证范围

- 2026 年 12 月 31 日运行 `test/run-audit.ps1`，33 次 JVM 运行、17 组浏览器测试全部通过。`OutgoingCheck` 覆盖损坏、重名、读回不一致、清理失败、中断、选择过期及隐私状态变化。`outgoing.cjs` 通过模拟接口检查 4 种屏幕尺寸、深浅色、混选、验证提示、上限、重试和隐私边界。
- 两个隔离的 Android 8.0 和 15 模拟器从 1.11.0 构建 28 覆盖升级，使用测试文件验证存量图库。Android 8.0 覆盖拒绝权限和重新授权写入，Android 15 覆盖同名不同内容、已有文件跳过、保留拍摄地点的 JPEG 和前后台切换。独立测试应用通过系统分享面板接收并读回文件，核对文件名、类型、大小、SHA-256 与只读权限。最终签名包又分别验证了两项和四项分享。
- 未验证真实手机、特定品牌相册或云端同步、真实第三方社交应用的压缩与数量限制。本轮未进行双真机迁移。操作步骤和界面见[版本说明](docs/v1.12.0.md)。

## 1.11.0 仅留拾光

### 构建 28 复核修正

- 普通相册导入与已导入标记共用 DeviceLibrary.mediaStream。已有权限时优先读取完整文件。普通复制允许提供方仅交付其可读版本。「仅留拾光」自 Android 11 起严格要求原件。参见 [Android 共享媒体的位置信息权限与原件读取](https://developer.android.com/training/data-storage/shared/media)。
- 对大小相同、摘要不同的普通照片，PhotoVersions 使用 [ExifInterface.getAttributeRange](https://developer.android.com/reference/android/media/ExifInterface#getAttributeRange(java.lang.String)) 取得 GPS 属性的字节范围。仅在读缓冲中把这些值置零，重新核对未改动数据的摘要。只将计算结果与另一份真实文件的摘要对照。两份带不同位置的原件、其他元数据变化、损坏和多义匹配都不能据此授权移除。该逻辑不处理重新编码、其他种类的脱敏或已存在的两条独立记录。
- 补全需要先确认。Vault 在原编号上提交新的完整文件，更新封面和手动排序对内容摘要的引用，保留收藏夹、喜欢、标签、备注和导入时间。安装日志在提交前后均保护当前目录引用的文件，取消或失败时按已提交目录恢复。只有完整内容一致、可解码并通过二次核对的项目才允许提交系统请求。没有修改图库、备份或换机协议的格式。
- 拒绝原件读取权限后仍可直接普通导入，选图页保留勾选和分类。支持部分授权引导、混合批量跳过计数、深色原生弹窗、核对进度、临时亮屏与中断提示。无效候选行只阻止相关类型与大小的匹配，大小未知时保守跳过该类。详见 [部分照片访问权限](https://developer.android.com/about/versions/14/changes/partial-photo-video-access)。
- BackupNote 读取数据安全中心的完整导出、验证、失败和目录变更记录。回收站永久删除以及请求删除系统原图时都说明可能只剩一份。不会自动触发备份，既有记录也无法证明外部 ZIP 仍在。

#### 构建 28 的验证范围

- 2026 年 12 月 30 日，本地完整回归通过了 32 次 JVM 运行和 16 组浏览器测试。新增覆盖 GPS 字节范围、变更与歧义、显式补全、取消回滚、封面与排序、分类和备份恢复。浏览器测试通过模拟接口检查授权、部分访问、混选、删除提示及不同屏宽下的选图操作。
- 用独立测试图库在 Android 8.0 和 15 模拟器上从 1.11.0 构建 27 覆盖安装，旧照片和喜欢状态保留。Android 8.0 验证新导入及已导入两条手动处理路径，原图均保留。Android 15 使用合成定位数据的 JPEG，在授予和撤回媒体位置权限后重复导入，均命中原记录。显式补全后另存文件的 SHA-256 与完整测试原件一致。
- 在 Android 15 上还检查了混选视频、拒绝授权后普通导入、核对中切后台、系统回收、取消及确认永久删除测试原图、删除后另存、完整备份的导出和验证，以及图库再变化后的提示。只使用可丢弃的样本。尚未经过安卓真机、真实双机换机或厂商云相册测试。
- 在 Android 15 系统相册权限中只选 1 张，确认导入页只显示这张照片。核对未授权的另一张时没有移出入口。已授权文件显示实际的下载目录路径，移入系统回收站后仍提示部分授权，要求用户检查外部副本。
- 将 Android 15 实际导出的完整 ZIP 复制到 Android 8.0 模拟器，用系统文件选择器合并恢复。原有 2 项同内容不同名的文件，新增 4 项、更新 1 项、未变化 1 项。重新导出后应用验证 6 项通过。独立读取两次 ZIP，按内容核对全部 6 个原件的 SHA-256、大小、喜欢、回收状态、收藏夹和标签，结果一致。已有文件保留接收端名称和日期，整包摘要因目录记录不同而不同。这是跨系统备份恢复测试，未使用局域网换机。

### 基础流程

- 普通导入照常复制。用户明确选择「仅留拾光」后，导入先走原有的 Vault 暂存、核对、去重、分类与提交。已导入的条目从普通图库直接发起核对，原有的分类、标签、备注、喜欢和可见范围保持不变。已被设为隐私或已进回收站的记录不能用来移除手机相册文件。
- Android 11 起由 DeviceOriginals 只读访问 MediaStore。点击核对时按需申请读取照片中拍摄地点的权限，使用 [setRequireOriginal](https://developer.android.com/reference/android/provider/MediaStore#setRequireOriginal(android.net.Uri)) 获取完整文件。系统可能将授权并入照片权限。代码不请求设备定位，也不单独存储拍摄地点或原图 URI。原件及后续另存、导出、换机可能含完整 EXIF。普通导入仍接受系统交付的版本。
- AlbumCopies 对新导入只核对选中的原始媒体行，逐组提交成功后才将对应行加到待核对列表。对旧文件按大小与类型筛选可读候选，用 SHA-256 判断内容，在授权范围内仅接受唯一匹配。候选缺失、重复、不完整或无法验证时跳过。每次最多处理 200 项。用户选择操作后再检查一次双方文件、图库状态、文件可解码性、媒体行的卷、编号、目录、名称、大小、加入时间及变更代次，任意一项不符就取消本次请求。
- OriginalReview 仅保存当前前台操作。取消或退至后台时终止尚未提交的核对，进程重建后不重放。永久删除另有一次风险确认。请求通过 [MediaStore 系统确认](https://developer.android.com/training/data-storage/shared/media#manage-groups-files) 处理，应用不直接删除公共文件。返回后重新查询本机媒体行，部分授权时提示自行核对。系统弹窗显示期间的外部变更、云端、其他副本、最近删除与厂商缓存均不由拾光控制。Android 8 至 10 仅支持导入和手动处理提示。
- 构建 27 的测试使用隔离的 Android 8.0 和 15 模拟器，从 1.10.1 覆盖安装。验证旧照片、标签、收藏夹和喜欢保留。Android 15 测试了取消、系统回收、永久删除、图视频混选、重复副本、核对后换文件、退后台和另存字节一致性。Android 8 验证普通图库与手动提示，系统原图保留。未做安卓真机或云相册联动测试。

## 1.10.1 应用图标

- [矢量原稿](docs/ZeGallery.svg)在 120 × 120 的画布上使用宽 7 的相框与直径 11 的太阳。安卓前景 `res/drawable/mark.xml` 的画布为 180 × 180，原稿路径向右、向下各移 30。墨蓝背景独立定义，外形由桌面裁切。Android 13 及以上的主题图标复用前景透明度。
- 电脑直传页用同一组路径绘制页眉图标，浏览器标签图标从内嵌 SVG 创建。无需联网取图。修改图稿时同步核对安卓前景、背景和 `assets/pc.html`。
- 已在 Android 8.0 和 15 模拟器中从 1.10.0 覆盖安装，核对应用列表和启动入口。在 Android 15 上另测了单色图层和着色。尚未经过安卓真机测试。

## 1.10.0 日期、恢复反馈与单项编辑

- CaptureDay 保存日历日期。系统相册选图优先按手机本地时区转换 DATE_TAKEN，其他情况尝试读取 EXIF DateTimeOriginal 或视频日期。无值、无效日期和常见的视频零值保持未知。旧图库从界面手动补读，跳过回收站，普通与隐私范围分别处理。读完若目录已经变更，放弃该次写入。
- 目录中有日期时写入 Shiguang/4，以 D、项目 ID、YYYYMMDD 三列记录已知日期。无日期时仍可用 Shiguang/3。日期和其他记录一起参与摘要。ZIP 和 SG2 迁移沿用现有封装方式。兼容发送会仅为本轮输出省略日期，原目录保持不变。新版读旧版格式，旧版无法读取含日期的新版目录或备份。
- 恢复在核对整个 ZIP 及复核待发布原件后合并。RestoreReport 统计已更新的唯一项目，另列可能重叠的具体变化。报告只传递至多 10 个普通项目编号，界面在用户展开后显示文件名。ArchiveJob 在原件读写中接受取消，提交前封闭取消入口。导出取消时不写入完成标记。
- 大图的单项编辑把旧目录摘要、提交后的摘要和可见记录交给界面。版本、查看范围或项目不匹配时完整重载。新建收藏夹、手动排序及封面调整也走完整刷新。普通单项编辑在关闭大图时重绘列表。
- Release110Check、release110.cjs 覆盖日期、重复恢复、异常与取消、只显示普通项目名、首批导入、菜单及连续编辑。months.cjs 和 picker.cjs 增加小屏、横屏、部分权限与滚动检查。设备记录和版本限制见[1.10.0 测试说明](docs/v1.10.0.md)。

## 1.9.2 故障修复与回归测试

- Vault 在提交时复制目录表，单项编辑只分离实际发生改动的记录。已发布目录供读取、备份、快照共享，所有可变集合的写入必须先经过 writable。新建空记录与单值记录不分配散列表。见 CatalogEditCheck、LibraryModelCheck 和 SnapshotCheck。
- 恢复时先读完并校验 ZIP，再分配合并目录。备份与换机在最后一个文件收到后，复读此次要使用的本机原件和暂存内容。换机继续使用 SG2，接收时核对已有前缀和新分块。损坏的完整暂存或过长暂存会先释放，复核阶段可取消。见 BackupRecordsCheck、MoveIntegrityCheck 和 MoveCheck。
- 电脑直传把可见目录按原有 JSON 格式逐段写入响应，网页对超过 80 条的列表分页并提供本地搜索。发送模式不输出原件记录。见 PCIndexCheck、pc-pages.cjs 和 transfer.cjs。
- 选图时对权限范围缩小留下的未核对勾选给出选择。大图编辑保留当前项和缩放，退出后重新按筛选条件显示。另存与播放器返回时，重建的普通图库会等待验证并复查目标。播放器保留同一任务中的静音、亮度和位置。见 journey.cjs、viewer-context.cjs、phone.cjs 和 player.cjs。
- 旧版 Android WebView 的图库与播放器控制层增加绘制兼容处理，视频仍使用硬件纹理。图列表在主区域滚动。没有原生照片方向支持的 WebView 读取 JPEG 的 EXIF，页面根据请求序号应用显示变换。见 orientation.cjs 和[设备记录](docs/v1.9.2.md)。

## 一次运行本版本的回归测试

在已配置 JDK、Node.js、Playwright、Chrome 和带 libx264 的 FFmpeg 的 Windows 终端运行以下命令。测试目录由脚本在 scratch 下独立创建。无需连接手机或提供签名材料。

```powershell
./test/run-audit.ps1 -Platform "$env:ANDROID_HOME/platforms/android-35/android.jar"
```

可用 `-TestVideo` 指定自行生成的 46 秒无声测试 MP4，省去 FFmpeg 生成步骤。脚本包括 35 次 JVM 测试运行与 19 组浏览器测试。FolderGridCheck 和 folders.cjs 检查收藏夹顺序的保存、迁移和触摸交互。AlbumCopiesCheck 检查核对、取消、异常行和拒绝路径。PhotoVersionsCheck 检查定位字段差异、分类、回滚、补全、可见范围和 ZIP 恢复。album-originals.cjs 检查权限被拒后继续选择或普通导入、删除风险、分类及小屏布局。旧版样本升级和 Android 模拟器测试独立执行。

LibraryModelCheck 默认使用三组种子，共执行 900 步。扩展检查可在上面脚本完成后执行以下命令。将 `$work` 设为脚本输出的 Test workspace 路径。扩展运行包括默认种子，统计时不重复相加。

```powershell
$cp = "$work/classes;lib/zxing-core-3.5.3.jar;$env:ANDROID_HOME/platforms/android-35/android.jar"
java -Xmx160m -cp $cp app.shiguang.local.LibraryModelCheck $work 50
```

另可使用 `VersionMoveCheck` 测试较早版本和本版之间的双向换机。将不同版本的 `src` 分别编译到独立目录，不能混用已编译的类。下例的 `$earlier` 指向其中一个旧版本的类目录。测试使用回环连接和独立类加载器，不需要手机。

```powershell
java -Xmx160m -cp $cp app.shiguang.local.VersionMoveCheck $work $earlier
```

## 1.9.1 故障修复与回归测试

- 播放器从应用内固定地址加载控制页，避免系统 WebView 丢弃页面。旧版 WebView 使用兼容布局显示缩略图。组件缺失时提供恢复指引。应用在系统文件选择器内被回收后，等待页面就绪和解锁，重新核对目录版本，必要时再次验证身份。
- 数据操作提交前在图库锁内核对普通或隐私范围。恢复前在锁外检查原件，进入锁后复查对应项目。导出前核对目录版本与权限。检查大型原件或等待外部文件提供方时，界面可以读取已发布的目录。相关测试见 ScopeCheck、SlowProviderCheck、OriginalCheck。
- 本机目录、镜像和换机目录流式读写，保留 Shiguang/3 格式与 SG2 换机协议。界面从同一份目录分批读取，单批以 96 Ki 个字符为目标，保持一条记录完整。原始目录上限仍为 32 MiB。见 LargeIndexCheck、LargeMoveCheck、SnapshotCheck 和 phone.cjs。
- 导入时分组写入目录，每组达到 16 项、累计达到 16 MiB 或完成某一项时距上次提交已满约 1.5 秒就提交。没有变化的重复导入跳过目录改写，缺失或损坏的原件仍会被同内容的完整副本修复。手机、电脑、备份合并和换机在登记之前检查暂存内容。见 BatchImportCheck、ImportCheck、MediaDates、StagingCheck。
- 导入、合并和换机在移动新增原件前写入带摘要的哈希列表，只登记当时未被引用且路径不存在的文件。重启时以有效目录为准，仅清理未提交的新增副本，换机文件退回可续传位置。永久删除的清单仅包含用户确认的项目。不会扫描删除无清单的旧文件。进程中止测试见 InstallCheck 和 PurgeCheck，未模拟硬件断电。
- 备份校验会比对 ZIP 本地条目与中央目录的内容摘要、长度和结构，拒绝无效状态、排序与封面记录。普通图库备份保留所用目录的排列。长文件名截断避开 UTF-16 代理对。见 DataEdgeCheck、SafetyCheck 和 SequenceCheck。
- 电脑直传恢复连接时避免重复配对或沿用上次的标签输入。见 reconnect.cjs 和 transfer.cjs。

## 1.9.0 数据安全中心、验证与隐私

- 设置和备份菜单共用安全中心。普通图库概览排除隐私和回收站。完整导出流关闭后才在本机记录时间、目录摘要和 ZIP 摘要。验证时单独计算整个输入流的摘要，只有匹配才关联上次完整导出。普通范围导出不会替换该记录。
- Vault.audit 在已发布的目录快照上逐项读取原件，核对大小和 SHA-256。包含隐私时先请求系统验证。仅将前十项普通异常的 ID 用于当次报告，本机历史不保存原件名与路径。检查期间变更目录会舍弃本次结果。
- Vault.verifyBackup 按拾光导出的顺序验证 ZIP，不写入图库或暂存原件。与合并恢复共用索引解析、文件顺序和尾部检查。Archive 保留 128 KiB 预读窗口，流式核对中央目录条目、偏移和结束记录，包括 ZIP64。仅支持拾光生成的单卷无注释 ZIP，重新打包的文件可能无法识别。校验无法确认来源，恢复前仍应核对来源。
- 普通范围 ZIP 从未删除的非隐私原件重建所用收藏夹树，按范围过滤排序和封面。保留这些原件的标签、备注和分类。完整 ZIP 仍包含隐私与回收站。两种 ZIP 都没有加密。
- 全局防截屏由 Main 与 Player 分别应用 FLAG_SECURE，独立于应用锁。敏感操作调用 DeviceCheck。离开检查页面会取消任务，后台切换关闭报告。使用应用内验证的功能依赖设备已启用安全锁屏。
- 真机验收需覆盖系统文件提供方、返回前台重锁、取消身份验证、显示录制限制、相机及双机迁移。JVM、浏览器模拟接口和构建检查不能替代真机验收。

## 1.8.12 目录恢复与导入修复

- 本机保存目录时，在首行追加 SHA-256 字段。校验覆盖原始 Shiguang/3 头和全部记录。旧版裸目录仍可读取，第一次成功写入后启用新格式。用于 ZIP 和换机的索引格式保持不变。
- 原子替换主目录前先使旧副本失效，以免将已删除或已移入隐私收藏的条目回滚至之前的状态。提交成功后尝试写一份同版本目录副本。副本写入失败不撤销主目录，下次保存时重试。主目录丢失或不通过校验时只使用校验通过的副本恢复。原件仍在而两份目录均不可用时停止打开。副本只覆盖元数据，不替代原件备份，也不用于抵御人为篡改。
- 已有项目重新导入修复缺失原件后，若更新分类失败，保留内容相符的修复文件。未能登记的新文件仍会清理。见 test/RecoveryCheck.java。
- 收藏夹删除后标记相关选图草稿的原目标失效。保留待导入文件与标签，重新选择位置后再导入。分享和选图时校验新建路径和重名。在未分类大图连续归类和删除时保留浏览顺序。见 test/ImportCheck.java、test/journey.cjs 和 test/phone.cjs。

## 1.8.11 大图加入收藏夹

- 大图页的收藏夹面板覆盖在图片上方。加入已有收藏夹或新建并加入后只关闭面板，保留当前图片、放大比例和拖动位置。保存失败时保留选项或输入内容，可以重试。
- 从「未分类」打开的图片在本次浏览期间保留原顺序。返回缩略图时只列出尚未分类的文件。批量选择和从收藏夹添加图库项目的操作保持原样。
- test/phone.cjs 和 test/experience.cjs 覆盖新建、重复添加、取消、失败重试、缩放拖动、切图、删除和返回。

## 1.8.10 问题修复与回归测试

- 筛选面板使用独立的类型与标签副本。确认时才更新图库，关闭或返回会保留原条件。搜索时新建收藏夹后退出搜索，按 Esc 从子收藏夹返回上一级。见 test/phone.cjs。
- 调整收藏夹内的照片顺序时，屏幕尺寸变化后根据新行高恢复当前行。导入时短暂切到后台或重新扫描相册，保留「分类与标签」表单的未提交输入。这些输入仅在当前选图会话内有效。见 test/journey.cjs。
- 改名或移动收藏夹成功后，更新选图草稿中的目标路径，包括子收藏夹和拟新建的子收藏夹。只匹配完整路径段，失败时保留原目标。路径与索引的回归用例见 test/ImportCheck.java。

## 1.8.9 问题修复与回归测试

- 选图页按大小初筛。手机原件哈希与图库记录匹配后，额外核对图库内实际文件的 SHA-256，确认可读、未进回收站、未设为隐私才显示「已导入」。测试覆盖同大小损坏和重新导入修复，见 test/ImportCheck.java。
- 另存单个原件及电脑直传预览、下载时，先读完并校验所选文件，再从同一文件句柄回到开头复制。校验失败时不打开另存目标，电脑端返回 409。见 test/OriginalCheck.java、test/transfer.cjs 和 test/Check.java。
- ZIP 恢复先在暂存区核对全部新增或待修复文件，验证完成标记后才合并。已有完好原件时，流式核对 ZIP 内容，无需创建空的暂存文件。校验失败时清理暂存，目录写入失败时清理本次新建的未登记原件。索引写入异常时清理未完成的 index.new。见 test/OriginalCheck.java。
- 从回收站恢复时，在图库锁外逐项核对原件，再检查条目当前状态。完整项目正常恢复，异常项目留在回收站并提示。单项恢复失败后保留查看界面，多选时只保留未恢复项的勾选。见 test/OriginalCheck.java 和 test/delete.cjs。
- 沿用 Shiguang/3 索引、SG2 换机协议和现有权限。大文件的额外读取会增加校验时间。

## 1.8.8 问题修复与回归测试

- 换机接收端在用户暂停时先标记取消，再异步关闭连接。合并前、移动原件时及发布新索引前均检查该标记。暂停被接受后，原图库保持不变，已接收的新原件退回暂存区供下次核对。见 test/MoveCheck.java 中校验完成和索引落盘后的两次中断测试。已完成的合并不会撤销。
- 播放器仅计算进度条边界内的位移。手势取消会清空双击记录，播放状态转为暂停或结束时清理待执行的轻点动作。见 test/player.cjs。
- 电脑端逐项处理拖放，一部分项目只有 File 对象时也能进入队列。收到配对过期回复后清空旧图库列表，显示配对表单，停止自动重试。保持原网页重新配对后仅发送用户手动重试的任务。请求超时覆盖读取响应正文的阶段。见 test/transfer.cjs。
- 保持 Shiguang/3 索引格式、SG2 换机协议和安卓权限不变。

## 1.8.7 问题修复与回归测试

- 内置选图页向后台导入任务传递对应的相册记录。如果两次读取的名称或字节数不同，跳过该项并提示重选。第二次查询缺少名称或大小时沿用选图时的值，复制时由 Vault 再核对字节数。失败草稿按对应的文件标识保留。见 test/MediaDates.java 和 test/ImportCheck.java。
- 从后台返回后，如果「隐藏已导入」核对结果变化，关闭基于旧列表的按天选择面板、结束区间选择，并保留已经勾选的项目。见 test/experience.cjs。
- 从收藏夹选择图库内容时，保存成功后才返回该收藏夹。从大图或图库多选加入收藏夹失败时，保留当前面板、勾选与文件。使用收藏夹已有的成员集合检查批量重复项。见 test/phone.cjs。
- 快速整理时「新建并加入」写入失败后，保留输入框与当前照片供重试。见 test/journey.cjs。
- 沿用 Shiguang/3 索引格式。系统文件选择器及其他应用分享没有内置选图页的初始记录，只能按文件提供方可用的信息读取。

## 1.8.6 问题修复与回归测试

- 相似图片的缩略图、大图翻页和单张移入回收站后的相邻项共用同一排序。相似图片和大文件批量操作完成后重新读取图库，仅保留尚未移入回收站的勾选。核对期间有勾选时推迟接收分享，单张删除与勾选共用每组至少留一张的判断。见 test/delete.cjs 和 test/settings.cjs。
- 查看照片时记录整个手势的移动幅度，拖回起点也不会触发单击。窗口尺寸变化时按新边界重新计算放大图片的位置。见 test/experience.cjs。
- 电脑直传按每次上传分开保存进度、临时文件和摘要。同一配对会话中交替到达的分片不会覆盖另一个文件的进度。写入前再次检查剩余空间，后续上传时清理闲置超过十分钟的任务，结束直传时清理所有未完成的临时文件。见 test/transfer.cjs 和 test/Check.java。
- 保持 Shiguang/3 索引和原件存储格式。

## 1.8.5 问题修复与回归测试

- 手机相册读取不完整且部分勾选未能核对时，暂停写回草稿。支持重新读取、退出或明确放弃未核对的勾选。重新进入前台时保留「隐藏已导入」，等本次内容核对完成后更新列表。选图页滚动时复用选中项的编号。见 test/journey.cjs、test/experience.cjs 和 test/picker.cjs。
- 保存照片排列、收藏夹顺序和置顶、改名或新建收藏夹失败时，保留编辑状态。新建成功后才切换到目标父级。见 test/journey.cjs、test/experience.cjs 和 test/phone.cjs。
- 电脑端上传完成后刷新时保留当前选择。并发请求只采用最后一次的响应，同时保留未被手动更改的新建收藏夹选择。见 test/transfer.cjs。
- 重新导入、ZIP 合并或换机时，如果文件的 SHA-256 相同、本机仅识别为普通文件且新文件名只补了一个媒体后缀，则补全拾光内的文件名。保留编号、导入时间、标签、收藏夹和喜欢标记。普通导入不会给隐私项目改名。见 test/OriginalCheck.java。未改动 Shiguang/3 索引格式。

## 1.8.4 问题修复与回归测试

- 标签与备注写入失败时，保留表单供重试。收到其他应用的分享时，等当前编辑或选择结束再显示。设置页通过 PackageManager 读取版本号，换机提示不再引用过期版本。见 test/phone.cjs 和 test/MoveCheck.java。
- 从内置选图页改用系统选择器时，传递本次应用的标签和收藏夹。系统选择器打开期间，Activity 保存待用的导入位置和标签，返回后清空。见 test/journey.cjs。模拟测试只验证传给安卓接口的参数，实际文件提供方需要真机验证。
- 电脑端按手机返回的收藏夹路径选中刚创建的目录。文件名后缀增加 JPE 和 3GPP，安卓提供可识别的媒体类型时，也能给包含点号但后缀未知的文件补上媒体扩展名。见 test/transfer.cjs 和 test/ImportCheck.java。
- 横滑视频时，按手指松开处计算最终进度。取消手势不跳转。见 test/player.cjs。
- 永久删除前先检查所选项目仍在回收站，提交新索引后才删除对应原件。若文件系统拒绝删除，按旧索引恢复未删项目的记录，保留对应的封面、标签、隐私标记和续播信息。见 test/OrderCheck.java 和 test/delete.cjs。索引写入和系统删除分步执行，未模拟这两步之间断电或连续写入失败。

## 1.8.3 问题修复与回归测试

- 快速整理在横屏下也保留删除入口。撤销归类时，如果自动封面来自刚移走的项目，重新读取收藏夹信息。相关测试见 test/delete.cjs 和 test/journey.cjs。
- 在收藏夹内重新排列时，只用当前可见项目填充可见位置，保留手动排序中隐私和回收站项目原有的位置。test/OrderCheck.java 覆盖了重新排序、恢复和移出隐私收藏夹。
- 选图页在旋转屏幕或返回前台后按照片定位。上次浏览的月份不再有可访问内容时，退出该月份。草稿以 newTarget 区分有意新建的收藏夹和已找不到的目标。旧版草稿缺少此字段时，保留仍可访问的勾选与标签，并提示重新核对位置。测试见 test/journey.cjs。
- 播放器按键会取消尚未执行的画面单击操作。test/player.cjs 检查连点画面和暂停键后控制栏是否仍然可见。
- 单独另存和 ZIP 导出共用 Vault.writeOriginal，写入时核对来源字节数与 SHA-256。test/OriginalCheck.java 包括截短和等长损坏两种测试。校验针对读到的原件，无法保证外部存储提供方完成落盘。若导出失败，系统可能已创建文件，请勿使用该副本。

## 1.8.2 查看和多选时删除

大图、快速整理和多选工具栏均提供删除入口。确认时使用打开弹窗时记录的项目编号。移到回收站调用已有的 trash 操作，仅移出调用 remove 操作，均不会删除系统相册的文件。使用当前筛选和排序决定下一项，写入失败时保留原来的项目。相似图片核对仍会检查每组至少保留一张。

test/delete.cjs 检查单项、多选、取消、失败、私密范围、快速整理、筛选和恢复。test/OrderCheck.java 还会核对进入回收站后重新启动和恢复前后的文件、排序与标签信息。

## 1.8.1 倍速与原件检查

播放速度新增 0.25×，共十档。test/player.cjs 用本地 MP4 检查四分之一倍速的播放时间、暂停选择和临时 2 倍速恢复。安卓实际可用速度取决于平台播放器和文件。

Main 将系统交付的输入流交给 Vault.receive。电脑端文件上传按字节切片，Transfer 在重组后交给 Vault.commit。大图和播放器都从原件路径读取。test/OriginalCheck.java 比较 JPEG 与 MP4 在导入、重复导入、重启、另存、ZIP 恢复和本机回环迁移后的内容。test/transfer.cjs 用相同样本核对浏览器直传后下载到的文件。测试未覆盖具体手机、相册提供方或第三方应用在交给拾光之前对文件进行的处理。

## 1.8 视频与音频播放

Player 使用系统 MediaPlayer 解码应用内的本地原件，并将画面交给 TextureView。assets/player.html 是透明控制层，使用本地 WebView，关闭网络、文件和内容访问。Deck 接口只传递操作、进度、显示变换和临时预览数据。界面支持双击跳转、滑动、进度条精调、临时与固定倍速、循环、亮度、播放器音量、旋转、缩放和触控锁。画面缩放使用等比变换。播放器保留旧版 positions 续播数据，使用系统音频焦点并在暂停或退到后台时保存进度。

ScrubPreview 在 Android 8.1 及以上按需在后台提取缩略图。新定位覆盖排队的旧请求，结束拖动即取消预览。对于不支持取帧的设备或文件，仍显示时间。系统解码器负责格式、速度与音画同步，未新增权限或外部服务。

test/PlaybackCheck.java 测试续播边界、定位队列与参数限制。test/player.cjs 使用本机生成的短 MP4、Chromium 和模拟 Deck 接口验证播放器页面。它不会运行安卓 MediaPlayer 或安卓硬件解码器。需另备带有 libx264 的 FFmpeg 生成该测试文件。APK 构建无需 FFmpeg。

## 1.7 选图草稿与整理

选图页在本机独立的 picker 偏好文件里保存位置和草稿，导入时重新使用当前授权范围中的媒体。返回选图时将设备媒体 ID、名称、添加日期、大小、拍摄时间、视频时长、相册标识与新扫描结果逐项比对。它们是媒体信息，不能保证检测到所有内容变化。只有最终导入时会复制原件。正常完成后保留失败项目。位置和草稿不进入 Vault、换机数据或 ZIP。手势在长按进入预览后才允许横向开始滑选，时间轴仅在拖动右侧手柄时接管定位。

普通收藏夹的 A 记录保留原有名称和置顶位，后面可追加按顺序排列的本库项目编号。解析后使用原件散列值关联，跨库合并重新映射编号，已有顺序优先。未排序项目跟在已排序项目之后。排序和快速整理均检查普通图库范围，拒绝跨范围项目。快速整理每步单独提交，撤销只移除本次加入的关联。

test/journey.cjs 使用 Chromium 触控和模拟手机接口检查滑选、定位、恢复、权限变化、整理、撤销和拖动。test/OrderCheck.java 检验跨收藏夹顺序、错误输入、隐私、改名、重启、ZIP 恢复和不同编号之间的迁移。

## 选图、浏览和整理

拾光选图会先按大小比对已授权的媒体和普通图库中有效的原件，再对候选文件流式计算 SHA-256。隐私收藏和回收站不提供匹配信息。未能核对的条目继续显示。核对在后台执行，退出选图会取消。用户仍可使用系统文件选择器。长按查看大图或视频封面，原地松手时不会触发点选。按天和按区间选择沿用相册、类型、搜索及月份筛选。确认导入前可指定收藏夹和批量标签。

图片浏览支持轻点隐藏工具栏和系统栏。收藏夹排序在同级内进行，置顶组优先。Shiguang/3 的 A 记录按收藏夹顺序保存，置顶时追加可选字段 1。旧索引无需转换。test/ImportCheck.java 检查内容识别、取消、隐私排除、收藏夹改名、顺序和置顶的恢复与迁移。test/experience.cjs 在模拟手机接口下测试触控预览、弹层、批量选择、分类、沉浸浏览及拖动排序。

## 月份预览

使用系统媒体库的[拍摄时间和添加时间](https://developer.android.com/reference/android/provider/MediaStore.MediaColumns#DATE_TAKEN)。DeviceLibrary.Entry 将拍摄时间作为可选的第七个字段追加到选图数据，按毫秒表示，第八个字段为文件字节数，原有添加时间保留秒单位。媒体提供程序不支持拍摄时间列时回退到原有查询。普通列表沿用原排序，按月预览默认使用拍摄时间，没有该值时使用添加时间。两者缺失归入日期未知。月界使用手机本地时区。无需增加权限，原件、资料库索引、备份和迁移格式不变。

月份随相册、类型、搜索词和系统访问权限重新计算。只挂载可见区域附近的预览图。test/months.cjs 使用 211 个月份及跨年边界样例，测试筛选、访问权限收窄、选中项目与滚动位置。test/MediaDates.java 用模拟 Cursor 检查生产代码的图片和视频时间字段。不会读取个人资料库。

## 手机选图与触控

DeviceLibrary 仅在用户打开应用内选图页后读取已授权的 MediaStore 条目。Android 8 至 12 使用 READ_EXTERNAL_STORAGE，Android 13 及以上请求图片和视频读取权限，Android 14 及以上同时支持[部分相册访问](https://developer.android.com/about/versions/14/changes/partial-photo-video-access)。授权为可选，系统选择器继续使用 ACTION_OPEN_DOCUMENT。返回前台后重新读取授权范围，退出选图页释放列表。只有本次媒体列表中的条目可生成预览，勾选确认后复用原有导入流程。

前端按每批 400 项获取信息，只渲染视口附近的网格。默认显示 5 列，支持 3 至 6 列，已选核对页和主图库独立设置。手势同时检查指针最大位移、滚动量、惯性滚动、取消事件和按住时间，避免误触。test/picker.cjs 用模拟媒体权限与文件列表在 Chromium 中测试滑动、轻触刹停、勾选和跨相册导入。模拟测试不包含真机媒体提供程序、系统授权框和不同品牌 WebView。

## 隐私与兼容

索引格式 Shiguang/3 读取 Shiguang/1 和 Shiguang/2。新增 H 记录表示受保护项目，原件继续按 SHA-256 存放。两部手机在迁移前建议先升级到相同版本。隐私属性在合并时取并集，普通重复导入不会改变隐私项目或其回收站状态。普通收藏夹名称仍可见。完整 ZIP 包含隐私项目和两类回收站，未加密。手机迁移保留隐私标记并跳过回收站。电脑网页直传使用局域网 HTTP，无法读取隐私项目。

DeviceCheck 在 Android 11 及以上使用系统生物识别或锁屏凭据，旧版使用系统锁屏验证。相关文档见 [Android 身份验证](https://developer.android.com/identity/sign-in/biometric-auth)。应用锁默认关闭，PrivateGallery 为单独且不导出的验证页面。使用窗口截图保护、退到后台重锁及按范围过滤的原件读取。此功能不提供独立文件加密。系统锁屏凭据和生物特征均由 Android 管理。

Comparison 按 9×8 色块的亮度差与平均颜色、长宽比筛选候选图。由用户确认移入回收站。检测结果仅保留在当前页面内。PreviewCache 只清理缓存 preview 目录中的散列名 JPEG 文件。

本项目用于个人离线图库。详见《使用说明.txt》。系统文件选择器负责导入和另存，程序在应用私有目录保存原件和索引。Android WebView 读取 assets/index.html，电脑在直传期间从手机读取 assets/pc.html。两份网页、Java 源文件和启动图标均可直接编辑。

## 在 Windows 上构建

安装 JDK 17 或 21、Android SDK Platform 35、Android Build Tools 35.0.0，并设置 JAVA_HOME 和 ANDROID_HOME。进入解压目录，在 PowerShell 7 运行下方命令。

```powershell
./build.ps1
```

构建脚本直接调用 javac、D8、aapt2、zipalign 和 apksigner。可用 -Jar 和 -Tools 指定 android.jar 文件、构建工具目录的绝对路径。输出为 build/Shiguang.apk。首次构建会在 signing 中创建签名密钥与密码文件，请独立保管并勿公开。压缩包内未包含交付 APK 的签名密钥。自行生成的新签名无法直接覆盖已安装的交付版，请先完整导出和验证备份。

## 测试

test/Check.java 及 test/transfer.cjs 在 JVM 中运行相同的 Vault 和 Transfer 类，使用回环地址与 Chromium 自动测试。test/phone.cjs 用模拟 Phone 接口测试实际前端页面。需要 Node.js、Playwright、Chrome 和 JDK，CHROME 可指定本机浏览器路径。测试是额外的，构建 APK 不需要这些浏览器依赖。

```powershell
New-Item -ItemType Directory -Path scratch -Force
Copy-Item test/boat.jpg scratch/boat.jpg
javac --release 8 -encoding UTF-8 -d scratch/classes src/Vault.java src/Transfer.java src/Comparison.java src/PreviewCache.java test/Check.java test/Privacy.java test/RecoveryCheck.java test/RoundTrip.java test/SafetyCheck.java
java -cp scratch/classes app.shiguang.local.SafetyCheck scratch
java -Xmx24m -cp scratch/classes app.shiguang.local.SafetyCheck scratch large
java -Xmx256m -cp scratch/classes app.shiguang.local.SafetyCheck scratch zip64
java -cp scratch/classes app.shiguang.local.RecoveryCheck scratch
java -Xmx128m -cp scratch/classes app.shiguang.local.RoundTrip scratch
javac --release 8 -encoding UTF-8 -cp "scratch/classes;lib/zxing-core-3.5.3.jar" -d scratch/classes src/Migration.java src/QR.java test/MoveCheck.java
java -cp "scratch/classes;lib/zxing-core-3.5.3.jar" app.shiguang.local.MoveCheck scratch
java -cp scratch/classes app.shiguang.local.Privacy scratch
ffmpeg -hide_banner -loglevel error -f lavfi -i "testsrc2=size=320x180:rate=12" -t 46 -an -c:v libx264 -preset ultrafast -g 12 -crf 31 -movflags +faststart -y scratch/clip18.mp4
javac --release 8 -encoding UTF-8 -cp "scratch/classes;lib/zxing-core-3.5.3.jar" -d scratch/classes test/OriginalCheck.java
java -cp "scratch/classes;lib/zxing-core-3.5.3.jar" app.shiguang.local.OriginalCheck scratch
node test/transfer.cjs scratch
node test/phone.cjs scratch
node test/settings.cjs scratch
node test/safety.cjs scratch
node test/picker.cjs scratch
node test/months.cjs scratch
node test/experience.cjs scratch
node test/journey.cjs scratch
node test/delete.cjs scratch
javac --release 8 -encoding UTF-8 -d scratch/classes src/Playback.java test/PlaybackCheck.java
java -cp scratch/classes app.shiguang.local.PlaybackCheck
node test/player.cjs scratch
$platform="$env:ANDROID_HOME/platforms/android-35/android.jar"
javac --release 8 -encoding UTF-8 -cp "$platform;scratch/classes;lib/zxing-core-3.5.3.jar" -d scratch/classes src/DeviceLibrary.java test/MediaDates.java test/ImportCheck.java test/OrderCheck.java
java -cp "scratch/classes;$platform" app.shiguang.local.MediaDates
java -cp "scratch/classes;lib/zxing-core-3.5.3.jar;$platform" app.shiguang.local.ImportCheck scratch
java -cp "scratch/classes;lib/zxing-core-3.5.3.jar;$platform" app.shiguang.local.OrderCheck scratch
```

测试覆盖浏览器配对、发送权限开关、粘贴事件、文件夹导入、重连及文件完整性、去重、浏览器下载、备份恢复、损坏备份拒绝以及直传关闭。未在 Android 真机上测试。支持 Android API 26+，目标 API 34。

MoveCheck 在同一 JVM 的两个独立资料库间通过回环套接字测试迁移、二次确认、传输中断和续传、空文件、完整性检查、去重、损坏回滚、重复迁移和旋转二维码识别。实际手机的摄像头、系统分享、安装和跨设备网络仍需实测。

另有旧版兼容测试。将 1.0.0 或 1.1.0 的 src/Vault.java 放入 scratch/legacy-src 中，在一个全新的测试目录执行以下命令。请勿对现有个人图库执行测试。

```powershell
javac --release 8 -encoding UTF-8 -d scratch/legacy scratch/legacy-src/Vault.java test/Legacy.java
java -cp scratch/legacy app.shiguang.local.Legacy scratch/fixture
javac --release 8 -encoding UTF-8 -d scratch/classes src/Vault.java test/Upgrade.java
java -cp scratch/classes app.shiguang.local.Upgrade scratch/fixture
```

使用同样方法分别测试 1.2.0、1.3.0、1.4.0、1.5.0、1.6.0、1.7.0、1.8.0、1.8.1、1.8.2、1.8.3、1.8.4、1.8.5、1.8.6、1.8.7、1.8.8、1.8.9、1.8.10 和 1.8.11，在单独目录中用旧版 Vault 和 test/Legacy12.java 生成资料库，再使用当前 Vault 和 test/Upgrade12.java 读取同一测试目录。测试比较升级、ZIP 恢复和移入移出隐私收藏夹前后的元数据。test/Privacy.java 包含 JPEG 重压缩及缩小、普通和隐私数据隔离、备份授权和清理缓存的验证。test/settings.cjs 使用模拟接口和真实前端，不会调用安卓生物识别硬件。

图标包含 Lucide 图标，许可信息附在 assets/index.html 末尾。
