#pragma once

#include <cstdint>

namespace endfield {

struct Resolution {
    int32_t width = 0;
    int32_t height = 0;
    int32_t refresh_rate = 0;
};

class ScreenManager {
public:
    virtual ~ScreenManager() = default;
    virtual void RequestResolution(int width, int height, int fullscreen_mode, void* preferred_refresh_rate);
};

class UnityEngine {
public:
    static UnityEngine& Instance();

    bool Init(void* il2cpp_handle);
    bool HasTargetFrameRate() const { return set_target_frame_rate_ != nullptr; }
    bool HasGetTargetFrameRate() const { return get_target_frame_rate_ != nullptr; }
    bool HasVSync() const { return set_vsync_count_ != nullptr; }

    Resolution GetSystemExtImpl();
    Resolution GetResolution();

    bool SetFrameRate(int framerate, bool patch_opcode);
    int GetTargetFrameRate();

    bool SetVSyncCount(int count);
    int GetVSyncCount();

    void SetResolutionScale(float scale, bool patch_opcode);

private:
    UnityEngine() = default;

    static bool PatchFuncWithRet(void* func_ptr);

    using il2cpp_resolve_icall_t = void* (*)(const char*);
    using set_targetFrameRate_t = void (*)(int);
    using get_targetFrameRate_t = int (*)();
    using set_vSyncCount_t = void (*)(int);
    using get_vSyncCount_t = int (*)();
    using SetResolution_t = void (*)(int, int, int, void*);
    using get_currentResolution_t = void (*)(Resolution*);
    using GetSystemExtImpl_t = void (*)(void*, int*, int*);

    il2cpp_resolve_icall_t il2cpp_resolve_icall_ = nullptr;
    set_targetFrameRate_t set_target_frame_rate_ = nullptr;
    get_targetFrameRate_t get_target_frame_rate_ = nullptr;
    set_vSyncCount_t set_vsync_count_ = nullptr;
    get_vSyncCount_t get_vsync_count_ = nullptr;
    SetResolution_t set_resolution_internal_ = nullptr;
    get_currentResolution_t get_current_resolution_ = nullptr;
    GetSystemExtImpl_t get_system_ext_impl_ = nullptr;
    ScreenManager* screen_manager_ = nullptr;

    bool target_frame_rate_patched_ = false;
};

} // namespace endfield
