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


def capture(name, expected=None):
    # UIAutomator does not replace an older XML file when a refresh interrupts a dump.
    for n in range(5):
        time.sleep(.45 if n == 0 else 1.5)
        xml = f"/sdcard/home-{name}-{n}.xml"
        reply = adb("shell", "uiautomator", "dump", xml)
        if b"dumped to" not in reply:
            print(name, "retry", n, reply.decode()[:110], flush=True)
            continue
        tree = ET.fromstring(adb("exec-out", "cat", xml))
        nodes = [el.attrib for el in tree.iter("node") if el.get("package") == APP]
        visible = texts(nodes)
        if expected and not any(expected in (n["content-desc"],n["text"]) for n in nodes):
            print(name, "awaiting", expected, visible[:3], flush=True)
            continue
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
    assert "Karty" in visible and "Ranking" in visible
    assert any(re.fullmatch(r"\d\d:\d\d", t) for t in visible)
    assert any("✓ TYP" in t for t in visible), visible
    assert any("%" in t for t in visible), visible


assert adb("shell", "getprop", "ro.kernel.qemu").strip() == b"1"
adb("install", "app/build/outputs/apk/debug/app-debug.apk")
# Verify that a clean installation can open the bracket without a server.
adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
launch()
time.sleep(3)
def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.65)


def find(nodes, label):
    for i in range(5):
        if any(n["text"].startswith(label) or n["content-desc"].startswith(label) for n in nodes):
            return nodes
        adb("shell", "input", "swipe", 365, 1080, 365, 600, 510)
        nodes = capture("look-" + str(i))
    raise AssertionError("Missing " + label)


def board(nodes):
    labels = texts(nodes)
    assert "TERMINARZ" in labels, labels
    assert "ANALIZA MECZU" not in [n["content-desc"] for n in nodes]
    return next(n["content-desc"] for n in nodes if n["content-desc"].startswith("Mecz "))


# The bundled week crosses New Year in Warsaw. Verify daily filtering,
# going back from a team card and the next unpublished round while offline.
nodes = capture("agenda")
original = board(nodes)
assert any(n["content-desc"] == "Cała kolejka, 16 meczów" for n in nodes)
day = next(n["content-desc"] for n in nodes if n["content-desc"].endswith(", 12 meczów"))
tap(nodes,day)
nodes = capture("sunday")
sunday = board(nodes)
assert original != sunday
tap(nodes, sunday)
nodes = capture("sunday-match")
assert any("01  /  12" in t for t in texts(nodes))
back()
nodes = capture("sunday-return")
assert board(nodes)==sunday
tap(nodes,"Cała kolejka, 16 meczów")
nodes = capture("all-games")
assert board(nodes)==original
tap(nodes, "Następna kolejka")
nodes = capture("next-week")
fixture = board(nodes)
assert fixture.endswith("bez prognozy") and "18. KOLEJKA" in texts(nodes)
tap(nodes,fixture)
pending = capture("pending")
assert "CZEKAMY NA PROGNOZĘ" in texts(pending)
assert not any("ANALIZA MECZU" == n["content-desc"] for n in pending)
tap(pending,"Otwórz terminarz")
nodes = capture("pending-return")
assert board(nodes)==fixture
tap(nodes,"Poprzednia kolejka")
nodes = capture("first-week")
assert board(nodes)==original
tap(nodes,original)
nodes = capture("studio")
assert "ANALIZA MECZU" in [n["content-desc"] for n in nodes]
tap(nodes, "Następny mecz")
other = capture("second")
assert texts(nodes) != texts(other)
tap(other,"Następny mecz")
third = capture("third")
assert texts(third) != texts(other)
tap(third,"Poprzedni mecz")
repeat = capture("return-second")
assert "02  /  " in " ".join(texts(repeat)) and texts(repeat) == texts(other)
adb("shell", "input", "swipe", 140, 740, 630, 740, 430)
nodes = capture("swipe")
assert texts(nodes) != texts(other)
tap(nodes, "ANALIZA MECZU")
nodes = capture("match")
tap(nodes, "Składy")
nodes = capture("roster")
tap(nodes, "Historia szans")
nodes = capture("timeline")
tap(nodes, "Analiza")
nodes = capture("match-back")
tap(nodes, "Przed meczem")
nodes = capture("countdown")
adb("shell","pm","grant",APP,"android.permission.POST_NOTIFICATIONS")
tap(find(nodes,"Powiadom o zmianie składu"),"Powiadom o zmianie składu")
nodes = capture("watching")
assert any(n["content-desc"] == "Wyłącz powiadomienia" for n in nodes), texts(nodes)
jobs=adb("shell","dumpsys","jobscheduler").decode()
registered=[x for x in jobs.splitlines() if "MatchAlerts" in x]
print("Registered background checks", registered[:3], flush=True)
assert registered, "Missing pending MatchAlerts job"
tap(nodes, "Wyłącz powiadomienia")
back()
nodes = capture("again")
tap(find(nodes, "Detektor porażek"), "Detektor porażek")
nodes = capture("radar")
tap(find(nodes, "Sprawdź odporność typu"), "Sprawdź odporność typu")
nodes = capture("sim")
tap(find(nodes, "Bez QB"), "Bez QB")
nodes = capture("without-qb")
assert "Scenariusz testowy" in " ".join(texts(nodes))
back()
back()
nodes = capture("match-return")
tap(find(nodes, "Mapa przewag"), "Mapa przewag")
nodes = capture("field")
tap(nodes, "3. długa")
nodes = capture("long")
back()
nodes = capture("on-match")
tap(find(nodes, "Podobne mecze"), "Podobne mecze")
nodes = capture("similar")
tap(nodes, "Następne")
assert "2   /" in " ".join(texts(capture("other-similar")))
back()
back()
nodes = capture("after-match")
tap(nodes,"Wyniki")
nodes = capture("results")
tap(nodes,next(n["content-desc"] for n in nodes if n["content-desc"].startswith("Powtórka ")))
nodes = capture("replay")
assert "PO MECZU" in texts(nodes)
tap(nodes, "Poprzednie")
capture("play")
back()
nodes = capture("return-results")
tap(nodes, "Skuteczność")
nodes = capture("accuracy")
assert "TRAFIONE" in texts(nodes) and "BŁĘDNE" in texts(nodes), texts(nodes)
tap(find(nodes,"Jak liczymy trafność?"),"Jak liczymy trafność?")
nodes = capture("accuracy-expanded")
assert any("Model bazowy" in t or "zapis na tym telefonie" in t for t in texts(nodes))
tap(nodes, "Informacje")
nodes = capture("info")
assert "SKŁADY" in texts(nodes) and "SPLOT" in texts(nodes)
tap(find(nodes,"Jak czytać typ"),"Jak czytać typ")
nodes = capture("guide")
assert any("Typ wskazuje" in t for t in texts(nodes))
tap(nodes,"Mecze")
nodes = capture("home-return")
board(nodes)
tap(nodes,"Karty i ranking")
nodes = capture("cards-360")
card_screen(nodes)
tap(nodes, "Strefa")
nodes = capture("zone")
assert "MECZ TYGODNIA" in texts(nodes)
tap(nodes, "Zobacz analizę")
nodes = capture("analysis")
assert "Analiza" in texts(nodes)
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
board(nodes)
tap(nodes, "Strefa kolejki")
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
board(nodes)
tap(nodes, "Karty i ranking")
nodes = capture("back-cards")
card_screen(nodes)
tap(nodes, "Ranking")
nodes = capture("ranking")
tap(nodes, "Karty")
nodes = capture("schedule")
adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
time.sleep(.4)
tap(nodes, next(t for t in texts(nodes) if t.startswith("✓ TYP")))
details = capture("details", "Wróć do meczów")
assert any(n.get("content-desc") == "Wróć do meczów" for n in details)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
for w, h in [(640, 1420), (822, 1826)]:
    adb("shell", "wm", "size", f"{w}x{h}")
    time.sleep(2)
    nodes = capture(f"cards-{w//2}")
    card_screen(nodes)
    tap(nodes, "Mecze")
    nodes = capture(f"agenda-{w//2}")
    tap(nodes, board(nodes))
    nodes = capture(f"hero-{w//2}")
    tap(nodes, "Otwórz terminarz")
    nodes = capture(f"agenda-return-{w//2}")
    tap(nodes, "Karty i ranking")
# Recover from airplane mode without pressing refresh. The runner may need
# several seconds to return a working default route to the emulator.
adb("shell", "am", "force-stop", APP)
launch()
nodes = capture("no-network")
board(nodes)
assert any("offline" in t.lower() for t in texts(nodes))
adb("shell", "cmd", "connectivity", "airplane-mode", "disable")
for attempt in range(7):
    time.sleep(6)
    nodes = capture("online")
    if not any(t in " ".join(texts(nodes)).lower() for t in ("offline","z pamięci","odświeżanie")):
        break
board(nodes)
tap(nodes, "Karty i ranking")
nodes = capture("online-cards")
card_screen(nodes)
assert not any("offline" in t.lower() for t in texts(nodes)), texts(nodes)[:9]
tap(nodes, "Mecze")
nodes = capture("online-agenda")
tap(nodes,board(nodes))
nodes = capture("online-home")
tap(nodes, "ANALIZA MECZU")
capture("online-match")
