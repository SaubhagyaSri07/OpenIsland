#!/usr/bin/env python3
"""Builds a browsable README.md gallery from the Roborazzi screenshots.

Usage: make_gallery.py <screenshots-dir> <output-dir> <commit-sha> <run-url>
Copies PNGs into <output-dir>/images/... and writes <output-dir>/README.md.
"""
import shutil
import sys
from pathlib import Path

src, out, sha, run_url = Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], sys.argv[4]
images = out / "images"
images.mkdir(parents=True, exist_ok=True)

TITLES = {
    "island": "The island",
    "screens": "Settings app",
}


def pretty(name: str) -> str:
    return name.replace("_", " ").replace("-", " · ").strip().capitalize()


lines = [
    "# OpenIsland screenshots",
    "",
    f"Rendered automatically from commit `{sha[:7]}` ([build log]({run_url})).",
    "These are drawn by the test suite on every push to `main`, at several phone sizes and themes.",
    "Every combination of extreme settings is also exercised; a release is only published if all of them pass.",
    "",
]

total = 0
for group in ["island", "screens"]:
    gdir = src / group
    if not gdir.is_dir():
        continue
    lines += [f"## {TITLES[group]}", ""]
    for sub in sorted(p for p in gdir.iterdir() if p.is_dir()):
        pngs = sorted(sub.glob("*.png"))
        if not pngs:
            continue
        lines += [f"### {pretty(sub.name)}", ""]
        dest = images / group / sub.name
        dest.mkdir(parents=True, exist_ok=True)
        cells = []
        for png in pngs:
            shutil.copy2(png, dest / png.name)
            rel = f"images/{group}/{sub.name}/{png.name}"
            width = 260 if group == "screens" else 340
            cells.append(f'<td align="center"><img src="{rel}" width="{width}"><br><sub>{pretty(png.stem)}</sub></td>')
            total += 1
        cols = 3 if group == "screens" else 2
        lines.append("<table>")
        for i in range(0, len(cells), cols):
            lines.append("<tr>" + "".join(cells[i:i + cols]) + "</tr>")
        lines += ["</table>", ""]

lines.insert(4, f"**{total} screenshots.**")
(out / "README.md").write_text("\n".join(lines) + "\n")
print(f"Gallery: {total} images")
