#!/usr/bin/env python3
"""Lemuroid Frontend desktop - download-on-demand core manager (Phase 0).

Decision (Re + matsuri, 2027-01-02): cores are downloaded when needed,
package stays small; bundling all-in-one comes in phase 3.

Downloads <core>_libretro.so/.dll from the libretro buildbot into a
cores/ folder, driven by the shared catalog.json. Already-present cores
are not re-downloaded unless --force.

Usage:
  core_manager.py list
  core_manager.py ensure <system-or-core> [--cores-dir DIR] [--force]
"""
import argparse, json, os, sys, urllib.request, zipfile
from pathlib import Path

CATALOG = json.loads((Path(__file__).parent.parent / "catalog.json").read_text())
CORES = {c["id"]: c for c in CATALOG["cores"]}
SYSTEMS = {s["id"]: s for s in CATALOG["systems"]}
BUILDBOT = "https://buildbot.libretro.com/nightly/{platform}/x86_64/latest/{file}.zip"


def platform():
    return "windows" if os.name == "nt" else "linux"


def core_file(core_id):
    c = CORES[core_id]
    return c["windows_file"] if os.name == "nt" else c["linux_file"]


def resolve(name):
    if name in CORES:
        return name
    if name in SYSTEMS and SYSTEMS[name]["default_core"]:
        return SYSTEMS[name]["default_core"]
    raise SystemExit(f"unknown system/core: {name} (try: core_manager.py list)")


def ensure(name, cores_dir: Path, force=False):
    core_id = resolve(name)
    fname = core_file(core_id)
    dest = cores_dir / fname
    if dest.exists() and not force:
        print(f"{core_id}: already present {dest} ({dest.stat().st_size} bytes)")
        return dest
    url = BUILDBOT.format(platform=platform(), file=fname)
    print(f"{core_id}: downloading {url}")
    cores_dir.mkdir(parents=True, exist_ok=True)
    tmp = cores_dir / (fname + ".zip")
    try:
        urllib.request.urlretrieve(url, tmp)
    except Exception as e:
        raise SystemExit(f"{core_id}: download failed ({e}). "
                         "Core may not exist on buildbot for this platform "
                         "(Android/GLES-only cores need checking).")
    with zipfile.ZipFile(tmp) as z:
        names = [n for n in z.namelist() if n.endswith((".so", ".dll"))]
        if fname not in names:
            raise SystemExit(f"{core_id}: zip contains {names}, expected {fname}")
        z.extract(fname, cores_dir)
    tmp.unlink()
    print(f"{core_id}: ok {dest} ({dest.stat().st_size} bytes)")
    return dest


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("cmd", choices=["list", "ensure"])
    ap.add_argument("name", nargs="?")
    ap.add_argument("--cores-dir", default="cores")
    ap.add_argument("--force", action="store_true")
    a = ap.parse_args()
    if a.cmd == "list":
        for s in CATALOG["systems"]:
            print(f"{s['id']:16s} default={s['default_core']}")
    else:
        if not a.name:
            ap.error("ensure needs a system or core name")
        ensure(a.name, Path(a.cores_dir), a.force)
