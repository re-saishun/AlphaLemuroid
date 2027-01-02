/* Tiny libretro test core: proves the desktop host end-to-end without a ROM.
   Draws an animated XRGB8888 pattern (bar moves; turns green while START is
   held, proving input), emits a 440 Hz tone. Same source builds .so / .dll. */
#include <math.h>
#include <stdlib.h>
#include <string.h>
#include "../src/libretro_min.h"

#ifdef _WIN32
#define EXPORT __declspec(dllexport)
#else
#define EXPORT __attribute__((visibility("default")))
#endif

#define W 320
#define H 240
static retro_environment_t env_cb;
static retro_video_refresh_t video_cb;
static retro_audio_sample_batch_t audio_cb;
static retro_input_poll_t poll_cb;
static retro_input_state_t state_cb;
static uint32_t framebuf[W * H];
static unsigned tick;

EXPORT void retro_set_environment(retro_environment_t cb) {
    env_cb = cb;
    enum retro_pixel_format fmt = RETRO_PIXEL_FORMAT_XRGB8888;
    cb(RETRO_ENVIRONMENT_SET_PIXEL_FORMAT, &fmt);
    bool no_game = true;
    cb(RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME, &no_game);
}
EXPORT void retro_set_video_refresh(retro_video_refresh_t cb) { video_cb = cb; }
EXPORT void retro_set_audio_sample(retro_audio_sample_t cb) { (void)cb; }
EXPORT void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) { audio_cb = cb; }
EXPORT void retro_set_input_poll(retro_input_poll_t cb) { poll_cb = cb; }
EXPORT void retro_set_input_state(retro_input_state_t cb) { state_cb = cb; }
EXPORT void retro_init(void) { tick = 0; }
EXPORT void retro_deinit(void) {}
EXPORT unsigned retro_api_version(void) { return RETRO_API_VERSION; }
EXPORT void retro_get_system_info(struct retro_system_info *i) {
    i->library_name = "LemuroidFrontendTestCore";
    i->library_version = "0.1";
    i->valid_extensions = "bin";
    i->need_fullpath = false;
    i->block_extract = false;
}
EXPORT void retro_get_system_av_info(struct retro_system_av_info *i) {
    i->geometry.base_width = W; i->geometry.base_height = H;
    i->geometry.max_width = W; i->geometry.max_height = H;
    i->geometry.aspect_ratio = (float)W / H;
    i->timing.fps = 60.0; i->timing.sample_rate = 44100.0;
}
EXPORT bool retro_load_game(const struct retro_game_info *g) { (void)g; return true; }
EXPORT void retro_unload_game(void) {}
EXPORT void retro_run(void) {
    poll_cb();
    int start = state_cb(0, RETRO_DEVICE_JOYPAD, 0, 3);
    unsigned bar = (tick * 4) % W;
    for (unsigned y = 0; y < H; y++)
        for (unsigned x = 0; x < W; x++) {
            uint32_t c = ((x >> 4) + (y >> 4)) & 1 ? 0x203040 : 0x101820;
            if (x >= bar && x < bar + 24) c = start ? 0x00C853 : 0xFFB300;
            framebuf[y * W + x] = c;
        }
    video_cb(framebuf, W, H, W * 4);
    int16_t audio[735 * 2];
    for (int i = 0; i < 735; i++) {
        int16_t s = (int16_t)(6000 * sin(2 * 3.14159265 * 440 *
                                         (tick * 735 + i) / 44100.0));
        audio[i * 2] = s; audio[i * 2 + 1] = s;
    }
    audio_cb(audio, 735);
    tick++;
    (void)env_cb;
}
EXPORT size_t retro_serialize_size(void) { return sizeof(tick); }
EXPORT bool retro_serialize(void *d, size_t n) {
    if (n < sizeof(tick)) return false;
    memcpy(d, &tick, sizeof(tick)); return true;
}
EXPORT bool retro_unserialize(const void *d, size_t n) {
    if (n < sizeof(tick)) return false;
    memcpy(&tick, d, sizeof(tick)); return true;
}
EXPORT void retro_reset(void) { tick = 0; }
EXPORT void retro_set_controller_port_device(unsigned p, unsigned d) { (void)p; (void)d; }
EXPORT void retro_cheat_reset(void) {}
EXPORT void retro_cheat_set(unsigned i, bool e, const char *c) { (void)i; (void)e; (void)c; }
EXPORT bool retro_load_game_special(unsigned t, const struct retro_game_info *g, size_t n) {
    (void)t; (void)g; (void)n; return false;
}
EXPORT unsigned retro_get_region(void) { return 0; }
EXPORT void *retro_get_memory_data(unsigned id) { (void)id; return NULL; }
EXPORT size_t retro_get_memory_size(unsigned id) { (void)id; return 0; }
