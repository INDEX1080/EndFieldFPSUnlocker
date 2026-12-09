#pragma once

namespace endfield {

struct UnlockerConfig {
    int delay_sec = 8;
    int target_fps = 120;
    bool unlimited = false;
    bool mod_opcode = true;
    bool disable_vsync = true;
    bool power_save = false;
    int poll_interval_ms = 1000;
    float scale = 1.0f;
    bool verbose_log = false;
};

namespace FpsUnlocker {

void Start(const UnlockerConfig& cfg);
void SetFocused(bool focused);

} // namespace FpsUnlocker

} // namespace endfield
