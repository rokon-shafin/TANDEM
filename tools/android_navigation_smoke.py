#!/usr/bin/env python3
"""Check signed-in TANDEM navigation on a connected Android device.

Requires adb and an already signed-in app. Opens screens without submitting forms.
Use --package to select a separately installed test build.
"""
import argparse
import re
import subprocess
import time
import xml.etree.ElementTree as ET


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--package", required=True)
    parser.add_argument("--serial")
    args = parser.parse_args()
    adb = ["adb"] + (["-s", args.serial] if args.serial else [])

    def run(*command):
        return subprocess.check_output(adb + list(command), stderr=subprocess.PIPE)

    dump = "/sdcard/tandem-navigation-smoke.xml"
    tabs = ("Today", "Tasks", "Planner", "Calendar", "More")

    def nodes():
        run("shell", "uiautomator", "dump", dump)
        root = ET.fromstring(run("exec-out", "cat", dump))
        return [(n.get("text", ""), n.get("content-desc", ""), n.get("bounds", ""))
                for n in root.iter("node")]

    def click(label):
        for _ in range(3):
            current = nodes()
            for text, desc, bounds in current:
                if text != label and desc != label:
                    continue
                coords = list(map(int, re.findall(r"\d+", bounds)))
                if len(coords) == 4:
                    x1, y1, x2, y2 = coords
                    if x2 > x1 and y2 > y1:
                        run("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
                        time.sleep(1.5)
                        return
            # Some Compose navigation bars expose labels with empty bounds.
            # Only use the known five-tab layout when all labels are present.
            labels = {text or desc for text, desc, _ in current}
            if all(tab in labels for tab in tabs):
                size = run("shell", "wm", "size").decode()
                match = re.search(r"(\d+)x(\d+)", size)
                if match and label in tabs:
                    width, height = map(int, match.groups())
                    x = round(width * (tabs.index(label) + 0.5) / len(tabs))
                    y = round(height * 0.929)
                    run("shell", "input", "tap", str(x), str(y))
                    time.sleep(1.5)
                    return
            time.sleep(1)
        raise RuntimeError(f"Navigation control not found: {label}")

    def verify(label):
        titles = {
            "Today": ("Good morning", "Good afternoon", "Good evening", "Today"),
            "Tasks": ("Tasks & Projects",),
            "Planner": ("Planner",),
            "Calendar": ("Calendar",),
            "More": ("More",),
        }
        for _ in range(3):
            for text, _, bounds in nodes():
                coords = list(map(int, re.findall(r"\d+", bounds)))
                if (len(coords) == 4 and coords[2] > coords[0] and coords[3] > coords[1]
                        and text.startswith(titles[label])):
                    return
            time.sleep(1)
        raise RuntimeError(f"Visible screen title not found: {label}")

    try:
        run("shell", "monkey", "-p", args.package, "1")
        time.sleep(3)
        for label in tabs:
            click(label)
            verify(label)
            print(f"Verified {label}")
    finally:
        subprocess.run(adb + ["shell", "rm", "-f", dump], capture_output=True)


if __name__ == "__main__":
    main()
