#include "fps_unlocker.hpp"

#include <atomic>
#include <cmath>
#include <ctime>
#include <pthread.h>

#include "logger.hpp"
#include "third/xdl/xdl.h"
#include "unity_engine.hpp"

namespace endfield {

namespace {

constexpr int kMinFps = 10;
constexpr int kMaxFps = 1000;
constexpr int kUnlimitedFps = 1000;
constexpr int kPowerSaveFps = 10;
constexpr int kLibWaitTimeoutSec = 60;
constexpr int kIcallWaitTimeoutSec = 30;

std::atomic<bool> g_started{false};
std::atomic<bool> g_focused{true};
UnlockerConfig g_config{};

int ClampInt(int v, int lo, int hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}

void SleepMs(int ms) {
    if (ms <= 0) {
        return;
    }
    struct timespec req;
    req.tv_sec = ms / 1000;
    req.tv_nsec = static_cast<long>(ms % 1000) * 1000000L;
    while (::nanosleep(&req, &req) == -1) {
        // Retry if interrupted by signal
    }
}

int ComputeEffectiveFps(const UnlockerConfig& cfg) {
    if (cfg.unlimited) {
        return kUnlimitedFps;
    }
    return ClampInt(cfg.target_fps, kMinFps, kMaxFps);
}

void* WorkerMain(void* /*arg*/) {
    const UnlockerConfig cfg = g_config;
    g_verbose_log.store(cfg.verbose_log, std::memory_order_relaxed);

    const int effective_fps = ComputeEffectiveFps(cfg);
    const int delay_sec = ClampInt(cfg.delay_sec, 0, 120);
    const int poll_ms = ClampInt(cfg.poll_interval_ms, 200, 10000);
    const bool use_opcode_patch = cfg.mod_opcode && !cfg.power_save;

#if defined(__aarch64__)
    const char* arch = "arm64-v8a";
#elif defined(__ARM_ARCH_7A__)
    const char* arch = "armeabi-v7a";
#elif defined(__x86_64__)
    const char* arch = "x86_64";
#else
    const char* arch = "unknown";
#endif

    EF_LOGI("[%s] Starting Endfield FPS Unlocker: target=%d (unlimited=%d) delay=%ds mod_opcode=%d(active=%d) vsync_off=%d power_save=%d poll=%dms scale=%.2f",
            arch,
            effective_fps,
            cfg.unlimited ? 1 : 0,
            delay_sec,
            cfg.mod_opcode ? 1 : 0,
            use_opcode_patch ? 1 : 0,
            cfg.disable_vsync ? 1 : 0,
            cfg.power_save ? 1 : 0,
            poll_ms,
            cfg.scale);

    if (delay_sec > 0) {
        SleepMs(delay_sec * 1000);
    }

    // 1. Wait for libil2cpp.so to be mapped into the game process.
    void* il2cpp_handle = nullptr;
    for (int sec = 0; sec < kLibWaitTimeoutSec; ++sec) {
        il2cpp_handle = xdl_open("libil2cpp.so", XDL_DEFAULT);
        if (il2cpp_handle) {
            EF_LOGI("Opened libil2cpp.so after %d s", sec);
            break;
        }
        SleepMs(1000);
    }

    if (!il2cpp_handle) {
        EF_LOGE("Timed out waiting for libil2cpp.so (%d s)", kLibWaitTimeoutSec);
        return nullptr;
    }

    // 2. Wait for Unity IL2CPP icalls to finish registering.
    auto& unity = UnityEngine::Instance();
    bool resolved = false;
    for (int attempt = 0; attempt < kIcallWaitTimeoutSec * 2; ++attempt) {
        if (unity.Init(il2cpp_handle)) {
            resolved = true;
            break;
        }
        SleepMs(500);
    }

    if (!resolved) {
        EF_LOGE("Failed to resolve UnityEngine.Application::set_targetFrameRate");
        return nullptr;
    }

    // NOTE: Do NOT call UnityEngine.Screen::get_currentResolution_Injected unconditionally here!
    // On Endfield (libunity.so), calling get_currentResolution_Injected before UnityPlayer creates
    // ScreenManager dereferences NULL GetScreenManager() and crashes with SIGSEGV.
    const int before_fps = unity.GetTargetFrameRate();
    const int before_vsync = unity.GetVSyncCount();
    EF_LOGI("Initial Unity state: targetFrameRate=%d vSyncCount=%d", before_fps, before_vsync);

    // 3. Disable V-Sync if requested.
    if (cfg.disable_vsync && unity.HasVSync()) {
        unity.SetVSyncCount(0);
        EF_LOGI("Set QualitySettings.vSyncCount = 0 (readback=%d)", unity.GetVSyncCount());
    }

    // 4. Optional resolution scaling (only if user explicitly requests scale != 1.0).
    if (cfg.scale > 0.0f && std::fabs(cfg.scale - 1.0f) >= 0.005f) {
        unity.SetResolutionScale(cfg.scale, use_opcode_patch);
    }

    // 5. Apply target FPS.
    bool patched = false;
    if (use_opcode_patch) {
        patched = unity.SetFrameRate(effective_fps, /*patch_opcode=*/true);
        EF_LOGI("Applied target FPS=%d with opcode RET lock (success=%d, readback=%d)",
                effective_fps, patched ? 1 : 0, unity.GetTargetFrameRate());
    } else {
        unity.SetFrameRate(effective_fps, /*patch_opcode=*/false);
        EF_LOGI("Applied target FPS=%d in Safe Poll Mode (interval=%dms, readback=%d)",
                effective_fps, poll_ms, unity.GetTargetFrameRate());
    }

    // 6. Maintenance loop:
    //    - In Safe Poll Mode (or if opcode patch failed): keep targetFrameRate synced and support Power Save mode.
    //    - In Opcode Patch Mode with disable_vsync: gently keep vSyncCount at 0 if scene transitions reset it.
    if (!patched) {
        int last_applied_fps = effective_fps;
        while (true) {
            SleepMs(poll_ms);

            const bool focused = g_focused.load(std::memory_order_relaxed);
            const int desired_fps = (cfg.power_save && !focused) ? kPowerSaveFps : effective_fps;

            bool need_set_fps = (desired_fps != last_applied_fps);
            if (!need_set_fps && unity.HasGetTargetFrameRate()) {
                const int current_fps = unity.GetTargetFrameRate();
                if (current_fps != desired_fps) {
                    EF_LOGD("Game changed targetFrameRate to %d; restoring %d", current_fps, desired_fps);
                    need_set_fps = true;
                }
            } else if (!unity.HasGetTargetFrameRate()) {
                need_set_fps = true;
            }

            if (need_set_fps) {
                unity.SetFrameRate(desired_fps, false);
                last_applied_fps = desired_fps;
            }

            if (cfg.disable_vsync && unity.HasVSync()) {
                const int current_vsync = unity.GetVSyncCount();
                if (current_vsync != 0) {
                    EF_LOGD("Game changed vSyncCount to %d; restoring 0", current_vsync);
                    unity.SetVSyncCount(0);
                }
            }
        }
    } else if (cfg.disable_vsync && unity.HasVSync()) {
        while (true) {
            SleepMs(2000);
            if (unity.GetVSyncCount() != 0) {
                EF_LOGD("Restoring vSyncCount = 0");
                unity.SetVSyncCount(0);
            }
        }
    }

    return nullptr;
}

} // namespace

namespace FpsUnlocker {

void Start(const UnlockerConfig& cfg) {
    bool expected = false;
    if (!g_started.compare_exchange_strong(expected, true)) {
        EF_LOGD("FpsUnlocker::Start already invoked; ignoring duplicate call");
        return;
    }
    g_config = cfg;
    pthread_t tid;
    if (pthread_create(&tid, nullptr, WorkerMain, nullptr) == 0) {
        pthread_detach(tid);
    } else {
        g_started.store(false);
        EF_LOGE("Failed to create FPS unlocker worker thread");
    }
}

void SetFocused(bool focused) {
    g_focused.store(focused, std::memory_order_relaxed);
    EF_LOGD("Activity focus state changed -> %d", focused ? 1 : 0);
}

} // namespace FpsUnlocker

} // namespace endfield
