"""Reads a `uiautomator dump`.

ui.py texts DUMP                 every text on screen, one per line
ui.py find DUMP TEXT [PACKAGE]   "x y", the centre of the first node whose whole text or description is TEXT;
                                 PACKAGE is a regex on the owning app. Exit 1 when it is not there.
"""

import re
import sys
import xml.etree.ElementTree as ET


def nodes(path):
    try:
        root = ET.parse(path).getroot()
    except (ET.ParseError, OSError) as error:
        sys.exit(f"ui.py: no readable dump: {error}")
    for node in root.iter("node"):
        for text in dict.fromkeys((node.get("text"), node.get("content-desc"))):
            if text and text.strip():
                yield text.strip(), node


def find(path, wanted, package=""):
    for text, node in nodes(path):
        if text != wanted or not re.search(package, node.get("package", "")):
            continue
        left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
        if right > left and bottom > top:
            print((left + right) // 2, (top + bottom) // 2)
            return
    sys.exit(1)


if sys.argv[1:2] == ["texts"] and len(sys.argv) == 3:
    for text, _ in nodes(sys.argv[2]):
        print(text)
elif sys.argv[1:2] == ["find"] and len(sys.argv) in (4, 5):
    find(*sys.argv[2:])
else:
    sys.exit(__doc__)
