# Endfield FPS Unlocker（终末地 FPS 解锁器）

面向《明日方舟：终末地》（`com.hypergryph.endfield`，同时可选兼容国际服 `com.gryphline.endfield.gp`）的 **LSPosed / Xposed** 帧率解锁模块，用于解除 Android 端 60Hz / 60FPS 帧率与刷新率限制。

> [!CAUTION]
> **封号与反作弊风险警告（使用前必读）**
>
> 本模块**确实使用了进程注入与内存修改技术**：
> 1. **进程与动态库注入**：通过 LSPosed 向游戏主进程（`com.hypergryph.endfield:com.ace.gshell.GP7Worker`）注入 Java Hook 代码并加载原生动态库 `libendfield_fps.so`，通过 `xDL` 定位 `libil2cpp.so` 调用 Unity 内部接口。
> 2. **可执行内存指令改写（默认开启）**：在默认开启 `修改指令锁定 (Patch Opcode)` 时，会通过 `mprotect` 将 `libunity.so` 中 `set_targetFrameRate` 函数入口内存改写为 `RET` 指令（`0xD65F03C0`）。
> 3. **反作弊检测与封号风险**：《明日方舟：终末地》内置 `libtersafe2.so`、`libtprt.so`、`libthemis.so` 等反作弊与安全保护组件。上述注入与内存修改行为**极有可能被反作弊系统检测，进而导致游戏闪退、安全警告甚至账号永久封禁**。
>
> - 参考 `UnityFPSUnlocker` 说明：如遇 `libtprt.so` 等检测，请保持 SELinux 为严格模式（`setenforce 1`）；若希望避免修改 `.text` 可执行内存，可在设置中取消勾选 `修改指令锁定 (Patch Opcode)` 改用**安全轮询模式**（但 LSPosed 与 `.so` 进程注入依然存在，无法消除封号风险）。
> - **请切勿在主力/重要账号上贸然使用。继续使用即表示您完全理解并自行承担由此产生的一切风险与后果。**

---

## 仓库构成

```text
endfield-fps-unlock/
├── README.md                                  # 项目说明文档
├── .gitignore                                 # Git 忽略规则
├── settings.gradle.kts                        # Gradle 仓库与子模块配置
├── build.gradle.kts                           # Gradle 根构建脚本
├── gradle.properties                          # Gradle 全局属性
├── scripts/
│   └── build_apk.sh                           # ARM64 设备端一键编译、16KB 对齐并签名脚本
└── app/
    ├── build.gradle.kts                       # Android 应用与 NDK CMake 构建配置
    ├── proguard-rules.pro                     # 混淆保留规则（Xposed 入口与 JNI 方法）
    └── src/main/
        ├── AndroidManifest.xml                # LSPosed 元数据（xposedmodule / xposedminversion=93 / xposedsharedprefs / xposedscope）
        ├── assets/
        │   └── xposed_init                    # Xposed 入口类声明：com.endfield.fpsunlocker.xposed.EndfieldHook
        ├── cpp/                               # Native C++ 层（编译为 arm64-v8a libendfield_fps.so）
        │   ├── CMakeLists.txt                 # NDK CMake 构建配置（16KB 页对齐、无 libc++_shared 依赖）
        │   ├── jni_entry.cpp                  # JNI 导出接口（nativeStart / nativeSetFocused / JNI_OnLoad）
        │   ├── fps_unlocker.{hpp,cpp}         # 后台线程：等待 libil2cpp.so、Patch/轮询维持、省电模式
        │   ├── unity_engine.{hpp,cpp}         # IL2CPP icall 解析、V-Sync 关闭、分辨率缩放、ARM64 RET 指令改写
        │   ├── logger.hpp                     # Android logcat 日志封装（Tag: EndfieldFPSUnlocker）
        │   └── third/xdl/                     # 嵌入式 HexHacking xDL 1.2.1（MIT），用于绕过命名空间限制查找符号
        ├── java/com/endfield/fpsunlocker/
        │   ├── config/
        │   │   ├── ModuleConfig.java          # 模块配置模型与参数范围校验
        │   │   └── PrefsManager.java          # 基于 xposedsharedprefs 的配置读写与 LSPosed 状态检测
        │   ├── xposed/
        │   │   └── EndfieldHook.java          # LSPosed Hook 主逻辑（Display.Mode / Window / Surface / Native 加载）
        │   └── ui/
        │       ├── MainActivity.java          # 主界面（参考 petitplanet-fps-unlock MainForm 布局）
        │       ├── SettingsActivity.java      # 三标签自动保存设置页（参考 petitplanet-fps-unlock SettingsForm）
        │       ├── DisplayModeHelper.java     # 枚举设备支持的 Display.Mode 刷新率列表
        │       └── Dialogs.java               # 关于弹窗与模块状态诊断弹窗
        └── res/
            ├── drawable/                      # 矢量图标、卡片/输入框/按钮样式资源
            ├── mipmap-anydpi-v26/             # 自适应启动图标
            ├── values/                        # 默认（英文）文案、浅色配色、主题样式、xposed_scope 数组
            ├── values-night/                  # 深色模式配色与主题样式
            └── values-zh/                     # 简体中文界面文案
```

---

## 实现方法

本项目结合 **Java 层 Android 显示刷新率控制** 与 **Native 层 Unity IL2CPP 引擎调用**，分三层解除移动端 60Hz / 60FPS 限制：

### 1. Android 显示与合成层（解除 60Hz 刷新率锁）
- **主进程精确识别**：《明日方舟：终末地》国服 `<application>` 声明了 `android:process=":com.ace.gshell.GP7Worker"`，真正的 Unity 游戏主进程运行在 `com.hypergryph.endfield:com.ace.gshell.GP7Worker` 而非与包名同名的进程中。[`EndfieldHook`](app/src/main/java/com/endfield/fpsunlocker/xposed/EndfieldHook.java) 通过比对 `lpparam.appInfo.processName` 精确命中游戏主进程，同时跳过 `:pushcore`、`:pushservice`、`:GP6Service`、`:GP7Service` 等后台辅助进程。
- **强制高刷显示模式**：Hook `com.unity3d.player.UnityPlayer` 与 `com.unity3d.player.UnityPlayerForActivityOrService` 构造函数，以及 `Activity.onResume` / `onWindowFocusChanged`，通过 `Display.getSupportedModes()` 自动选取当前分辨率下的最高刷新率模式（或用户手动指定的 `Display.Mode`），写入窗口 `WindowManager.LayoutParams.preferredDisplayModeId` 与 `preferredRefreshRate`。
- **防止系统/游戏/Swappy 回退 60Hz**：当启用「锁定窗口与 Surface 刷新率」时，同时拦截 `Window.setAttributes`、Android 11+ `Surface.setFrameRate` 以及 Google Android Frame Pacing 的 `com.google.androidgamesdk.SwappyDisplayManager.setPreferredDisplayModeId`，防止引擎或系统把显示模式降回 60Hz。
- **跨进程配置同步**：借助 LSPosed `xposedsharedprefs=true`，模块 UI 将配置写入世界可读的 `SharedPreferences`（`endfield_fps_prefs`），目标进程通过 `XSharedPreferences` 直接读取，无需额外 Root 文件读写权限。

### 2. Unity 渲染同步与 IL2CPP 引擎层（解除 60FPS 帧率上限）
- **多策略加载 Native 库**：优先调用 `System.loadLibrary("endfield_fps")`，失败时依次回退至解压目录 `lib/arm64/libendfield_fps.so` 与 APK 内未压缩 16KB 页对齐条目 `base.apk!/lib/arm64-v8a/libendfield_fps.so`。
- **无额外运行时依赖**：`libendfield_fps.so` 采用 `-fno-exceptions -fno-rtti -nostdlib++` 与 POSIX `pthread` / `nanosleep` 构建，仅依赖系统 `libc.so`、`libm.so`、`libdl.so`、`liblog.so`，避免在目标游戏进程中触发 `libc++_shared.so` 缺失错误。
- **定位 `libil2cpp.so` 与解析 icall**（参考 `hexstr/UnityFPSUnlocker`）：
  1. 后台线程等待用户配置的延迟秒数（默认 `8s`），循环调用 `xdl_open("libil2cpp.so", XDL_DEFAULT)` 等待引擎加载（最长 60s）。
  2. 通过 `xdl_sym` 获取 `il2cpp_resolve_icall`，轮询等待 Unity 完成内部调用注册后解析：
     - `UnityEngine.Application::set_targetFrameRate` / `get_targetFrameRate`
     - `UnityEngine.QualitySettings::set_vSyncCount` / `get_vSyncCount`
     - `UnityEngine.Screen::get_currentResolution_Injected` / `SetResolution` / `SetResolution_Injected`（仅在用户开启自定义分辨率缩放时调用，规避 `ScreenManager` 尚未初始化前调用导致 `libunity.so` 空指针 `SIGSEGV`）
     - `UnityEngine.Display::GetSystemExtImpl`
  3. 当勾选「关闭垂直同步」时调用 `set_vSyncCount(0)`，并在后台轻量化维持该值不被切场景重置。
  4. **两种帧率维持策略**：
     - **Patch Opcode (RET) 模式（默认）**：调用一次 `set_targetFrameRate(targetFps)` 后，自动识别并追踪 ARM64 无条件跳转 `B` 指令（`0x14000000`），通过 `mprotect` 临时赋予写权限、将函数入口 4 字节改写为 ARM64 `RET`（`0xD65F03C0`），随后调用 `__builtin___clear_cache` 刷新指令缓存并恢复 `PROT_READ | PROT_EXEC` 权限，彻底阻止游戏后续重新锁帧。
     - **安全轮询模式**：关闭 Patch Opcode 或开启「省电模式」时自动启用，不改写任何 `.text` 代码段；按设定间隔（默认 `1000ms`）读取 `get_targetFrameRate()`，一旦被游戏重置便立即恢复目标帧率。
  5. **省电模式**：通过 `Activity.onPause` / `onResume` / `onWindowFocusChanged` 回调 `nativeSetFocused`，游戏失焦/切后台时自动将帧率降为 `10 FPS`，切回前台立即恢复。
  6. **无限制模式处理**：Android 端 Unity 将 `targetFrameRate <= 0`（如 `0` 或 `-1`）视为平台默认 30/60 FPS，因此模块在「无限制」模式下会关闭 V-Sync 并将目标帧率设为 `1000`，从而跑满当前屏幕刷新率上限。

### 3. UI 界面设计（参考 `34736384/petitplanet-fps-unlock`）
- **主界面**：顶部栏内置「选项 ▾」菜单（设置 / 模块状态 / 关于）；下方提供 LSPosed 激活状态提示条、`FPS:` 步进输入框 +「无限制」复选框、双向同步滑块与常用刷新率快捷预设，底部为「自动启动游戏」复选框与「启动游戏」主按钮。
- **设置界面**：顶部保留「所有设置将自动保存」加粗提示，按「常规 / Hook 选项 / 高级」三标签组织全部参数，所有更改实时生效并自动保存，支持浅色与深色主题自适应及中英双语。

---

## 使用方法

### 一、安装与启用
1. 安装模块 APK（`EndfieldFPSUnlocker-v1.0.1.apk`）。
2. 打开 **LSPosed 管理器** → **模块** → 启用 **终末地 FPS 解锁器**。
3. 在模块作用域中确认已勾选 **`com.hypergryph.endfield`**（游玩国际服可同时勾选 `com.gryphline.endfield.gp`）。
4. 打开「终末地 FPS 解锁器」App，确认顶部绿色状态栏显示 **「LSPosed 已激活（配置同步就绪）」**。

### 二、常用配置建议
- **快速解锁 120Hz / 144Hz**：主界面拖动滑块或直接点击预设值（如 `120`、`144`），或勾选「无限制」，然后点击 **启动游戏**。
- **若游戏内出现重新锁回 60 帧**：在「选项 → 设置 → Hook 选项」中确保勾选 **修改指令锁定 (Patch Opcode)** 与 **锁定窗口与 Surface 刷新率**，并将 **注入延迟** 适当调大（如 `10`~`15` 秒，避开游戏启动后期的初始化重置）。
- **若追求零代码段修改或需切后台省电**：取消勾选 **修改指令锁定 (Patch Opcode)**（或直接开启「常规 → 省电模式」），模块将自动以 **安全轮询模式** 运行。
- **查看诊断信息与日志**：
  - 在 App 内点击「选项 → 模块状态」可查看 LSPosed 状态、已安装游戏版本、当前生效配置及设备支持的全部 `Display.Mode`。
  - 终端或 ADB 可通过以下命令实时查看运行日志：
    ```bash
    logcat -s EndfieldFPSUnlocker
    ```

### 三、从源码重新编译

#### 方式 1：Android Studio / Gradle（推荐用于桌面开发）
使用 Android Studio 打开源码根目录（需配置 Android SDK 35 与 NDK），或执行：
```bash
./gradlew assembleRelease
```

#### 方式 2：Android ARM64 设备端脚本编译
在已安装 `clang`、`ndk-sysroot`、`openjdk-21`、`aapt2`、`d8`、`apksigner`、`python` 的环境（如 Termux / AGY）中，先将 `android.jar`（API 34/35）与 `xposed-api-82.jar` 放入 `.build_libs/`，再运行：
```bash
bash scripts/build_apk.sh
```
编译与签名产物将输出至 `dist/EndfieldFPSUnlocker-v1.0.1.apk`。

---

## 参考资料

1. **UnityFPSUnlocker**（Android Unity IL2CPP `il2cpp_resolve_icall` 解析、`RET` 指令锁定与 `Display.Mode` 刷新率设置思路）
   - https://github.com/hexstr/UnityFPSUnlocker
2. **petitplanet-fps-unlock**（主界面布局、选项菜单、三标签自动保存设置界面、无限制与省电模式交互设计）
   - https://github.com/34736384/petitplanet-fps-unlock
3. **HexHacking xDL**（Android 增强型动态链接符号查找库，MIT License）
   - https://github.com/hexhacking/xDL
4. **LSPosed / Xposed Framework API**（`IXposedHookLoadPackage`、`IXposedHookZygoteInit`、`xposedsharedprefs` 跨进程配置机制）
   - https://github.com/LSPosed/LSPosed
5. **Unity & Android 官方文档**
   - `UnityEngine.Application.targetFrameRate` & `QualitySettings.vSyncCount`
   - `android.view.Display.Mode`、`WindowManager.LayoutParams.preferredDisplayModeId`、`android.view.Surface.setFrameRate`

---

> **免责声明**：本模块仅用于技术学习与高刷新率设备体验优化。在联网游戏中使用 Xposed/LSPosed 注入或内存补丁工具存在一定的账号风控风险，请自行评估并承担使用后果。
