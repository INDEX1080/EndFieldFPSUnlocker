#pragma once

#include <android/log.h>
#include <atomic>

namespace endfield {

constexpr const char* kLogTag = "EndfieldFPSUnlocker";

inline std::atomic<bool> g_verbose_log{false};

#define EF_LOGI(fmt, ...) \
    __android_log_print(ANDROID_LOG_INFO, endfield::kLogTag, fmt, ##__VA_ARGS__)

#define EF_LOGW(fmt, ...) \
    __android_log_print(ANDROID_LOG_WARN, endfield::kLogTag, fmt, ##__VA_ARGS__)

#define EF_LOGE(fmt, ...) \
    __android_log_print(ANDROID_LOG_ERROR, endfield::kLogTag, fmt, ##__VA_ARGS__)

#define EF_LOGD(fmt, ...)                                                        \
    do {                                                                         \
        if (endfield::g_verbose_log.load(std::memory_order_relaxed)) {           \
            __android_log_print(ANDROID_LOG_DEBUG, endfield::kLogTag, fmt, ##__VA_ARGS__); \
        }                                                                        \
    } while (0)

} // namespace endfield
