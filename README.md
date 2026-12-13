# Endfield FPS Unlocker

《明日方舟：终末地》（国服 `com.hypergryph.endfield`，可选兼容国际服 `com.gryphline.endfield.gp`）的 Android **LSPosed / Xposed** 模块，用于解除 60Hz 刷新率锁和 60FPS 帧率上限。

**更新说明**：如无底层修改或小众 Bug 出现，本项目将不再进行更新。

> [!CAUTION]
> **封号风险提示**
>
> - 本模块通过 LSPosed 注入游戏进程并加载原生库 `libendfield_fps.so`，经 `xDL` 调用 `libil2cpp.so` 内部接口。
> - 默认开启的 `修改指令锁定 (Patch Opcode)` 会用 `mprotect` 将 `set_targetFrameRate` 入口改写为 ARM64 `RET` 指令（`0xD65F03C0`）。
> - 游戏内置 `libtersafe2.so`、`libtprt.so`、`libthemis.so` 等安全组件，注入或改写内存都可能触发反作弊检测，导致闪退、警告或封号。
> - 如遇 `libtprt.so` 拦截，请保持 SELinux 为严格模式（`setenforce 1`）；不想修改 `.text` 代码段可在设置里关闭 `修改指令锁定`，改用安全轮询模式（但 LSPosed 与 `.so` 注入仍在，同样有风控风险）。
> - **不要在主力账号上使用，后果自负。**

## 使用方法

1. 前往 [Releases](https://github.com/INDEX1080/EndFieldFPSUnlocker/releases) 下载并安装最新 APK。
2. 在 **LSPosed 管理器** 中启用 **终末地 FPS 解锁器**，确认作用域已勾选 `com.hypergryph.endfield`（玩国际服一并勾选 `com.gryphline.endfield.gp`）。
3. 打开模块主界面，确认顶部显示 **LSPosed 已激活**，选好目标帧率（或勾选「无限制」）后启动游戏。

### 常见选项与排查

- **进游戏后又锁回 60 帧**：在「选项 → 设置 → Hook 选项」确认已开启 **修改指令锁定 (Patch Opcode)** 与 **锁定窗口与 Surface 刷新率**，并将 **注入延迟** 调大至 `10`~`15` 秒，避开游戏启动后期的帧率重置。
- **不改代码段 / 切后台降帧**：关闭 **修改指令锁定** 或开启「常规 → 省电模式」，模块会自动切换为安全轮询模式（切后台降至 10 FPS）。
- **查看状态与日志**：在模块内点「选项 → 模块状态」可核对 LSPosed 状态、游戏版本和设备支持的 `Display.Mode`；需要看详细运行日志可用 ADB / 终端执行：
  ```bash
  logcat -s EndfieldFPSUnlocker
  ```

## 实现原理

- **主进程识别**：国服 `<application>` 声明了 `android:process=":com.ace.gshell.GP7Worker"`，模块在 [`EndfieldHook.java`](app/src/main/java/com/endfield/fpsunlocker/xposed/EndfieldHook.java) 中比对 `lpparam.appInfo.processName` 命中主进程，跳过推送与后台服务进程。
- **解除 60Hz 刷新率锁**：Hook `UnityPlayer` / `UnityPlayerForActivityOrService` 构造及 `Activity` 生命周期，通过 `Display.getSupportedModes()` 为窗口写入 `preferredDisplayModeId`；开启锁定后同时拦截 `Window.setAttributes`、`Surface.setFrameRate` 和 `SwappyDisplayManager.setPreferredDisplayModeId`，防止系统或引擎回退到 60Hz。
- **解除 60FPS 帧率上限**：`libendfield_fps.so` 以 `-fno-exceptions -fno-rtti -nostdlib++` 编译，不依赖 `libc++_shared.so`。后台线程在延迟后通过 `xDL` 找到 `libil2cpp.so` 并调用 `il2cpp_resolve_icall` 解析 `set_targetFrameRate`、`set_vSyncCount` 及分辨率相关接口。
- **帧率维持与无限制模式**：
  - **Patch Opcode（默认）**：设完目标帧率后追踪无条件跳转并改写函数入口为 ARM64 `RET`，刷新指令缓存后恢复 `PROT_READ | PROT_EXEC`。
  - **安全轮询**：按设定间隔检查 `get_targetFrameRate()`，被重置时重新写入，不修改代码段。
  - **无限制模式**：Android 端 Unity 会将 `targetFrameRate <= 0` 视为平台默认 30/60 FPS，因此勾选「无限制」时会关闭 V-Sync 并将目标帧率设为 `1000`，以跑满屏幕刷新率。

## 编译

### Android Studio / Gradle

需配置 Android SDK 35 与 NDK，直接用 Android Studio 打开根目录或执行：

```bash
./gradlew assembleRelease
```

### Android ARM64 设备端脚本

在装有 `clang`、`ndk-sysroot`、`openjdk-21`、`aapt2`、`d8`、`apksigner`、`python` 的环境（如 Termux）中，将 `android.jar`（API 34/35）与 `xposed-api-82.jar` 放到 `.build_libs/`，然后运行：

```bash
bash scripts/build_apk.sh
```

签名后的 APK 会输出至 `dist/EndfieldFPSUnlocker-v1.0.3.apk`。

## 参考项目

- [hexstr/UnityFPSUnlocker](https://github.com/hexstr/UnityFPSUnlocker) — Unity IL2CPP icall 解析、`RET` 锁定与 `Display.Mode` 思路
- [34736384/petitplanet-fps-unlock](https://github.com/34736384/petitplanet-fps-unlock) — 主界面与设置页交互布局
- [hexhacking/xDL](https://github.com/hexhacking/xDL) — Android 动态链接符号查找库（MIT）
- [LSPosed](https://github.com/LSPosed/LSPosed) — Xposed Hook 框架与 `xposedsharedprefs` 跨进程配置

