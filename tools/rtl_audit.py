#!/usr/bin/env python3
"""Direction audit: left/right gravity is a class of defect, not a case.

In an absolutely positioned frame, Gravity.LEFT is a coordinate on the design surface and is fine.
On text that flows inside its box, LEFT and RIGHT are direction-blind: they stay put when the layout
direction flips, which is exactly the bug a harness render cannot show, because an unattached view tree
never resolves a direction hint and lays everything out left to right.

So every Gravity.LEFT / Gravity.RIGHT has to be one of:
  * a placement, on a line that also sets a LayoutParams, a margin, or a coordinate, or
  * marked with `// rtl:position` on the same line, or
  * gone, replaced by Gravity.START / Gravity.END or by textAlignment.

Exit 1 and list them when an alignment use is unmarked.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SKIP = ("/build/", "/.git/")
PAT = re.compile(r"Gravity\.(LEFT|RIGHT)\b")
PLACEMENT = re.compile(r"LayoutParams|leftMargin|rightMargin|topMargin|setX\(|setY\(|\.x =|\.y =")


def sources():
    for p in ROOT.rglob("*.kt"):
        s = str(p)
        if any(k in s for k in SKIP):
            continue
        if "/src/test/" in s:
            continue
        yield p


def main():
    placement, alignment = [], []
    for p in sorted(sources()):
        for n, line in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            if not PAT.search(line):
                continue
            where = f"{p.relative_to(ROOT)}:{n}"
            if "rtl:position" in line or PLACEMENT.search(line):
                placement.append(where)
            else:
                alignment.append((where, line.strip()))
    print(f"left/right gravity: {len(placement)} placement, {len(alignment)} alignment")
    for where, line in alignment:
        print(f"  ALIGNMENT {where}: {line}")
    return 1 if alignment else 0


if __name__ == "__main__":
    sys.exit(main())
