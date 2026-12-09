#include "unity_engine.hpp"

#include <cmath>
#include <cstdint>
#include <sys/mman.h>
#include <unistd.h>

#include "logger.hpp"
#include "third/xdl/xdl.h"

namespace endfield {

namespace {

bool SetMemoryProtection(void* addr, size_t len, int prot) {
    const long page_size = sysconf(_SC_PAGESIZE);
    if (page_size <= 0) {
        return false;
    }
    const uintptr_t p_size = static_cast<uintptr_t>(page_size);
    const uintptr_t start = reinterpret_cast<uintptr_t>(addr) & ~(p_size - 1);
    const uintptr_t end = (reinterpret_cast<uintptr_t>(addr) + len + p_size - 1) & ~(p_size - 1);
    return ::mprotect(reinterpret_cast<void*>(start), end - start, prot) == 0;
}

} // namespace

UnityEngine& UnityEngine::Instance() {
    static UnityEngine instance;
    return instance;
}

bool UnityEngine::Init(void* il2cpp_handle) {
    if (!il2cpp_handle) {
        return false;
    }

    if (!il2cpp_resolve_icall_) {
        il2cpp_resolve_icall_ = reinterpret_cast<il2cpp_resolve_icall_t>(
            xdl_sym(il2cpp_handle, "il2cpp_resolve_icall", nullptr));
        if (!il2cpp_resolve_icall_) {
            EF_LOGE("il2cpp_resolve_icall not found in libil2cpp.so");
            return false;
        }
        EF_LOGD("Resolved il2cpp_resolve_icall at %p", reinterpret_cast<void*>(il2cpp_resolve_icall_));
    }

    if (!set_target_frame_rate_) {
        set_target_frame_rate_ = reinterpret_cast<set_targetFrameRate_t>(
            il2cpp_resolve_icall_("UnityEngine.Application::set_targetFrameRate"));
    }

    if (!get_target_frame_rate_) {
        get_target_frame_rate_ = reinterpret_cast<get_targetFrameRate_t>(
            il2cpp_resolve_icall_("UnityEngine.Application::get_targetFrameRate"));
    }

    if (!set_vsync_count_) {
        set_vsync_count_ = reinterpret_cast<set_vSyncCount_t>(
            il2cpp_resolve_icall_("UnityEngine.QualitySettings::set_vSyncCount"));
    }

    if (!get_vsync_count_) {
        get_vsync_count_ = reinterpret_cast<get_vSyncCount_t>(
            il2cpp_resolve_icall_("UnityEngine.QualitySettings::get_vSyncCount"));
    }

    if (!get_current_resolution_) {
        get_current_resolution_ = reinterpret_cast<get_currentResolution_t>(
            il2cpp_resolve_icall_("UnityEngine.Screen::get_currentResolution_Injected"));
        if (!get_current_resolution_) {
            get_current_resolution_ = reinterpret_cast<get_currentResolution_t>(
                il2cpp_resolve_icall_("UnityEngine.Screen::get_currentResolution"));
        }
    }

    if (!set_resolution_internal_ && !screen_manager_) {
        set_resolution_internal_ = reinterpret_cast<SetResolution_t>(
            il2cpp_resolve_icall_("UnityEngine.Screen::SetResolution"));
        if (!set_resolution_internal_) {
            set_resolution_internal_ = reinterpret_cast<SetResolution_t>(
                il2cpp_resolve_icall_("UnityEngine.Screen::SetResolution_Injected"));
        }
#if defined(__aarch64__)
        if (!set_resolution_internal_) {
            if (void* get_height_ptr = il2cpp_resolve_icall_("UnityEngine.Screen::get_height")) {
                auto* ptr = reinterpret_cast<uint32_t*>(get_height_ptr);
                uint32_t opcode = ptr[1];
                if ((opcode & 0xFC000000U) == 0x94000000U) {
                    int32_t offset = static_cast<int32_t>(opcode << 8) >> 6;
                    auto addr = reinterpret_cast<intptr_t>(get_height_ptr) + 4 + offset;
                    auto get_screen_mgr = reinterpret_cast<void* (*)()>(addr);
                    if (get_screen_mgr) {
                        screen_manager_ = reinterpret_cast<ScreenManager*>(get_screen_mgr());
                    }
                }
            }
        }
#endif
    }

    if (!get_system_ext_impl_) {
        get_system_ext_impl_ = reinterpret_cast<GetSystemExtImpl_t>(
            il2cpp_resolve_icall_("UnityEngine.Display::GetSystemExtImpl"));
    }

    if (set_target_frame_rate_) {
        EF_LOGI("Unity icalls resolved: set_targetFrameRate=%p get_targetFrameRate=%p set_vSyncCount=%p",
                reinterpret_cast<void*>(set_target_frame_rate_),
                reinterpret_cast<void*>(get_target_frame_rate_),
                reinterpret_cast<void*>(set_vsync_count_));
        return true;
    }

    return false;
}

Resolution UnityEngine::GetSystemExtImpl() {
    Resolution res;
    if (get_system_ext_impl_) {
        get_system_ext_impl_(nullptr, &res.width, &res.height);
    }
    return res;
}

Resolution UnityEngine::GetResolution() {
    Resolution res;
    if (get_current_resolution_) {
        get_current_resolution_(&res);
    }
    return res;
}

bool UnityEngine::PatchFuncWithRet(void* func_ptr) {
    if (!func_ptr) {
        return false;
    }

    auto* target = reinterpret_cast<unsigned char*>(func_ptr);

#if defined(__aarch64__)
    // Follow unconditional B trampoline if present (same technique as hexstr/UnityFPSUnlocker)
    auto* instr = reinterpret_cast<uint32_t*>(target);
    uint32_t opcode = instr[0];
    if ((opcode & 0xFC000000U) == 0x14000000U) {
        int32_t offset = static_cast<int32_t>(opcode << 8) >> 6;
        target = reinterpret_cast<unsigned char*>(reinterpret_cast<intptr_t>(target) + offset);
        EF_LOGD("Followed ARM64 B trampoline to %p", target);
    }

    if (!SetMemoryProtection(target, 4, PROT_READ | PROT_WRITE | PROT_EXEC)) {
        EF_LOGE("mprotect(RWX) failed for %p", target);
        return false;
    }

    // ARM64 RET (0xD65F03C0)
    target[0] = 0xC0;
    target[1] = 0x03;
    target[2] = 0x5F;
    target[3] = 0xD6;

    __builtin___clear_cache(reinterpret_cast<char*>(target), reinterpret_cast<char*>(target) + 4);
    SetMemoryProtection(target, 4, PROT_READ | PROT_EXEC);
    return true;

#elif defined(__ARM_ARCH_7A__)
    if ((reinterpret_cast<uintptr_t>(target) & 1U) == 1U) {
        target -= 1;
        if (!SetMemoryProtection(target, 4, PROT_READ | PROT_WRITE | PROT_EXEC)) {
            return false;
        }
        // Thumb: BX LR; NOP
        target[0] = 0x70;
        target[1] = 0x47;
        target[2] = 0x00;
        target[3] = 0xBF;
    } else {
        if (!SetMemoryProtection(target, 4, PROT_READ | PROT_WRITE | PROT_EXEC)) {
            return false;
        }
        // ARM: BX LR
        target[0] = 0x1E;
        target[1] = 0xFF;
        target[2] = 0x2F;
        target[3] = 0xE1;
    }
    __builtin___clear_cache(reinterpret_cast<char*>(target), reinterpret_cast<char*>(target) + 4);
    SetMemoryProtection(target, 4, PROT_READ | PROT_EXEC);
    return true;

#elif defined(__i386__) || defined(__x86_64__)
    if (!SetMemoryProtection(target, 1, PROT_READ | PROT_WRITE | PROT_EXEC)) {
        return false;
    }
    target[0] = 0xC3; // RET
    __builtin___clear_cache(reinterpret_cast<char*>(target), reinterpret_cast<char*>(target) + 1);
    SetMemoryProtection(target, 1, PROT_READ | PROT_EXEC);
    return true;
#else
    return false;
#endif
}

bool UnityEngine::SetFrameRate(int framerate, bool patch_opcode) {
    if (!set_target_frame_rate_) {
        EF_LOGE("set_targetFrameRate is null");
        return false;
    }

    if (target_frame_rate_patched_) {
        EF_LOGD("set_targetFrameRate already patched with RET; skipping write");
        return true;
    }

    set_target_frame_rate_(framerate);

    if (patch_opcode) {
        if (PatchFuncWithRet(reinterpret_cast<void*>(set_target_frame_rate_))) {
            target_frame_rate_patched_ = true;
            EF_LOGI("Patched set_targetFrameRate with RET after applying %d FPS", framerate);
        } else {
            EF_LOGW("Failed to patch set_targetFrameRate opcode; falling back to unpatched state");
            return false;
        }
    }

    return true;
}

int UnityEngine::GetTargetFrameRate() {
    if (get_target_frame_rate_) {
        return get_target_frame_rate_();
    }
    return -999;
}

bool UnityEngine::SetVSyncCount(int count) {
    if (!set_vsync_count_) {
        return false;
    }
    set_vsync_count_(count);
    return true;
}

int UnityEngine::GetVSyncCount() {
    if (get_vsync_count_) {
        return get_vsync_count_();
    }
    return -1;
}

void UnityEngine::SetResolutionScale(float scale, bool patch_opcode) {
    if (scale <= 0.0f || std::fabs(scale - 1.0f) < 0.005f) {
        return;
    }

    Resolution res = GetSystemExtImpl();
    if (res.width <= 0 || res.height <= 0) {
        res = GetResolution();
    }
    if (res.width <= 0 || res.height <= 0) {
        EF_LOGW("Cannot determine screen resolution for scale=%.2f", scale);
        return;
    }

    const int32_t target_w = static_cast<int32_t>(res.width * scale);
    const int32_t target_h = static_cast<int32_t>(res.height * scale);
    int preferred_refresh_rate = 0;

    if (set_resolution_internal_) {
        EF_LOGI("Applying resolution scale %.2f -> %dx%d", scale, target_w, target_h);
        set_resolution_internal_(target_w, target_h, 1, &preferred_refresh_rate);
        if (patch_opcode) {
            PatchFuncWithRet(reinterpret_cast<void*>(set_resolution_internal_));
        }
    } else if (screen_manager_) {
        EF_LOGI("Applying resolution scale %.2f via ScreenManager -> %dx%d", scale, target_w, target_h);
        screen_manager_->RequestResolution(target_w, target_h, 1, &preferred_refresh_rate);
    } else {
        EF_LOGW("Neither SetResolution nor ScreenManager available");
    }
}

} // namespace endfield
