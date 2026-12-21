#!/usr/bin/env python3
"""Writes the body of a GitHub release from release_body.md, for both channels.

    python tools/release/release_notes.py --version 2.4.20 --out notes.md
    python tools/release/release_notes.py --version 2.4.21-nightly.3 --commit <sha> --date 2026-12-22 \
        --changes changes.txt --previous previous-body.md --out notes.md

A stable links its release notes; a nightly lists its commits, with the earlier nightlies of the
same version (from the --previous body) below them.
"""
import argparse
import re
import sys
from pathlib import Path

TEMPLATE = Path(__file__).resolve().parent / "release_body.md"
SITE = "https://sibtainocn.github.io/Hazel/hazel/whats-new.html"

# GitHub refuses a body over 125,000 characters.
MAX_NOTES = 115_000
HEADING = re.compile(r"^### Nightly (\d+) changes$")
# First line of the template after the notes.
NOTES_END = '<div align="center">'


def read(path: Path | None) -> str:
    return path.read_text(encoding="utf-8").replace("\r", "") if path and path.is_file() else ""


def earlier_changes(body: str, build: int) -> list[str]:
    kept: list[str] = []
    keeping = False
    for line in body.split("\n"):
        if line.strip() == NOTES_END:
            break
        heading = HEADING.match(line.strip())
        if heading:
            keeping = int(heading.group(1)) < build
        if keeping:
            kept.append(line.rstrip())
    return "\n".join(kept).strip().split("\n") if kept else []


def nightly_notes(build: int, commit: str, date: str, changes: str, previous: str) -> str:
    earlier = earlier_changes(previous, build)
    # A rebase brings listed commits back under new hashes.
    subjects = [s for s in (f"- {line.strip()}" for line in changes.split("\n") if line.strip()) if s not in earlier]
    lines = [
        f"Daily build of the `nightly-core` branch at `{commit[:7]}`, {date}. Not tested on devices; it can break.",
        "",
        "Switch channels in Hazel: Preferences > Software update > Hazel. A nightly installs over a stable build "
        "and keeps your data. Going back to Stable happens with the next stable release.",
        "",
        f"### Nightly {build} changes",
        *(subjects or ["- No changes since the last nightly"]),
    ]
    if earlier:
        lines += ["", *earlier]
    size = 0
    for index, line in enumerate(lines):
        size += len(line) + 1
        if size > MAX_NOTES:
            return "\n".join(lines[:index]).rstrip()
    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", required=True)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--banner-url", default="")
    parser.add_argument("--commit", default="")
    parser.add_argument("--date", default="")
    parser.add_argument("--changes", type=Path)
    parser.add_argument("--previous", type=Path)
    args = parser.parse_args()

    match = re.fullmatch(r"(\d+\.\d+\.\d+)(?:-nightly\.(\d+))?", args.version)
    if not match:
        sys.exit(f"'{args.version}' is neither a stable version (2.4.20) nor a nightly (2.4.21-nightly.3).")
    if match.group(2):
        notes = nightly_notes(int(match.group(2)), args.commit, args.date, read(args.changes), read(args.previous))
    else:
        notes = f"Wondering what's different? Here's [Hazel {args.version} release notes.]({SITE}#v{args.version})"

    body = TEMPLATE.read_text(encoding="utf-8")
    if args.banner_url:
        body = body.replace("{{BANNER_URL}}", args.banner_url)
    else:
        body = "".join(line for line in body.splitlines(keepends=True) if "{{BANNER_URL}}" not in line)
    args.out.write_text(body.replace("{{NOTES}}", notes), encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
