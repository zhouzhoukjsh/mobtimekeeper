<div align="center">
  <img src="app/src/main/res/mipmap-xxhdpi/ic_launcher.png" width="92" alt="">
  <h1>ZhouSys自律使用手机<br>MobTimeKeeper</h1>
  <p>番茄专注   时间控制   长专注锁机</p>
  <p>
    <img alt="platform" src="https://img.shields.io/badge/Android-6.0%2B-16A05A?style=flat-square">
    <img alt="kotlin" src="https://img.shields.io/badge/Kotlin-1.9-16A05A?style=flat-square">
    <img alt="offline" src="https://img.shields.io/badge/offline-local%20only-93A0B3?style=flat-square">
  </p>
</div>

用番茄攒专注，用时间控制管住玩机，用锁机把注意力收回来。


## 功能

| 模块 | 功能 |
| :--- | :--- |
| **番茄专注** | 自定义轮次 / 固定循环 / 累计手动 / 累计固定，四种计时策略；支持正计时、定时番茄、跳过与恢复 |
| **时间控制** | 玩机总时长、指定应用两类；应用支持批量选择；超出限制全屏锁机 |
| **长专注** | 到点自动锁机，锁至时段结束 |
| **统计** | 今日用机、近 7 天日均、今日锁机、今日番茄；近 7 天柱状图、应用排行、时间轴 |
| **悬浮窗** | 常驻小窗显示剩余时间；白名单让路时可直接返回锁机页 |
| **积分** | 完成番茄、每日签到得分；跳过锁机与应急退出扣积分 |
| **白名单** | 锁机白名单与时间控制白名单；系统核心界面（桌面、系统设置、输入法、来电）默认放行 |
| **动态壁纸** | 桌面显示剩余时间与今日统计，背景与显示项可自定义；同时用于后台加固 |
| **桌面小组件** | 今日概览 / 专注倒计时 / 用机时长，三种内容，尺寸自适应 |

## 安装

### 直接安装

| 文件 | 说明 |
| :--- | :--- |
| `mobtimekeeper-1.0.0.apk` | 已签名，可直接安装 |

包名 `com.zhousys.mobtimekeeper`，versionName 1.0.0，versionCode 1，minSdk 23（Android 6.0），targetSdk 34。

### 源码编译

环境要求：

| 项 | 版本 |
| :--- | :--- |
| JDK | 17 及以上 |
| Android SDK | compileSdk 34、build-tools 34.0.0、platform-tools |

Gradle 由工程自带的 Wrapper（8.7）提供，无需另行安装。首次构建前，在工程根目录的 `local.properties` 中写入 `sdk.dir`：

```properties
sdk.dir=/path/to/Android/Sdk
```

构建：

| 命令 | 产物 |
| :--- | :--- |
| `./gradlew assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew assembleRelease` | `app/build/outputs/apk/release/app-release.apk`，使用 `keystore/phonekeeper.jks` 签名（口令 `phonetimekeeper`） |

Wrapper 的发行包地址位于 `gradle/wrapper/gradle-wrapper.properties`，当前指向腾讯云镜像
`https://mirrors.cloud.tencent.com/gradle/gradle-8.7-bin.zip`；如需改用官方源，替换为
`https://services.gradle.org/distributions/gradle-8.7-bin.zip` 即可。

## 首次使用

以下权限缺一不可，均需在系统设置中手动开启；「我的 → 权限与运行」提供入口与实时状态。

| 权限 | 用途 | 未开启的后果 |
| :--- | :--- | :--- |
| 使用情况访问 | 判断前台应用、统计各应用时长 | 时间控制、应用排行、时间轴无数据 |
| 显示在其他应用上层 | 锁机覆盖全屏、显示悬浮小窗 | 锁机无法覆盖其他应用，仅在应用内可见 |
| 通知 | 维持常驻前台服务 | 服务更容易被系统回收 |
| 电池优化白名单 | 避免后台计时被休眠打断 | 息屏期间倒计时可能失准 |

### 国产 ROM 的后台设置

Android 10 起，应用在后台不允许自行弹出 Activity；华为、荣耀、小米、OPPO 等另设「后台弹出界面」
权限，未开启时静默失败——现象是锁机已经触发，却仍能打开抖音等应用。

因此锁机不以启动 Activity 为主要手段，而是用全屏悬浮窗覆盖屏幕（依赖「显示在其他应用上层」权限）。
在此基础上，仍需按机型放开后台限制：

| 厂商 | 路径 |
| :--- | :--- |
| 华为 / 荣耀 | 设置 → 应用和服务 → 应用启动管理 → 关闭「自动管理」，允许自启动、关联启动、后台活动；权限中打开「悬浮窗」「后台弹出界面」 |
| 小米 / Redmi | 设置 → 应用设置 → 应用管理 → 自启动打开；省电策略设为「无限制」；权限管理 → 后台弹出界面 |
| OPPO / 一加 / vivo | 设置 → 电池 → 后台耗电管理 → 允许后台高耗电与后台活动 |
| 通用 | 设置 → 应用 → 电池 → 不限制 |

应用内「我的 → 权限与运行 → 后台运行设置」提供同样的说明与跳转入口。


## 数据

`/data/data/com.zhousys.mobtimekeeper/shared_prefs/phonekeeper.xml` 



## 说明

- 锁机用于帮助守约，不用于防止破解：应急退出始终可用，代价是扣除积分。
- 锁机与时间控制依赖前台服务持续运行。国产 ROM 的后台清理策略差异较大，必要时应手动允许自启动与后台运行。
- 统计基于使用情况访问权限返回的时间戳累加，应用被系统强制停止期间不计时。
- 动态壁纸与桌面小组件为可选功能，不开启不影响番茄与时间控制。
- 本程序由 AI 生成。
