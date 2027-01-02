#!/usr/bin/env python3
"""Lemuroid Frontend desktop - library scanner (Phase 0 prototype).

Mirrors what Android Lemuroid does (scan folders -> identify system ->
map to a libretro core), but for plain Windows/Linux folders instead of
Android SAF. Output is JSON the desktop UI will consume; save layout is
kept Lemuroid-compatible in spirit: saves/<system>/, states/<system>/.

Usage: scan_library.py <rom-folder> [--cores <core-folder>]
Core file names follow libretro buildbot naming:
  Linux: <core>_libretro.so    Windows: <core>_libretro.dll
"""
import argparse, json, os, sys
from pathlib import Path

# Catalog is the shared JSON extracted from Android GameSystem.kt/CoreID.kt
# (tools/extract_catalog.py), so desktop and Android cannot drift apart.
import json as _json
_CATALOG = _json.loads((Path(__file__).parent.parent / "catalog.json").read_text())
SYSTEMS = {s["id"]: (s["supported_extensions"], s["default_core"])
           for s in _CATALOG["systems"]}
# Only unique_extensions identify a system on their own; shared ones
# (iso, zip, bin, cue...) need folder-name context or stay ambiguous.
EXT_INDEX = {}
for _s in _CATALOG["systems"]:
    for _ext in _s["unique_extensions"]:
        EXT_INDEX.setdefault(_ext, []).append(_s["id"])
SHARED_EXT = {}
for _s in _CATALOG["systems"]:
    for _ext in _s["supported_extensions"]:
        SHARED_EXT.setdefault(_ext, []).append(_s["id"])


def core_filename(core: str) -> str:
    ext = "dll" if os.name == "nt" else "so"
    return f"{core}_libretro.{ext}"


def scan(root: Path, cores_dir: Path | None):
    games, ambiguous, unknown = [], [], 0
    for path in sorted(root.rglob("*")):
        if not path.is_file():
            continue
        ext = path.suffix.lower().lstrip(".")
        candidates = EXT_INDEX.get(ext) or SHARED_EXT.get(ext)
        if not candidates:
            unknown += 1
            continue
        if len(candidates) > 1:
            # Prefer a parent folder named after a system, e.g. roms/psp/x.iso
            named = [c for c in candidates
                     if c in {p.lower() for p in path.parts}]
            if len(named) != 1:
                ambiguous.append({"path": str(path), "candidates": candidates})
                continue
            candidates = named
        system = candidates[0]
        core = SYSTEMS[system][1]
        core_file = core_filename(core)
        games.append({
            "title": path.stem, "path": str(path), "system": system,
            "core": core, "core_file": core_file,
            "core_present": bool(cores_dir and (cores_dir / core_file).exists()),
            "save_dir": f"saves/{system}", "state_dir": f"states/{system}",
        })
    return {"games": games, "ambiguous": ambiguous,
            "unknown_files_skipped": unknown}


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("folder")
    ap.add_argument("--cores")
    a = ap.parse_args()
    root = Path(a.folder)
    if not root.is_dir():
        print(f"not a folder: {root}", file=sys.stderr); sys.exit(2)
    print(json.dumps(scan(root, Path(a.cores) if a.cores else None),
                     indent=2, ensure_ascii=False))
