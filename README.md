# MonthEndDataOff

一个轻量的 Android root 工具：每月最后一天 23:50 自动关闭移动数据，并提供立即关闭和 1 分钟后关闭的调试入口。

- 支持 28/29/30/31 天的月份，闰年 2 月按 29 日处理
- 无常驻服务、无轮询线程、无网络权限、无统计 SDK
- Android 7.0+，APK 约 25 KB

## 下载

已签名 APK：

[releases/MonthEndDataOff-v1.2.0.apk](releases/MonthEndDataOff-v1.2.0.apk)

SHA-256：

```text
96E6154A3DF120FFBC4FBAABF77291A9707BA7DD87E5ACBFA98619989DDE3754
```

## 功能

- 每月最后一天 23:50 自动执行 `svc data disable`
- “立即关闭移动数据”按钮用于测试和回放 root 命令
- “1 分钟后自动关闭”按钮用于验证息屏下的完整闹钟链路
- “恢复移动数据（调试）”按钮执行 `svc data enable`
- 开机、应用升级、时间或时区变化后自动重排下一次闹钟
- Android 12+ 支持精确闹钟权限申请；未授权时降级为非精确闹钟并提示
- 界面显示下次执行时间、最近一次结果和 root 命令输出

## 环境要求

- Android 7.0（API 24）及以上
- 已 root，并允许本应用永久使用 root
- Android 12+ 需要授予“闹钟和提醒”/精确闹钟权限
- 建议在系统电池设置中允许本应用后台运行和自启动

## 安装与首次使用

```bash
adb install -r releases/MonthEndDataOff-v1.2.0.apk
```

1. 打开应用。
2. 如果“精确闹钟”未授权，点击“授予精确闹钟权限”并在系统设置中允许。
3. 点击“立即关闭移动数据”。
4. root 管理器弹出授权时选择“永久允许”。
5. 确认移动数据已关闭，再点击“恢复移动数据（调试）”恢复网络。

自动执行时通常无人操作手机，因此必须先完成一次手动点击并永久授权 root。

## 息屏链路测试

1. 确认 root 已永久授权，精确闹钟已授权。
2. 点击“1 分钟后自动关闭（调试）”。
3. 立即锁屏，等待 60 秒。
4. 点亮屏幕，确认移动数据已关闭。
5. 重新打开应用，“最近执行”应显示来源“调试”，随后可恢复移动数据。

调试按钮使用独立的 PendingIntent，不会覆盖每月最后一天的定时任务。

## 工作原理

```text
MainActivity
  └─ 计算本月/下月最后一天 23:50
       └─ AlarmManager 精确闹钟
            └─ AlarmReceiver（校验月末 23:50-23:59）
                 └─ root: svc data disable

“1 分钟后自动关闭”按钮
  └─ 独立精确闹钟（60 秒后）
       └─ AlarmReceiver（校验调试时间窗口）
            └─ root: svc data disable

BootReceiver
  └─ 开机、升级、改时间后重新安排下一次闹钟
```

日期计算由纯 Java 的 `MonthEndCalculator` 实现，测试覆盖普通月份、跨年、闰年 2 月和 23:49/23:50 边界。

## 构建

需要 JDK 17+（推荐 21）和 Android SDK：

- Android SDK Platform 36
- Android Build Tools 36.1.0（包含 `aapt2`、`d8`、`apksigner`）

```powershell
$env:JAVA_HOME = "C:\path\to\jdk-21"
$env:ANDROID_HOME = "C:\path\to\android-sdk"
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

未提供签名环境变量时，构建脚本会生成并使用本地调试签名：

```text
dist\MonthEndDataOff-v1.2.0-debug.apk
```

使用自己的 release 密钥：

```powershell
$env:MONTHEND_KEYSTORE = "C:\path\to\release.jks"
$env:MONTHEND_STORE_PASS = "your-password"
$env:MONTHEND_KEY_ALIAS = "your-key-alias"
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

构建步骤：日期测试 → aapt2 资源编译 → JDK 编译 → R8 压缩/dex → aapt2 资源优化 → zipalign → apksigner。

签名密钥、`signing/`、`build/`、`dist/` 均已加入 `.gitignore`，不会进入仓库。

## 限制

- 必须已 root，并允许本应用永久使用 root。
- 部分 ROM 会限制后台、自启动或精确闹钟；请在系统电池设置中放行。
- 在系统设置中“强行停止”应用会清除闹钟，重新打开应用后才会恢复。
- `svc data disable` 控制系统移动数据，不关闭 Wi-Fi；双卡时不是按单张 SIM 卡分别控制。
- 不同品牌的电话服务实现可能不同，失败时界面会显示 `su exit`、`svc exit` 和 `mobile_data` 调试信息。
- `releases/` 中的 APK 由维护者私钥签名；本地构建默认使用调试签名，不能覆盖安装维护者发布的 APK。
