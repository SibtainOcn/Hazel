"""Fails when a built APK carries the wrong JavaScript runtimes.

Every native ABI in every APK must hold QuickJS. Deno belongs only in GitHub builds and only
for 64-bit ABIs (arm64-v8a, x86_64); 32-bit ABIs and every F-Droid build must not hold it.
The flavor is read from the APK's path (outputs/apk/<flavor>/...) or, failing that, its name.

Usage: python tools/release/check_apk_runtimes.py <apk or folder> [...]
"""
import sys
import zipfile
from pathlib import Path

DENO_ABIS = {"arm64-v8a", "x86_64"}


def flavor_of(apk: Path) -> str:
    text = "/".join(apk.parts).lower()
    for flavor in ("fdroid", "github"):
        if f"/{flavor}/" in text or flavor in apk.name.lower():
            return flavor
    return "github"


def check(apk: Path) -> list[str]:
    with zipfile.ZipFile(apk) as z:
        names = set(z.namelist())
    abis = sorted({n.split("/")[1] for n in names if n.startswith("lib/") and n.count("/") == 2})
    flavor = flavor_of(apk)
    problems = []
    if not abis:
        problems.append("no native libraries")
    for abi in abis:
        if f"lib/{abi}/libqjs.so" not in names:
            problems.append(f"{abi}: libqjs.so missing")
        want = flavor == "github" and abi in DENO_ABIS
        has = f"lib/{abi}/libdeno.so" in names
        if want and not has:
            problems.append(f"{abi}: libdeno.so missing")
        if has and not want:
            problems.append(f"{abi}: libdeno.so must not ship in a {flavor} build")
    print(f"{apk.name} [{flavor}] {', '.join(abis) or '-'}: {'; '.join(problems) or 'OK'}")
    return problems


def main(args: list[str]) -> int:
    apks = []
    for arg in args:
        p = Path(arg)
        apks += sorted(p.rglob("*.apk")) if p.is_dir() else [p]
    if not apks:
        print("No APK found.")
        return 1
    failed = [a for a in apks if check(a)]
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
