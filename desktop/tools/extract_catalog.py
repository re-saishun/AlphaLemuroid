#!/usr/bin/env python3
"""Extract shared system/core catalog JSON from Android Kotlin sources.

Authorized by Shiro (2027-01-02) so Android + desktop share one catalog
instead of drifting copies. Reads GameSystem.kt + CoreID.kt as plain text.

Usage: extract_catalog.py <GameSystem.kt> <CoreID.kt> <out.json>
"""
import json, re, sys
from pathlib import Path


def parse_cores(text):
    cores = {}
    pat = re.compile(
        r'^\s{4}([A-Z0-9_]+)\(\s*"([^"]+)",\s*"([^"]+)",\s*"([^"]+)",',
        re.M)
    for enum_name, core_name, display, android_file in pat.findall(text):
        cores[enum_name] = {
            "id": core_name,
            "display_name": display,
            "android_file": android_file,
            # Desktop buildbot naming; verify per core (some cores are
            # Android/GLES-only or named differently on desktop).
            "linux_file": f"{core_name}_libretro.so",
            "windows_file": f"{core_name}_libretro.dll",
            "delivery": "download_on_demand",  # Re, 2027-01-02; bundle = phase 3
        }
    return cores


def ext_list(chunk, field):
    m = re.search(field + r'\s*=\s*listOf\(([^)]*)\)', chunk)
    if not m:
        return None
    return re.findall(r'"([^"]+)"', m.group(1))


def parse_helpers(text):
    """fun fooCoreConfig(...) = SystemCoreConfig(coreID = CoreID.X, ...)"""
    helpers = {}
    for name, core in re.findall(
            r'fun (\w+CoreConfig)\([^)]*\)[^=]*=\s*SystemCoreConfig\(\s*(?:coreID\s*=\s*)?CoreID\.([A-Z0-9_]+)',
            text):
        helpers[name] = core
    return helpers


def parse_systems(text, cores):
    helpers = parse_helpers(text)
    systems = []
    chunks = re.split(r'\n\s+GameSystem\(', text)[1:]
    for chunk in chunks:
        m = re.match(r'\s*SystemID\.([A-Z0-9_]+),\s*"([^"]+)"', chunk)
        if not m:
            continue
        system_id, full_name = m.groups()
        core_enums = []
        # Core references in source order: direct CoreID.X or helper call.
        for m in re.finditer(r'CoreID\.([A-Z0-9_]+)|(\w+CoreConfig)\(', chunk):
            c = m.group(1) or helpers.get(m.group(2))
            if c and c not in core_enums:
                core_enums.append(c)
        unique = ext_list(chunk, 'uniqueExtensions') or []
        supported = ext_list(chunk, 'supportedExtensions') or unique
        systems.append({
            "id": system_id.lower(),
            "libretro_full_name": full_name,
            "cores": [cores[c]["id"] for c in core_enums if c in cores],
            "default_core": cores[core_enums[0]]["id"] if core_enums and core_enums[0] in cores else None,
            "unique_extensions": unique,
            "supported_extensions": supported,
        })
    return systems


if __name__ == "__main__":
    gs_path, core_path, out_path = sys.argv[1:4]
    cores = parse_cores(Path(core_path).read_text())
    systems = parse_systems(Path(gs_path).read_text(), cores)
    catalog = {
        "schema": 1,
        "source": "extracted from GameSystem.kt + CoreID.kt (AlphaLemuroid/Lemuroid-Frontend Android)",
        "core_delivery": "download_on_demand",
        "cores": sorted(cores.values(), key=lambda c: c["id"]),
        "systems": systems,
    }
    Path(out_path).write_text(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n")
    print(f"cores={len(cores)} systems={len(systems)} -> {out_path}")
    for s in systems:
        print(f"  {s['id']:16s} default={s['default_core']} ext={s['supported_extensions']}")
