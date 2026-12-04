#!/usr/bin/env python3
"""One set of line icons (24×24, like SF Symbols) for both apps.

    python3 tools/icons.py

writes android/app/src/main/res/drawable/ic_<name>.xml and the ICONS table in web/index.html
(between the ICONS-START / ICONS-END markers). Edit the paths here, never in those files.
"""
import json
import os
import re

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
CIRCLE = "a{r} {r} 0 1 0 0 {d}a{r} {r} 0 1 0 0 -{d}"


def circle(cx, cy, r):
    return f"M{cx} {cy - r}" + CIRCLE.format(r=r, d=2 * r)


# name: (path, filled)
ICONS = {
    "home": ("M3.5 10.5 12 3.5l8.5 7V20a1 1 0 0 1-1 1H15v-6.5H9V21H4.5a1 1 0 0 1-1-1z", False),
    "library": ("M3.5 4h3.5v16H3.5zM9 4h3.5v16H9zM15 5.4l3.4-.9 3.2 14.6-3.4.9z", False),
    "discover": (circle(12, 12, 9) + "M15.8 8.2l-2.3 5.3-5.3 2.3 2.3-5.3z", False),
    "saved": ("M6.5 3.5h11a1 1 0 0 1 1 1v16l-6.5-4.5-6.5 4.5v-16a1 1 0 0 1 1-1z", False),
    "settings": (circle(12, 12, 3) + "M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1"
                 "M5.3 18.7l2.1-2.1M16.6 7.4l2.1-2.1", False),
    "plus": ("M12 5v14M5 12h14", False),
    "close": ("M6.5 6.5l11 11M17.5 6.5l-11 11", False),
    "back": ("M14.5 5 7.5 12l7 7", False),
    "chevron": ("M9.5 5l7 7-7 7", False),
    "list": ("M9 6.5h11M9 12h11M9 17.5h11M4.5 6.5h.01M4.5 12h.01M4.5 17.5h.01", False),
    "sparkles": ("M11 3.5l1.7 4.8 4.8 1.7-4.8 1.7L11 16.5l-1.7-4.8L4.5 10l4.8-1.7zM18.5 14.5l.8 2.2 2.2.8-2.2.8"
                 "-.8 2.2-.8-2.2-2.2-.8 2.2-.8z", False),
    "speaker": ("M4 9.5h3.5L12 5.5v13l-4.5-4H4zM15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11", False),
    "highlighter": ("M4 20.5h7M15 4l5 5-9 9H6v-5z", False),
    "star": ("M12 3.8l2.5 5.1 5.6.8-4.05 3.95.95 5.6L12 16.6l-5 2.65.95-5.6L3.9 9.7l5.6-.8z", False),
    "note": ("M5 4h14v10.5L13.5 20H5zM13.5 20v-5.5H19", False),
    "copy": ("M9 9h10.5v11H9zM5 15.5V4h10.5", False),
    "share": ("M12 3.5v11.5M8 7.5l4-4 4 4M6.5 11H5v9.5h14V11h-1.5", False),
    "trash": ("M4.5 7h15M9.5 7V4.5h5V7M6.5 7l1 13.5h9l1-13.5", False),
    "book": ("M3 5.5c2.7-1.4 6-1.4 9 .8 3-2.2 6.3-2.2 9-.8V19c-2.7-1.4-6-1.4-9 .8-3-2.2-6.3-2.2-9-.8zM12 6.3v13.5",
             False),
    "search": (circle(10.5, 10.5, 6.5) + "M15.5 15.5l5 5", False),
    "moon": ("M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z", False),
    "zoomin": (circle(10.5, 10.5, 6.5) + "M15.5 15.5l5 5M10.5 8v5M8 10.5h5", False),
    "zoomout": (circle(10.5, 10.5, 6.5) + "M15.5 15.5l5 5M8 10.5h5", False),
    "download": ("M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19.5h14", False),
    "more": ("M5.5 12h.01M12 12h.01M18.5 12h.01", False),
    "play": ("M7.5 4.8v14.4L19 12z", True),
    "pause": ("M6.5 5h4v14h-4zM13.5 5h4v14h-4z", True),
    "stop": ("M6 6h12v12H6z", True),
    "headphones": ("M4 15.5v-3a8 8 0 0 1 16 0v3M4 15h3.5v5.5H4zM16.5 15H20v5.5h-3.5z", False),
    "globe": (circle(12, 12, 9) + "M3 12h18M12 3c2.5 2.5 3.5 5.5 3.5 9s-1 6.5-3.5 9c-2.5-2.5-3.5-5.5-3.5-9s1-6.5 3.5-9z",
              False),
    "info": (circle(12, 12, 9) + "M12 11v5.5M12 7.5h.01", False),
    "target": (circle(12, 12, 9) + circle(12, 12, 4.5) + "M12 12h.01", False),
    "bag": ("M5 8h14l-1 12.5H6zM9 8V6.5a3 3 0 0 1 6 0V8", False),
    "quote": ("M5 11h4v6H4v-5.5C4 8.5 5.5 6.5 8 6M15 11h4v6h-5v-5.5c0-3 1.5-5 4-5.5", False),
    "page": ("M6 3.5h8.5L19 8v12.5H6zM14.5 3.5V8H19", False),
    "backup": ("M12 15V4M7.5 8.5 12 4l4.5 4.5M5 14v6h14v-6", False),
    "restore": ("M12 4v11M7.5 10.5 12 15l4.5-4.5M5 14v6h14v-6", False),
    "pencil": ("M4.5 19.5l1-4.5L15.5 5l3.5 3.5-10 10zM13 7.5l3.5 3.5", False),
    "dice": ("M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM8.5 8.5h.01M15.5 8.5h.01"
             "M12 12h.01M8.5 15.5h.01M15.5 15.5h.01", False),
    "bookmark": ("M7 3.5h10v17l-5-3.8-5 3.8z", False),
    "chart": ("M4 20.5h16M6.5 17v-5M11 17V7M15.5 17v-8M20 17V4.5", False),
    "bell": ("M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0", False),
    "shelf": ("M3.5 20.5h17M5 20.5V9h3.5v11.5M8.5 20.5V5.5H12v15M13 7.2l3.3-.9 3.2 13.3-3.3.9z", False),
    "link": ("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1", False),
}


def android(name, path, filled):
    paint = ('android:fillColor="#FFFFFFFF"' if filled else
             'android:fillColor="#00000000"\n        android:strokeColor="#FFFFFFFF"\n        android:strokeWidth="1.8"\n'
             '        android:strokeLineCap="round"\n        android:strokeLineJoin="round"')
    if name == "more":
        paint = paint.replace('strokeWidth="1.8"', 'strokeWidth="2.8"')
    return (f'<?xml version="1.0" encoding="utf-8"?>\n<!-- made by tools/icons.py -->\n'
            f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="24dp"\n'
            f'    android:height="24dp"\n    android:viewportWidth="24"\n    android:viewportHeight="24">\n'
            f'    <path\n        {paint}\n        android:pathData="{path}" />\n</vector>\n')


def main():
    drawable = os.path.join(ROOT, "android", "app", "src", "main", "res", "drawable")
    for name, (path, filled) in ICONS.items():
        with open(os.path.join(drawable, f"ic_{name}.xml"), "w") as f:
            f.write(android(name, path, filled))
    table = {name: [path, 1 if filled else 0] for name, (path, filled) in ICONS.items()}
    web = os.path.join(ROOT, "web", "index.html")
    html = open(web, encoding="utf-8").read()
    block = "/* ICONS-START (tools/icons.py) */\nconst ICONS = " + json.dumps(table, separators=(",", ":")) + ";\n/* ICONS-END */"
    html, n = re.subn(r"/\* ICONS-START.*?ICONS-END \*/", lambda m: block, html, flags=re.S)
    if n != 1:
        raise SystemExit("ICONS markers not found in web/index.html")
    with open(web, "w", encoding="utf-8") as f:
        f.write(html)
    print(f"{len(ICONS)} icons written")


if __name__ == "__main__":
    main()
