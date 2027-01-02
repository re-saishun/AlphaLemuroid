# Lemuroid Frontend — Desktop (Windows + Linux)

Branch `desktop` only. Android lives on `manabupatch`; do not mix.

Frontend + emulator all-in-one, same product as Android: native libretro
host (C11, one source for Windows + Linux), cores downloaded on demand
(decision: bundle later), shared system/core catalog (`catalog.json`,
extracted from Android `GameSystem.kt`/`CoreID.kt` by
`tools/extract_catalog.py`). Branding/logo: `docs/logo.webp` at repo root.

## Layout

- `src/main.c` — libretro host: loads `<core>_libretro.so` (Linux) /
  `<core>_libretro.dll` (Windows), environment/video/audio/input callbacks.
- `catalog.json` — 46 systems, 40 cores, shared with Android.
- `tools/scan_library.py` — scan ROM folders → system → core (JSON).
- `tools/core_manager.py` — download cores on demand from libretro buildbot.
- `testcore/` — tiny libretro core for headless smoke tests (no ROM needed).

## Build

```sh
cmake -S desktop -B desktop/build -DCMAKE_BUILD_TYPE=Release
cmake --build desktop/build --config Release
```

CI (`.github/workflows/desktop-build.yml`) builds + smoke-tests on
ubuntu-latest and windows-latest.

## Roadmap

- Phase 1: SDL3 window/render/audio/gamepad, play a 2D game end to end.
- Phase 2: library UI, in-app core download, core options, shaders, BIOS.
- Phase 3: bundled cores, RetroAchievements, save sync, installer.
