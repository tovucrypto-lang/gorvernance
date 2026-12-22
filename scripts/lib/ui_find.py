#!/usr/bin/env python3
"""Tìm node trong file uiautomator dump và in toạ độ tâm "x y".

Ví dụ:
  ui_find.py dump.xml --text "Đăng nhập"            # text khớp chính xác
  ui_find.py dump.xml --desc "Mở cài đặt cá nhân"   # content-desc khớp chính xác
  ui_find.py dump.xml --text "không đúng" --contains
  ui_find.py dump.xml --text "Đăng xuất" --last     # lấy node cuối (vd. nút trong dialog)
  ui_find.py dump.xml --class EditText --index 1    # EditText thứ 2
Exit code 1 nếu không tìm thấy.
"""
import argparse
import re
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    p = argparse.ArgumentParser()
    p.add_argument("dump")
    p.add_argument("--text")
    p.add_argument("--desc")
    p.add_argument("--class", dest="cls")
    p.add_argument("--contains", action="store_true")
    p.add_argument("--last", action="store_true")
    p.add_argument("--index", type=int, default=0)
    p.add_argument("--same-row-as")
    a = p.parse_args()

    try:
        root = ET.parse(a.dump).getroot()
    except Exception:
        return 1

    def match(value: str, wanted: str) -> bool:
        return wanted in value if a.contains else value == wanted

    anchor_y = None
    if a.same_row_as is not None:
        for n in root.iter("node"):
            if match(n.attrib.get("text", ""), a.same_row_as):
                m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.attrib.get("bounds", ""))
                if m:
                    anchor_y = (int(m.group(2)) + int(m.group(4))) // 2
                    break

    hits = []
    for n in root.iter("node"):
        if a.text is not None and not match(n.attrib.get("text", ""), a.text):
            continue
        if a.desc is not None and not match(n.attrib.get("content-desc", ""), a.desc):
            continue
        if a.cls is not None and not n.attrib.get("class", "").endswith(a.cls):
            continue
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.attrib.get("bounds", ""))
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        cy = (y1 + y2) // 2
        if anchor_y is not None and abs(cy - anchor_y) > 80:
            continue
        hits.append(((x1 + x2) // 2, cy))

    if not hits:
        return 1
    x, y = hits[-1] if a.last else hits[min(a.index, len(hits) - 1)]
    print(f"{x} {y}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
