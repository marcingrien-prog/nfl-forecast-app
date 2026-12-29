"""Use only on the fresh CI emulator. Verify the schedule, insights and the whole playoff path."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

OUT = Path("home-check")
OUT.mkdir(exist_ok=True)
APP = "pl.nflforecastlab"


def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)], timeout=65)


def launch():
    adb("shell", "am", "start", "-W", "-n", APP + "/.MainActivity")
    time.sleep(3)


def capture(name):
    # UIAutomator does not replace an older XML file when a refresh interrupts a dump.
    for n in range(5):
        time.sleep(1 if n == 0 else 2)
        xml = f"/sdcard/home-{name}-{n}.xml"
        (OUT / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
        reply = adb("shell", "uiautomator", "dump", xml)
        if b"dumped to" not in reply:
            print(name, "retry", n, reply.decode()[:110], flush=True)
            continue
        tree = ET.fromstring(adb("exec-out", "cat", xml))
        nodes = [el.attrib for el in tree.iter("node") if el.get("package") == APP]
        visible = texts(nodes)
        if nodes and not any("Odświeżanie…" in t for t in visible):
            break
    else:
        print(adb("logcat", "-d", "AndroidRuntime:E", "*:S").decode()[-1600:])
        raise RuntimeError("No current views for " + name)
    (OUT / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))
    print(name, visible[:18], flush=True)
    return nodes


def texts(nodes):
    return [n["text"] for n in nodes if n.get("text")]


def tap(nodes, label):
    for n in nodes:
        if n.get("content-desc") == label or n.get("text", "").startswith(label):
            x, y, r, b = map(int, re.findall(r"\d+", n["bounds"]))
            adb("shell", "input", "tap", (x+r)//2, (y+b)//2)
            return
    raise AssertionError("Control not found: " + label)


def card_screen(nodes):
    visible = texts(nodes)
    assert not any(t.startswith(("Widok listy", "Raporty obu drużyn", "Widok kart")) for t in visible)
    assert "Terminarz" in visible and "Ranking" in visible
    assert any(re.fullmatch(r"\d\d:\d\d", t) for t in visible)
    assert any("✓ TYP" in t for t in visible), visible
    assert any("%" in t for t in visible), visible


assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
adb("install", "app/build/outputs/apk/debug/app-debug.apk")
# Verify that a clean installation can open the bracket without a server.
adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
launch()
time.sleep(3)
nodes = capture("cards-360")
card_screen(nodes)
tap(nodes, "Strefa")
nodes = capture("zone")
assert "MECZ TYGODNIA" in texts(nodes)
tap(nodes, "Zobacz analizę")
nodes = capture("analysis")
assert "Dlaczego taki typ?" in texts(nodes)
tap(nodes, "Historia szans")
nodes = capture("history")
assert any("pomiar" in t.lower() or "od pierwszej prognozy" in t for t in texts(nodes))
adb("shell", "input", "keyevent", "KEYCODE_BACK")
nodes = capture("zone-back")
tap(nodes, "Play-off")
nodes = capture("bracket")
for stage, count in enumerate([6, 4, 2, 1]):
    teams = [n["content-desc"] for n in nodes if n["content-desc"].startswith("Wybierz ")]
    assert len(teams) == count * 2, teams
    for label in teams[::2]:
        tap(nodes, label)
        time.sleep(.65)
    nodes = capture("stage-" + str(stage))
    assert len([n for n in nodes if n["content-desc"].startswith("Cofnij wybór ")]) == count
    if stage < 3:
        tap(nodes, "Dalej")
        nodes = capture("round-" + str(stage + 1))
assert "Twój mistrz Super Bowl" in texts(nodes)
adb("shell", "am", "force-stop", APP)
launch()
nodes = capture("reopen")
tap(nodes, "Strefa")
nodes = capture("reopen-zone")
tap(nodes, "Play-off")
nodes = capture("persisted")
assert any("13 / 13" in t for t in texts(nodes))
tap(nodes, "Super Bowl")
nodes = capture("champion")
assert "Twój mistrz Super Bowl" in texts(nodes)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
nodes = capture("zone-again")
tap(nodes, "Mecze")
nodes = capture("back")
card_screen(nodes)
tap(nodes, "Ranking")
nodes = capture("ranking")
tap(nodes, "Terminarz")
nodes = capture("schedule")
adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
tap(nodes, next(t for t in texts(nodes) if re.fullmatch(r"\d\d:\d\d", t)))
details = capture("details")
assert any(n.get("content-desc") == "Wróć do meczów" for n in details)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
for w, h in [(640, 1420), (822, 1826)]:
    adb("shell", "wm", "size", f"{w}x{h}")
    time.sleep(2)
    card_screen(capture(f"cards-{w//2}"))
adb("shell", "cmd", "connectivity", "airplane-mode", "disable")
adb("shell", "am", "force-stop", APP)
launch()
time.sleep(6)
card_screen(capture("online"))
