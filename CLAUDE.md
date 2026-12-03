# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目定位

Mario：基于 Android 无障碍服务的个人任务自动化应用（每日签到 / 蚂蚁森林能量与任务 / 起点读书福利中心），仅本人小米 15 / HyperOS 真机使用。完全离线：Manifest 显式移除 INTERNET 权限，任何改动不得引入联网能力或数据上传。

## 构建与验证

```bash
./gradlew testDebugUnitTest    # 单元测试（全部测 domain 策略类）
./gradlew assembleDebug        # 构建 debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk   # 安装到已连接真机
```

- 纯 Java 17（无 Kotlin）；minSdk 26 / targetSdk 36 / compileSdk 36；依赖本机 ANDROID_HOME 环境变量（local.properties 不入库）
- settings.gradle 设 `FAIL_ON_PROJECT_REPOS`：不得在模块 build.gradle 里添加仓库
- 依赖克制：仅 ML Kit 中文 OCR + JUnit4；加新依赖需说明现有依赖为何不够

## 架构约束

单模块 `:app`，根包 `com.mario.assistant`，三层：application（TaskRunner / RunCoordinator / ActionGate 与各任务 runner）→ domain + infrastructure（a11y / ocr / ui / system）。

- domain/ 是纯 JVM 类，零 Android 依赖，所有 JUnit 单测集中于此；新判定与策略逻辑优先放 domain 保持可测
- 无 DI 框架：`TaskService.onServiceConnected` 手工装配（组合根模式），保持这种显式风格

## 安全红线（最高优先级）

- 所有点击文案必须过 `domain/safety/ActionGuard` 统一闸门；交易类禁词表见 `ActionGuard.java`，广告入口（AD_PROMPT）仅拦「下载/安装」
- 广告落地页内只停留计时，零交互；应用商店/下载页直接返回并跳过
- 每日签到（CHECKIN 面）只认精确文案白名单，同屏推广类文案一律拒绝
- 敏感动作（支付/下单/订阅/授权/验证码）暂停交用户；页面不可识别、按钮歧义时停止并如实报告，不猜测操作
- 不得为「让流程跑通」放宽闸门、绕过广告或验证

## 真机约束（HyperOS / Android 16）

- 流程逻辑必须运行在独立 HandlerThread：实测主线程跨应用手势后会静默停摆
- MIUI MI Daemon 会绕过 AOSP 冻结后台进程，靠 specialUse 前台服务豁免；不要移除前台服务
- 真机跑任务需三项权限：无障碍服务「Mario」+「后台弹出界面」+「显示悬浮窗」
- 每一步适配以真机证据为准；未验证的流程不得标记为已支持

## 代码风格（与 Java 常规不同处）

- 全部 `public final class`，匹配现有紧凑写法（`@Override` 与签名同行、单行 if 可无大括号）
- 注释与 Javadoc 用中文，写实测经验与根因（含日期，如「真机 2026-11-12 …」）
- UI 文案中文硬编码在 Java 里（无 strings.xml），界面程序化构建（无 XML 布局）
- 日志只经 `Diag` 门面（TAG `MarioAdDiag`，双写 logcat + 滚动文件），业务代码禁直接调 `android.util.Log`
- commit 用 gitmoji + 中文，如 `:bug: 修复起点广告链卡死`

## 关键入口

- 新增签到 APP：在 `domain/checkin/CheckinApps.java` 注册表加一条规格（包名/入口路径），复用现有状态机
- 设计文档与每轮真机验证记录：`docs/shipyard/android-task-assistant/`（hld / lld / tasks）
- 日志复盘：`adb shell 'grep -E "run (start|stop|finish)|run gap|tick gap|FATAL" /sdcard/Android/data/com.mario.assistant/files/logs/mario.log'`
