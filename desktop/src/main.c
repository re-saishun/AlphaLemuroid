/* Lemuroid Frontend (desktop) - Phase 0 libretro host prototype.
 *
 * One source file, Windows + Linux:
 *   Linux : dlopen() a core .so
 *   Windows: LoadLibraryA() a core .dll   (same libretro symbols)
 *
 * Proves the part Android gets from LibretroDroid, done natively:
 * load core -> set callbacks -> load game -> run frames ->
 * receive video (XRGB8888/RGB565/0RGB1555) + audio batches + input.
 *
 * Usage: lemuroid-frontend <core.so|core.dll> [game-file|-] [frames] [out.ppm]
 * Exit 0 only if frames ran and a non-blank frame was received.
 */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "libretro_min.h"

#ifdef _WIN32
#include <windows.h>
typedef HMODULE lib_t;
static lib_t lib_open(const char *p) { return LoadLibraryA(p); }
static void *lib_sym(lib_t h, const char *n) { return (void *)GetProcAddress(h, n); }
static void lib_close(lib_t h) { FreeLibrary(h); }
static const char *lib_err(void) { return "LoadLibrary failed"; }
#else
#include <dlfcn.h>
typedef void *lib_t;
static lib_t lib_open(const char *p) { return dlopen(p, RTLD_NOW | RTLD_LOCAL); }
static void *lib_sym(lib_t h, const char *n) { return dlsym(h, n); }
static void lib_close(lib_t h) { dlclose(h); }
static const char *lib_err(void) { return dlerror(); }
#endif

#define SYM(name) name##_t p_##name
typedef void (*retro_set_environment_t)(retro_environment_t);
typedef void (*retro_set_video_refresh_t)(retro_video_refresh_t);
typedef void (*retro_set_audio_sample_t)(retro_audio_sample_t);
typedef void (*retro_set_audio_sample_batch_t)(retro_audio_sample_batch_t);
typedef void (*retro_set_input_poll_t)(retro_input_poll_t);
typedef void (*retro_set_input_state_t)(retro_input_state_t);
typedef void (*retro_init_t)(void);
typedef void (*retro_deinit_t)(void);
typedef unsigned (*retro_api_version_t)(void);
typedef void (*retro_get_system_info_t)(struct retro_system_info *);
typedef void (*retro_get_system_av_info_t)(struct retro_system_av_info *);
typedef bool (*retro_load_game_t)(const struct retro_game_info *);
typedef void (*retro_unload_game_t)(void);
typedef void (*retro_run_t)(void);
typedef size_t (*retro_serialize_size_t)(void);

static enum retro_pixel_format g_pixfmt = RETRO_PIXEL_FORMAT_0RGB1555;
static unsigned g_w, g_h;
static uint32_t *g_frame; /* last frame, normalized to XRGB8888 */
static unsigned long g_video_frames, g_audio_frames;
static long long g_audio_energy;
static const char *g_system_dir = ".";
static const char *g_save_dir = ".";

static bool env_cb(unsigned cmd, void *data) {
    switch (cmd) {
    case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        g_pixfmt = *(enum retro_pixel_format *)data; return true;
    case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
        *(const char **)data = g_system_dir; return true;
    case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
        *(const char **)data = g_save_dir; return true;
    case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
    case RETRO_ENVIRONMENT_SET_GEOMETRY:
        return true;
    default:
        return false; /* core must tolerate unsupported env commands */
    }
}

static void video_cb(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data) return; /* dupe frame */
    free(g_frame);
    g_frame = malloc((size_t)w * h * 4);
    g_w = w; g_h = h;
    for (unsigned y = 0; y < h; y++) {
        const uint8_t *row = (const uint8_t *)data + y * pitch;
        for (unsigned x = 0; x < w; x++) {
            uint32_t px;
            if (g_pixfmt == RETRO_PIXEL_FORMAT_XRGB8888) {
                px = ((const uint32_t *)row)[x];
            } else if (g_pixfmt == RETRO_PIXEL_FORMAT_RGB565) {
                uint16_t v = ((const uint16_t *)row)[x];
                px = (((v >> 11) & 31) * 255 / 31) << 16 |
                     (((v >> 5) & 63) * 255 / 63) << 8 |
                     ((v & 31) * 255 / 31);
            } else {
                uint16_t v = ((const uint16_t *)row)[x];
                px = (((v >> 10) & 31) * 255 / 31) << 16 |
                     (((v >> 5) & 31) * 255 / 31) << 8 |
                     ((v & 31) * 255 / 31);
            }
            g_frame[y * w + x] = px;
        }
    }
    g_video_frames++;
}
static void audio_cb(int16_t l, int16_t r) {
    g_audio_frames++; g_audio_energy += llabs(l) + llabs(r);
}
static size_t audio_batch_cb(const int16_t *data, size_t frames) {
    for (size_t i = 0; i < frames * 2; i++) g_audio_energy += llabs(data[i]);
    g_audio_frames += frames;
    return frames;
}
static void input_poll_cb(void) {}
static int16_t input_state_cb(unsigned port, unsigned device, unsigned index, unsigned id) {
    (void)port; (void)index;
    /* Phase 0: no real pad yet; report START (id 3) held so cores/tests can
       prove the input path is wired. SDL gamepad replaces this in Phase 1. */
    return (device == RETRO_DEVICE_JOYPAD && id == 3) ? 1 : 0;
}

static int write_ppm(const char *path) {
    FILE *f = fopen(path, "wb");
    if (!f || !g_frame) return -1;
    fprintf(f, "P6\n%u %u\n255\n", g_w, g_h);
    for (unsigned i = 0; i < g_w * g_h; i++) {
        uint8_t rgb[3] = {(g_frame[i] >> 16) & 255, (g_frame[i] >> 8) & 255,
                          g_frame[i] & 255};
        fwrite(rgb, 1, 3, f);
    }
    fclose(f);
    return 0;
}

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "usage: %s <core> [game|-] [frames] [out.ppm]\n", argv[0]);
        return 2;
    }
    const char *core_path = argv[1];
    const char *game_path = argc > 2 ? argv[2] : "-";
    int frames = argc > 3 ? atoi(argv[3]) : 120;
    const char *ppm = argc > 4 ? argv[4] : "out/frame.ppm";

    lib_t lib = lib_open(core_path);
    if (!lib) { fprintf(stderr, "cannot load core %s: %s\n", core_path, lib_err()); return 1; }

#define LOAD(name) SYM(name) = (name##_t)lib_sym(lib, #name); \
    if (!p_##name) { fprintf(stderr, "core missing symbol %s\n", #name); return 1; }
    LOAD(retro_set_environment) LOAD(retro_set_video_refresh)
    LOAD(retro_set_audio_sample) LOAD(retro_set_audio_sample_batch)
    LOAD(retro_set_input_poll) LOAD(retro_set_input_state)
    LOAD(retro_init) LOAD(retro_deinit) LOAD(retro_api_version)
    LOAD(retro_get_system_info) LOAD(retro_get_system_av_info)
    LOAD(retro_load_game) LOAD(retro_unload_game) LOAD(retro_run)
    LOAD(retro_serialize_size)
#undef LOAD

    unsigned api = p_retro_api_version();
    struct retro_system_info info = {0};
    p_retro_get_system_info(&info);
    printf("core: %s %s | api=%u | extensions=%s | need_fullpath=%d\n",
           info.library_name ? info.library_name : "?",
           info.library_version ? info.library_version : "?", api,
           info.valid_extensions ? info.valid_extensions : "-",
           (int)info.need_fullpath);
    if (api != RETRO_API_VERSION) { fprintf(stderr, "unsupported api %u\n", api); return 1; }

    p_retro_set_environment(env_cb);
    p_retro_set_video_refresh(video_cb);
    p_retro_set_audio_sample(audio_cb);
    p_retro_set_audio_sample_batch(audio_batch_cb);
    p_retro_set_input_poll(input_poll_cb);
    p_retro_set_input_state(input_state_cb);
    p_retro_init();

    void *game_data = NULL; size_t game_size = 0;
    struct retro_game_info game = {0};
    const struct retro_game_info *game_arg = NULL;
    if (strcmp(game_path, "-") != 0) {
        FILE *f = fopen(game_path, "rb");
        if (!f) { fprintf(stderr, "cannot open game %s\n", game_path); return 1; }
        fseek(f, 0, SEEK_END); long n = ftell(f); fseek(f, 0, SEEK_SET);
        game_data = malloc(n > 0 ? n : 1); game_size = fread(game_data, 1, n, f); fclose(f);
        game.path = game_path;
        if (!info.need_fullpath) { game.data = game_data; game.size = game_size; }
        game_arg = &game;
    }
    if (!p_retro_load_game(game_arg)) {
        fprintf(stderr, "retro_load_game failed\n"); return 1;
    }
    struct retro_system_av_info av = {0};
    p_retro_get_system_av_info(&av);
    printf("av: %ux%u (max %ux%u) aspect=%.3f fps=%.2f sample_rate=%.0f\n",
           av.geometry.base_width, av.geometry.base_height,
           av.geometry.max_width, av.geometry.max_height,
           av.geometry.aspect_ratio, av.timing.fps, av.timing.sample_rate);

    for (int i = 0; i < frames; i++) p_retro_run();

    size_t state_size = p_retro_serialize_size();
    unsigned long nonzero = 0;
    for (unsigned i = 0; g_frame && i < g_w * g_h; i++)
        if (g_frame[i] & 0xFFFFFF) nonzero++;
    int ppm_ok = write_ppm(ppm) == 0;
    printf("ran %d frames | video_frames=%lu last=%ux%u nonzero_px=%lu | "
           "audio_frames=%lu energy=%lld | serialize_size=%zu | ppm=%s %s\n",
           frames, g_video_frames, g_w, g_h, nonzero, g_audio_frames,
           g_audio_energy, state_size, ppm, ppm_ok ? "ok" : "FAILED");

    p_retro_unload_game();
    p_retro_deinit();
    lib_close(lib);
    free(game_data); free(g_frame);
    int ok = g_video_frames > 0 && nonzero > 0 && ppm_ok;
    printf("RESULT: %s\n", ok ? "PASS" : "FAIL");
    return ok ? 0 : 1;
}
