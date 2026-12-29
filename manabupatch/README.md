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
