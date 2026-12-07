# OshinoWhisper

一款给久坐却不知道站起来活动导致腰肌劳损人员用的 **课间铃声模拟器** 闹钟 App：自定义时间段 × 铃声，支持多套「时间段+铃声」组（课表）切换生效，铃声**只从耳机播放**，并在锁屏/杀后台后依然准时响铃。App 名 / 图标 / 守护通知均为 OshinoWhisper 品牌（小忍守护）。

- 技术栈：Kotlin + Jetpack Compose + Material 3，MVVM + UDF，Hilt，Room，DataStore
- 分发：仅国内渠道（应用宝 / 小米 / 华为 / 酷安等），激进保活，**不遵循 Google Play 政策**
- `minSdk 26` / `compileSdk 35` / `targetSdk 35`

---

## 功能

| 模块 | 说明 |
|---|---|
| 铃声组 | 一套「时间段 × 铃声」的课表；手动开关 / 按星期 / 按日期区间 / 星期+日期 四种生效方式，多组并存取并集 |
| 预设模板 | 下拉框一键生成整套时间段并命名：高中课程 / 研究工作 / 番茄钟 三种模式（见下） |
| 时间段 | 名称、时间、铃声、是否震动、**响铃背景图**；**↑↓ 箭头调整顺序**（持久化） |
| 停止方式 | 固定时长自动停（默认 30s）/ **播放完整音频后停**（音乐铃声）/ 手动停，组级可覆盖 |
| 响铃背景 | 每槽位可单独设置背景图，也可设置全局背景图；响铃全屏页显示（带暗化遮罩） |
| 无耳机策略 | 默认仅震动，可配置为扬声器兜底 / 跳过 |
| 首页 | 下次响铃大卡 + 今日时间线；**点任意一条直达对应组编辑** |
| 蓝牙抢回 | 响铃时抢占多设备蓝牙耳机（SCO 脉冲），把耳机从另一台设备抢回本机（见下） |
| 后台保活 | 见「后台保活架构」 |

## 后台保活架构（锁屏 / 杀后台仍响，真机验证通过）

| 层 | 手段 | 说明 |
|---|---|---|
| ① 主链路 | `setAlarmClock()` 单次精确闹钟 + 触发即链式重排 | 系统级投递，Doze 豁免，进程被杀也触发；**绝不用 setRepeating()** |
| ② 常驻守护 | `GuardService`：specialUse FGS + **持续 PARTIAL_WAKE_LOCK** + **进程内精确定时器** | 到点直接 `startForegroundService(AlarmRingingService)`，**不依赖 AlarmManager 送达**（防 OEM 丢精确闹钟） |
| ③ 冗余闹钟 | 主闹钟 +90s 的 `setWindow` 兜底，`RingDedupe`(SharedPreferences) 去重 | 主闹钟被厂商丢弃时兜底触发 |
| ④ 电池豁免 | 首启直授 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`（本机已豁免） | 免除省电投递延迟 |
| ⑤ OEM 白名单 | 首次启动自动跳转 vivo/小米/华为/OPPO 后台管理页 | **vivo 必须用户手动白名单，代码无法完全绕过**（见「vivo 白名单设置」） |
| 兜底 | BootReceiver（BOOT/TIME_SET/TIMEZONE/MY_PACKAGE_REPLACED）重排 | 重启不丢闹钟 |

> 重要结论（真机调试验证）：vivo 灭屏约 5 分钟后会冻结/杀进程（即使挂着 FGS），且会丢弃非白名单应用的精确闹钟、把锁屏后台应用的媒体音量归零。**纯代码无法根治 vivo，用户手动白名单才是根本修复**。代码侧的 GuardService + WakeLock + 进程内定时是增强层，保证进程存活时零依赖 AlarmManager。

## 关键工程知识（后续 Agent 必读，勿"修复"）

以下每一条都是用真机实测换来的，**看起来不对但都是刻意的**。改动前务必理解。

### 1. 音频路由（vivo 真机验证，见 `core/audio/AudioPlayer.kt` 注释）

- `USAGE_ALARM` 携带 `FLAG_AUDIBILITY_ENFORCED(0x800)`，vivo 上被**硬接到扬声器**，永远到不了耳机。
- `MediaPlayer.setPreferredDevice()` 强制定向在 vivo 上会**完全静音**（已实验确认后弃用）。
- **耳机在 → 用 `USAGE_MEDIA` + 系统自然路由** = 正确落到蓝牙 A2DP / 有线耳机，这是唯一可用组合。
- 无耳机兜底 → 用 `USAGE_ALARM`（DND 豁免，但只走扬声器）。
- 改这里之前必须读 `AudioPlayer.kt` 顶部的 KDoc。

### 2. Android 15/16 后台媒体播放

- `targetSdk 35`：应用非前台（灭屏）播放音频，Android 15/16 的机制是**音频焦点限制**（后台 FGS 无可见 Activity 时 `requestAudioFocus` 会失败）；Android 17 起要求**活跃 MediaSession** 否则静音。
- 应对（都已实现）：响铃服务激活 `MediaSessionCompat` + `MediaStyle` 通知（对未来 Android 17 正确且无害）；`AudioPlayer` 请求焦点只作 HINT，**绝不因焦点失败阻塞响铃**。
- API 坑：焦点 Builder 方法是 `setAcceptsDelayedFocusGain`（不是 `setAcceptsDelayedFocus`，API 29+）。
- `androidx.media:media` 的 `MediaSessionCompat` 在 `android.support.v4.media.session` 包（遗留怪癖）；`MediaStyle` 在 `androidx.media.app.NotificationCompat`。

### 3. Hilt 注入 manifest 注册的 Receiver

- `@AndroidEntryPoint` 对 manifest 注册的 `BroadcastReceiver` **无效**（系统实例化，冷启动注入为 null，重排会静默失败）。
- 必须用 `EntryPointAccessors.fromApplication(context, SchedulingEntryPoint::class.java)` + `@EntryPoint @InstallIn(SingletonComponent::class)` 接口。
- `Service` 的 `@AndroidEntryPoint` 正常，冷启动也 OK。

### 4. 蓝牙多设备抢耳机（功能 1，`core/audio/BtStealManager.kt`）

- vivo 多设备耳机优先级：**通话 > 媒体**。铃声属于媒体，**纯 A2DP 播放抢不走另一台设备（B）占用的耳机**——媒体不能抢占媒体。
- 唯一能让耳机切回本机的事件是 **HFP/SCO 通话**。实现：`setCommunicationDevice(SCO设备)` + ~0.5s 语音流脉冲（`USAGE_VOICE_COMMUNICATION`，16kHz mono AudioTrack）让通话通道真正打开，耳机切回本机后 `clearCommunicationDevice()`，再用 A2DP 播铃。
- 坑：`AudioDeviceInfo.isScoDevice()` 是**隐藏 API**（公共 android.jar 里没有），用 `type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO`。
- 设置开关「响铃时抢回蓝牙耳机」（默认关，opt-in），需要 `BLUETOOTH_CONNECT` 运行时权限。
- **尽力而为**，取决于耳机固件；响铃绝不被抢占失败阻塞。

### 5. 时间段排序（↑↓ 箭头）

- 每张时间点卡片右侧有 **↑↓ 箭头按钮**（`Icons.Filled.KeyboardArrowUp/Down`），首项↑禁用、末项↓禁用，点击调 `viewModel.moveSlot(index, index±1)`。
- 曾用拖动手柄实现（`detectDragGesturesAfterLongPress` + 独立手柄 + `IntrinsicSize.Min`），因与卡片内输入框长按冲突 + 操作不直观，已改为箭头方案。
- 持久化：`BellSlot.sortOrder`（Room v2 迁移）；`saveGroup` 是 **deleteByGroup + 按列表位置重插**（赋 sortOrder=index）；`getByGroup` 按 `sortOrder, timeMinutes` 排序。
- 排序只影响编辑页显示顺序；首页时间线与调度按 `timeMinutes` 排序，不受影响。

### 6. 预设模板（`core/domain/BellTemplate.kt`）

- 三种模板：高中课程（45min 课/10min 课间/大课间/眼保健操/1.5h 晚自习）、研究工作（60min 工作/20min 休息）、番茄钟（25min 工作/5min 休息/三循环长休）。
- 统一框架：8:30 第一节课 / 12:00 午休 / 14:00 下午 / 18:00 晚餐 / 19:30-23:00 晚自习。
- 编辑页「预设模板」下拉框选择 → 确认对话框 → `applyTemplate()` 替换全部 slot（自动命名）。用户再配铃声/背景。

### 7. 自定义响铃背景图

- `BellSlot.bgImageUri`（Room v3 迁移）+ 设置页 `globalBgUri`（DataStore）。每槽位优先，其次全局。
- 选择走 SAF `OpenDocument(image/*)` + `takePersistableReadPermission`（复用 RingtonePicker）；图片用 **Coil**（`AsyncImage`）加载。
- 全屏响铃页 `RingingScreen`：有背景图时全屏 Crop 显示 + 黑色 35% 遮罩，文字自动变白；无图回退 primaryContainer。

### 8. 停止模式

- `StopMode`：`GLOBAL`（跟随全局）/ `AUTO_DURATION`（固定秒数，循环）/ `FULL_TRACK`（**播放完整音频一次后停**，`MediaPlayer` 非循环 + `OnCompletionListener` → `stopRinging()`）/ `MANUAL`。
- `AudioPlayer.play(uri, headphonesIn, loop, onComplete)`；`FULL_TRACK` 时 `loop=false` 且不设自动停定时器。

### 9. 精确闹钟权限与「锁屏弹不出响铃页」（2026-12 真机排查）

- **必须同时声明 `USE_EXACT_ALARM` 和 `SCHEDULE_EXACT_ALARM`。** 前者让系统真的放行精确闹钟
  （`dumpsys alarm` 里 `exactAllowReason=policy_permission`）；后者是 OEM 设置页「闹钟和提醒」
  开关的依据。只声明前者时闹钟能响，但荣耀 MagicOS 上该开关**灰置不可点**（AppOp 停在
  `default`），用户无法授权——这就是「权限打不开」的根因。
- 加上 `SCHEDULE_EXACT_ALARM` 后，Android 13+ 新装显示 `granted=false` 是正常的，精确闹钟仍由
  `USE_EXACT_ALARM` 放行，**不要据此判定降级**。
- 监听 `AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` 立即重排
  （`BootReceiver` 已挂）；否则用户刚授权，旧的 `setWindow` 闹钟还要挂到下一次 30 分钟重排。
- **锁屏响铃页弹不出 ≠ 闹钟没触发。** 全屏通知（FSI）在 Android 14+ 由 AppOp
  `USE_FULL_SCREEN_INTENT` 控制，侧载包默认 `default` → 系统直接拒绝（`dumpsys` 里留下
  `rejectTime`）；而 `startActivity` 兜底会被 Android 12+ 的后台启动限制拦住。必须引导用户开
  「全屏通知」。
- 第二道闸更隐蔽：**FSI 只对 IMPORTANCE_HIGH 的通知渠道生效**。MagicOS 会把 `alarm_ringing`
  降到 `IMPORTANCE_DEFAULT`，系统日志明确打印 `InterruptionStateProvider: No Fullscreen:
  NO_FSI_NOT_IMPORTANT_ENOUGH`。渠道一旦建好代码无法改回，只能引导用户调回「重要」。
  `core/keepalive/AlarmReadinessChecker` 已同时检测这两项，首页红条 + 设置页逐项跳转。
- **OriginOS 的 `canUseFullScreenIntent()` 会撒谎**：vivo V2502A/Android 16 上，app-op 为
  `default` 时它仍返回 `true`，但系统照样拒投 FSI。A/B 实测（同一台机、灭屏、后台）：
  op=`default` → 响铃+亮屏但无页面（`rejectTime` 更新、前台仍是桌面/通知栏）；
  op=`allow` → 日志 `Displayed com.kaoyan.bell/.feature.ringing.AlarmActivity +141ms`，页面正常弹出。
  所以 vivo/iQOO 上要用 `AppOpsManager.unsafeCheckOpNoThrow(OPSTR_USE_FULL_SCREEN_INTENT)`
  交叉校验（见 `AlarmReadinessChecker.isFullScreenIntentGranted()`）；MagicOS 则相反——开关打开后
  op 仍是 `default`，所以这个交叉校验只对 vivo/iQOO 生效，否则荣耀用户会永远看到红条。
- 排查口诀：`dumpsys alarm | grep kaoyan`（排没排上、是不是 exact）→
  `cmd appops get com.kaoyan.bell USE_FULL_SCREEN_INTENT`（是否被拒）→
  通知渠道 importance。vivo 过滤 `Log.d`，**保活/调度关键路径一律 `Log.i`**。

---

## 目录结构

```
app/src/main/java/com/kaoyan/bell/
├── core/model/        Room 实体 + 枚举
├── core/data/         AppDatabase(v2)、DAO、GroupRepository、SettingsRepo(DataStore)
├── core/domain/       GroupActivationEvaluator、NextAlarmCalculator、RescheduleUseCase（纯 Kotlin，单测重点）
├── core/scheduling/   AlarmScheduler、AlarmReceiver、BootReceiver、SnoozeUseCase、RingDedupe
├── core/audio/        HeadphoneMonitor、AudioPlayer、BtStealManager、RingtonePicker
├── core/keepalive/    BatteryOptimizationManager、OemAutostartGuide、GuardService
├── core/di/           SchedulingEntryPoint（receiver 冷启动注入入口）
├── feature/home/      首页（时间线可点击进编辑）
├── feature/groups/    组列表 / 组编辑（拖动排序）
├── feature/settings/  响铃行为 + 后台保活权限向导 + 蓝牙抢回开关
├── feature/ringing/   AlarmRingingService(mediaPlayback FGS + MediaSession) + AlarmActivity + RingingScreen
└── ui/                BellApp(导航)、theme、components(共享组件)
```

## 构建 / 测试 / 装机

```bash
# AGP 8.x 需要 JDK 17+；Android Studio 打开会自动配置，
# 命令行构建时显式指定（Windows 下给 .exe 路径也可）：
export JAVA_HOME=/path/to/jdk-17

./gradlew assembleDebug            # 出包 app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease          # 出包 app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # 单元测试

# adb（Windows 一般在 %LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe）
ADB=adb
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
"$ADB" shell am start -n com.kaoyan.bell/.MainActivity

# Git Bash 会把 /sdcard 转成 D:/Git/...，涉及设备路径必须加前缀：
MSYS_NO_PATHCONV=1 "$ADB" shell "run-as com.kaoyan.bell sqlite3 databases/kaoyan_bell.db 'SELECT * FROM bell_slot;'"
```

## 真机调试要点（vivo V2502A，Android 16）

- 设备：**vivo V2502A，Android 16（API 36）**。
- `uiautomator dump` 返回**过期缓存**，不可靠（用截图 + 坐标估算）。
- **logcat 里看不到第三方 App 的 `Log.d`**（vivo 过滤）。排障用：
  - `dumpsys audio | grep -E 'requestAudioFocus|abandonAudioFocus'` —— 有完整历史，能确认响铃是否触发、何时停止
  - `dumpsys media_session | grep kaoyan` —— 是否有活跃媒体会话
  - `dumpsys media.audio_flinger` —— 音轨电平（-20~-40dB = 真实有声音；音轨还在 active = 在响）
  - `dumpsys activity services com.kaoyan.bell` / `dumpsys alarm | grep kaoyan`
- flinger 里的 `G db=-inf` 和 `event:muted` 是**噪音**（已停止的轨道都会有），别误判为静音（早期因此走过弯路）。
- 响铃时长建议短测：`run-as com.kaoyan.bell sqlite3 ... UPDATE bell_slot SET timeMinutes=<now+2> WHERE id=...`，重新进 App 触发重排即可。

## vivo 白名单设置（用户必须手动，代码无法替代）

1. 自启动：`com.vivo.permissionmanager/.activity.BgStartUpManagerActivity`
2. 后台耗电管理 → 允许后台高耗电：`com.iqoo.powersaving/.PowerSavingManagerActivity`
3. 电池优化 → 不优化（本机已豁免，`dumpsys deviceidle whitelist` 可见）
4. 智能后台冻结 → 不受冻结影响（OriginOS 5），改后重启一次
5. 应用音量管理 → 该应用 → 允许与其他应用同时播放（否则锁屏后媒体音量被 vivo 归零）

## 当前状态与待办

**已真机验证**：锁屏/灭屏响铃、耳机只从耳机出声（USAGE_MEDIA→A2DP）、杀进程仍响、拖动排序、首页点进编辑、播放完整音频停止。

**待办 / 注意**：
- [ ] 功能 1（蓝牙抢耳机）**需真机验证**：多设备耳机同时连着本机 + 另一台设备，后者在播时响铃，确认耳机是否切回。若切回后又被 B 抢走，考虑「整个响铃期间保持 SCO 通话通道」兜底。
- [ ] **测试数据清理**：数据库组 3「真机测试」及 slot 11-17（01:07/01:08/01:09/01:16/01:25/01:27/01:28）是真机调试遗留，上线前需清。
- [ ] `GuardService` 常驻 WakeLock 有持续耗电，当前用户接受；可后续做「仅在临近闹钟前启动」优化。
- [ ] 响铃页/深色模式细节打磨。
- [ ] 国内商店上架资料、隐私政策、权限用途说明（工信部合规）。
- [ ] 发布前过一遍下方真机验证清单。

## 真机验证清单（发布前逐项）

```
[ ] Doze：adb shell dumpsys deviceidle force-idle 后闹钟仍准时响
[ ] 锁屏/灭屏：FSI 全屏页出现、AlarmActivity showWhenLocked 可见
[ ] 无耳机(拔线/关BT)：默认只震动；改"扬声器兜底"复验
[ ] 响铃中途拔耳机：声音停、转震动
[ ] 稍后提醒 → 5 分钟后仍响（Doze 下）
[ ] 改系统时间/时区 → 重排正确
[ ] 杀 App → 下次到点仍响
[ ] 重启 → BootReceiver 重排，到点响
[ ] 固定时长 / 播放完整音频 / 手动停止 三种模式
[ ] 拖动排序后保存 → 重进编辑页顺序保持（sortOrder 持久化）
[ ] 首页点时间线 / 下次响铃卡 → 进入对应组编辑
[ ] 多设备蓝牙耳机在另一台设备播放时响铃 → 耳机切回本机（功能1）
[ ] 厂商机后台存活 + 自启动引导页可打开
[ ] 本地音频选铃卸载重装 → persistable 权限仍在
```

---

## 开源与协议

- 仓库：https://github.com/Marasame/OshinoWhisper
- 协议：MIT，见 [LICENSE](LICENSE)
- 当前版本：**1.0.2**

### 1.0.2 修复

- 荣耀 MagicOS：「允许设置闹钟和提醒」开关由灰置不可点变为可开（补声明 `SCHEDULE_EXACT_ALARM`，`USE_EXACT_ALARM` 继续保证精确定时生效）
- vivo/iQOO/荣耀：锁屏、熄屏、切后台时全屏响铃页不弹出的问题——新增权限体检（全屏通知 / 通知渠道级别）与首页告警条
- 新增 `AlarmReadinessChecker`，检测全屏通知 AppOp（OriginOS 需交叉校验原始 op）、通知渠道重要性、精确闹钟、通知权限
- 修正 `FULL_TRACK` 停止方式在无音频（仅震动/跳过）时永远不停的问题
- vivo/iQOO 后台白名单引导补全（后台高耗电、自启动、智能后台冻结、应用音量管理）
- 调度/保活关键路径日志改为 `Log.i`（vivo 会过滤 `Log.d`）
