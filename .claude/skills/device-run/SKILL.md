---
name: device-run
description: 构建 debug APK 并安装到已连接真机，启动应用并尾随 MarioAdDiag 诊断日志，用于「改 → 真机验证」闭环。涉及向真机安装 APK，仅由用户手动触发。
disable-model-invocation: true
---

# 真机部署与日志尾随

在 mario/ 仓库根目录按顺序执行：

1. 构建：`./gradlew assembleDebug`
2. 确认设备连接：`adb devices`；无设备时停下如实报告，不继续
3. 安装：`adb install -r app/build/outputs/apk/debug/app-debug.apk`
4. 清空日志缓冲并启动主界面：

   ```bash
   adb logcat -c
   adb shell am start -n com.mario.assistant/.MainActivity
   ```

5. 尾随诊断日志：`adb logcat -s MarioAdDiag`（前台运行看实时输出；后台命令加 `-d` 单次转储后退出）

## 验证注意

- 重装 APK（`adb install -r`）后 MIUI 会保留无障碍注册但解绑服务（应用内顶部显示「服务OFF」，点任务按钮会提示「请先开启无障碍服务」）：在**应用进程存活**（先 `am start`）的前提下，用 `adb shell settings put secure enabled_accessibility_services` 重写列表强制重绑（先写不含 mario 条目的列表，约 1.5s 后写回完整列表），日志出现 `onServiceConnected` 即成功
- **run 进行中绝不要重写无障碍设置**：会让服务 onDestroy→重连，正在跑的任务随之终止（真机 2026-11-22 教训）；重绑只允许在无 run 时做
- Diag 文件日志有惰性刷新，`adb shell tail` 可能看不到最近 ~1 分钟的行；实时状态以 `adb logcat -d -s MarioAdDiag` 为准
- 首次安装或数据清除后，提醒用户开启无障碍服务「Mario」；跑任务前确认「后台弹出界面」「显示悬浮窗」两项权限（缺任一会静默拦截后台启动，logcat 出现 `Abort background activity starts`）
- 复盘运行边界与冻结空窗：`adb shell 'grep -E "run (start|stop|finish)|run gap|tick gap|FATAL" /sdcard/Android/data/com.mario.assistant/files/logs/mario.log'`（正则括号由远端 shell 解析，整条命令用单引号）
- 完整日志可拉取：`adb pull /sdcard/Android/data/com.mario.assistant/files/logs ./mario-logs`（当前文件 mario.log，滚动历史 mario.1.log … mario.7.log）
- 运行期间勿将应用从最近任务划掉（杀进程即终止试运行）；MIUI 冻结体现为日志中的 `run gap` / `tick gap`
