# ManabuPatch (modul suntikan di atas AlphaLemuroid)

Base app AlphaLemuroid tetap bersih (branch main upstream). Semua kode
ManabuPatch terisolasi di modul Gradle `:manabupatch` (paket
`id.manabupatch`, prefs file sendiri `manabupatch`).

## Peta folder
- `manabupatch/src/main/java/id/manabupatch/ManabuSplit.kt` — layout
  floating Learning + posisi layar GBA DS + ManabuPrefs.
- `.../LearningScreen.kt` — floating box (drag/resize/pinch), tema Calm
  Dark Green, token kotoba + popup, ScreenPositionRow.
- `.../ManabuOcr.kt` — capture/OCR ML Kit, AI JSON terstruktur
  (Gemini/Groq), history.
- `.../ManabuDeck.kt` — DeckEntry, storage, DeckExporter (CSV/JSON).
- `.../LearningSettingsScreen.kt` — Patch>Learning (tab API & OCR /
  Saved Decks), hotkey umum+per-core, ManabuCoreSettingsSection.
- `.../ManabuBridge.kt` — bus event hotkey. `ManabuProfile.kt` — profil sistem.
- `manabupatch/core-parts/` — core gba-ds .so (base64 parts, disusun CI).
- `manabupatch/src/main/res/font/` — font pixel.

## Hook minimal di base app
1. `settings.gradle.kts` — include `:manabupatch`.
2. `lemuroid-app/build.gradle.kts` — dependensi modul, applicationId, versi.
3. `BaseGameScreen.kt` — bungkus game dengan `ManabuSplit(...)`.
4. `BaseGameScreenViewModel.kt` — coreId, capture frame, input hotkey.
5. `CoreID.kt` + `GameSystem.kt` — registrasi core GBA DS + layout NDS.
6. `SettingsHubScreen.kt`, `MainNavigationRoutes.kt`, `MainActivity.kt`,
   `strings.xml` — menu Patch > Learning screen.
7. `ControlsSettingsScreen.kt` — `ManabuHotkeySettings()`.
8. `CoreSettingsScreen.kt` — `ManabuCoreSettingsSection()` (1 baris).
9. `ScreenRotation.kt` + `keys.xml`/`strings.xml` — opsi rotasi tambahan.
10. `build.gradle.kts` (root) — pengecualian versi ML Kit dari forced GMS.
11. `.github/workflows/manabupatch-build.yml` — CI build Dynamic debug.
12. `MobileGameScreen.kt` — `ManabuMirrorLayer()` setelah AndroidView
    (mirror GBA DS di bawah touch pads, tombol selalu paling atas).
13. `GameMenuHomeScreen` — Toggle Learning Screen di bawah Cheats.

Update Alpha baru: ambil base baru, pasang ulang modul + hook di atas,
build CI, tes GBA+NDS, rilis `<versi Alpha>+mpN`.
14. `ExternalGameLauncherActivity.kt` + `GameDao.kt` (query fileName) +
    `AndroidManifest.xml` — launch dari frontend eksternal
    (`ManabuExternalLaunch.kt` di modul yang parse intent-nya).

## Dipanggil dari RetroHrai! / frontend lain
Package debug: `id.manabupatch.app.debug`
Activity: `com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity`

Cara panggil yang diterima:
- `ACTION_VIEW` data `file:///path/rom.gba` atau `content://...`
- action `id.manabupatch.action.LAUNCH_GAME`
- extras path ROM: `ROM` / `rom` / `romPath` / `path` / `file` / `uri` / `gamePath`
- extras sistem (opsional): `system` / `platform` / `core` / `emulator`
  (nilai: gba, gb, gbc, nds, 3ds, psp, psvita/vita, nama penuh, nama core)

Konfigurasi RetroHrai! (sekali pasang): buat Custom Platform per sistem,
emulator = ManabuPatch (id.manabupatch.app.debug), metode launch = kirim
file ROM ke app (ACTION_VIEW). Contoh: GBA ekstensi .gba/.gb/.gbc,
NDS .nds, PSP .iso/.cso/.pbp, PS1 .cue/.chd/.pbp, SNES .sfc/.smc,
NES .nes, 3DS .3ds/.cci, PS Vita .vpk — pola yang sama untuk SEMUA
platform Alpha (46 sistem): ekstensi dikenali dari registry sistem Alpha,
core default sistem itu yang jalan; khusus .gba/.gb/.gbc otomatis core
GBA DS patch. Ekstensi ambigu (.zip/.iso/.bin) tambahkan extra system
(mis. --es system psp) atau pastikan game sudah ada di library.
Pilih game di RetroHrai -> langsung masuk game + Learning overlay;
keluar game -> balik ke RetroHrai. Game belum ada di library tetap boot
langsung (diimpor satu file itu).

Contoh manual (am start):
```
am start -n id.manabupatch.app.debug/com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity -a android.intent.action.VIEW -d file://{file.path} --es ROM {file.path}
```
ES-DE: arahkan emulator command ke activity di atas dengan `%ROM%` sebagai
data/extra ROM. ROM yang sudah ada di library langsung jalan; yang belum
ada diimpor satu file itu (sistem ditebak dari ekstensi/extra), jadi
save & setting tetap tersimpan. Shortcut lama `lemuroid://.../play-game/id/<id>`
tetap jalan.
