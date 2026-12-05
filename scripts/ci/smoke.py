#!/usr/bin/env python3
"""Emulator smoke test for a Choicky APK.

    smoke.py <apk> <package> <out-dir>

Acts like a first-time user: installs the APK, grants the permissions a
person would grant in Settings, walks through onboarding by tapping on-screen
text, and marks the system Settings app as a Hollow app. It then checks that:

  1. the Guardian foreground service is running,
  2. opening Settings brings up the Gate on top of it, and again on a
     second visit,
  3. turning back at the Gate returns to the home screen,
  4. after a force-stop, the saved state loads (no onboarding again),
  5. nothing crashed along the way.

Screenshots and logcat go to <out-dir>. Exits non-zero on any failure.
"""
from __future__ import annotations

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

APK, PKG, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
OUT.mkdir(parents=True, exist_ok=True)
MAIN = f"{PKG}/com.choicky.app.MainActivity"


def log(msg: str) -> None:
    print(f"[smoke {PKG}] {msg}", flush=True)


def adb(*args: str, check: bool = True) -> str:
    r = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=180)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed ({r.returncode}): {r.stdout}{r.stderr}")
    return r.stdout


def sh(cmd: str, check: bool = True) -> str:
    return adb("shell", cmd, check=check)


def shot(name: str) -> None:
    path = OUT / f"{name}.png"
    with open(path, "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)
    emit_to_log(name, path)


def emit_to_log(name: str, path: Path) -> None:
    """Prints a small JPEG of the screenshot as base64, so it can be read from the job log."""
    try:
        import base64
        import io

        from PIL import Image

        img = Image.open(path).convert("RGB")
        img.thumbnail((360, 800))
        buf = io.BytesIO()
        img.save(buf, "JPEG", quality=72)
        data = base64.b64encode(buf.getvalue()).decode()
        print(f"@@SHOT {PKG} {name}")
        for i in range(0, len(data), 4000):
            print(data[i:i + 4000])
        print("@@END", flush=True)
    except Exception as e:  # noqa: BLE001 - screenshots in the log are best-effort
        print(f"(no log screenshot for {name}: {e})")


def print_texts(root: ET.Element | None = None) -> None:
    """Dumps every visible text node, to make a failed lookup debuggable from the log."""
    try:
        root = root if root is not None else dump()
    except RuntimeError as e:
        print(f"(no UI dump: {e})")
        return
    print("---- on-screen text ----")
    for n in root.iter("node"):
        label = (n.get("text") or n.get("content-desc") or "").strip()
        if label:
            print(f"  {n.get('class', '').split('.')[-1]:<14} {n.get('bounds')}  {label!r}")
    print("------------------------", flush=True)


def dump() -> ET.Element:
    last = ""
    for _ in range(6):
        last = sh("uiautomator dump /sdcard/ui.xml", check=False)
        xml = sh("cat /sdcard/ui.xml", check=False)
        if "<hierarchy" in xml:
            try:
                return ET.fromstring(xml[xml.index("<hierarchy"):])
            except ET.ParseError:
                pass
        time.sleep(1.5)
    raise RuntimeError(f"uiautomator dump failed: {last}")


def find(pattern: str, root: ET.Element | None = None) -> list[ET.Element]:
    rx = re.compile(pattern, re.IGNORECASE)
    root = root if root is not None else dump()
    hits = []
    for n in root.iter("node"):
        if n.get("class", "").endswith("EditText"):
            continue
        for attr in ("text", "content-desc"):
            value = (n.get(attr) or "").strip()
            # Compose merges a clickable's child texts, e.g. "Settings, 3m today".
            parts = [value] + [p.strip() for p in re.split(r",\s*|\n", value)]
            if any(rx.fullmatch(p) for p in parts if p):
                hits.append(n)
                break
    return hits


def center(n: ET.Element) -> tuple[int, int]:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds", "")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def tap(n: ET.Element, settle: float = 1.2) -> None:
    x, y = center(n)
    sh(f"input tap {x} {y}")
    time.sleep(settle)


ANR_WAITS = 0


def handle_anr_dialog(root: ET.Element) -> bool:
    """
    The CI emulator renders on a software GPU (SwiftShader), where compiling the
    blur shaders for a first frame can miss Android's 5 s input deadline and raise
    "isn't responding" even though the app then draws normally. Tap "Wait" and go
    on. A real hang still fails: the app never answers, so the next step times out,
    and more than 6 dialogs in one run fail outright.
    """
    global ANR_WAITS
    if not find(r".*isn.t responding", root):
        return False
    waits = find(r"Wait", root)
    if not waits:
        return False
    ANR_WAITS += 1
    log(f"ANR dialog #{ANR_WAITS} on the software-rendered emulator; tapping Wait")
    if ANR_WAITS > 6:
        raise RuntimeError("the app raised more than 6 ANR dialogs")
    tap(waits[-1], settle=2.0)
    return True


def tap_text(pattern: str, timeout: float = 25) -> None:
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump()
        if handle_anr_dialog(root):
            deadline += 5
            continue
        hits = find(pattern, root)
        if hits:
            log(f"tap '{pattern}'")
            tap(hits[-1])
            return
        time.sleep(1)
    safe = re.sub(r"\W+", "_", pattern)
    shot(f"missing_{safe}")
    print_texts()
    raise RuntimeError(f"on-screen text not found: {pattern}")


def top_activity() -> str:
    out = sh("dumpsys activity activities", check=False)
    m = re.search(r"topResumedActivity=ActivityRecord\{\S+ u\d+ (\S+)", out) or re.search(
        r"mResumedActivity: ActivityRecord\{\S+ u\d+ (\S+)", out
    )
    return m.group(1) if m else ""


def wait_for(cond, what: str, timeout: float = 20) -> None:
    deadline = time.time() + timeout
    while time.time() < deadline:
        if cond():
            return
        time.sleep(0.5)
    raise RuntimeError(f"timed out waiting for {what} (top activity: {top_activity()})")


def ime_shown() -> bool:
    return "mInputShown=true" in sh("dumpsys input_method", check=False)


def dismiss_overlays(limit: int = 25) -> None:
    """Taps through story scenes / celebrations that sit on top after onboarding."""
    for _ in range(limit):
        root = dump()
        if handle_anr_dialog(root):
            continue
        hits = find(r"Tap to continue", root)  # story scenes and big celebrations
        if not hits:
            return
        tap(hits[-1], settle=1.0)


def crashed() -> str:
    crash = adb("logcat", "-d", "-b", "crash", check=False)
    return crash if PKG in crash else ""


def anr_report() -> None:
    """On an ANR, print the system's summary and, where adb can become root, the main and render thread stacks."""
    lines = adb("logcat", "-d", check=False).splitlines()
    for i, line in enumerate(lines):
        if "ANR in" in line and PKG in line:
            print("---- ANR summary ----", *lines[i:i + 45], sep="\n", flush=True)
            break
    else:
        return
    if "cannot run as root" in adb("root", check=False):
        return
    time.sleep(3)
    adb("wait-for-device", check=False)
    files = sh("ls -t /data/anr", check=False).split()
    if not files:
        return
    trace = sh(f"cat /data/anr/{files[0]}", check=False)
    for thread in ('"main"', '"RenderThread"'):
        start = trace.find(thread)
        if start >= 0:
            end = trace.find("\n\n", start)
            print(f"---- {thread} stack ----", trace[start:end if end > 0 else start + 4000][:6000], sep="\n", flush=True)


def run() -> None:
    log(f"installing {APK}")
    adb("uninstall", PKG, check=False)
    adb("install", "-r", "-g", APK)
    sh(f"appops set {PKG} GET_USAGE_STATS allow")
    sh(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow")
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)
    adb("logcat", "-c", check=False)
    adb("logcat", "-b", "crash", "-c", check=False)

    log("launching")
    sh(f"am start -W -n {MAIN}")
    time.sleep(3)
    shot("01_onboarding")

    # Onboarding: intro -> name/stats -> permissions -> Hollow apps -> budget -> begin
    tap_text(r"Get Started")
    shot("02_name")
    tap_text(r"Continue")
    shot("03_permissions")
    tap_text(r"Continue")  # label is "Continue" only when both key permissions are granted

    log("choosing Settings as the Hollow app")
    fields = []
    deadline = time.time() + 25
    while not fields and time.time() < deadline:
        root = dump()
        if handle_anr_dialog(root):
            continue
        fields = [n for n in root.iter("node") if n.get("class", "").endswith("EditText")]
        if not fields:
            time.sleep(1)
    if not fields:
        shot("missing_search")
        print_texts()
        raise RuntimeError("app picker search field not found")
    tap(fields[0])
    sh("input text Sett")
    time.sleep(1.5)
    if ime_shown():
        sh("input keyevent 4")  # hide the keyboard only
        time.sleep(1)
    tap_text(r"Settings")
    shot("04_app_picker")
    # Suggested time-sink apps that are installed (YouTube on this image) start ticked, so the count varies.
    tap_text(r"Guard \d+ apps?")
    shot("05_budget")
    tap_text(r"Continue")
    tap_text(r"Begin")
    time.sleep(2)
    shot("06_after_onboarding")
    dismiss_overlays()
    shot("07_home")

    log("checking the Guardian service")
    wait_for(lambda: "GuardianService" in sh(f"dumpsys activity services {PKG}", check=False), "GuardianService")

    for visit in (1, 2):
        log(f"opening Settings (visit {visit})")
        sh("am start -a android.settings.SETTINGS")
        wait_for(lambda: "GateActivity" in top_activity(), f"the Gate on visit {visit}", timeout=15)
        time.sleep(2)
        shot(f"08_gate_visit{visit}")
        log("turning back at the Gate")
        sh("input keyevent 4")
        wait_for(lambda: "GateActivity" not in top_activity() and "settings" not in top_activity().lower(),
                 "leaving the Gate")
        time.sleep(3)  # the Guardian re-gates the same app only after a short debounce

    log("restarting to check the saved state loads")
    sh(f"am force-stop {PKG}")
    sh(f"am start -W -n {MAIN}")
    time.sleep(4)
    dismiss_overlays()
    if find(r"Get Started"):
        shot("fail_relaunch")
        raise RuntimeError("onboarding shown again after restart: state did not persist")
    shot("09_relaunch_home")

    for i, tab in enumerate(["Focus", "Quests", "Paths", "Insights"], start=10):
        try:
            tap_text(tab, timeout=6)
            time.sleep(1)
            shot(f"{i}_{tab.lower()}")
        except RuntimeError as e:  # screenshots of tabs are nice-to-have
            log(f"tab screenshot skipped: {e}")

    log("checking the home-screen widget is registered and renders")
    wait_for(lambda: "widget.RingsWidget" in sh("dumpsys appwidget", check=False), "RingsWidget provider")
    # Run the widget's draw path once. The receiver isn't exported, so only root may
    # poke it; an unbound id is skipped by the system after our code has built the views.
    if "cannot run as root" in adb("root", check=False):
        log("widget draw skipped: adb cannot become root on this image")
    else:
        time.sleep(3)
        adb("wait-for-device", check=False)
        out = sh(f"am broadcast -a android.appwidget.action.APPWIDGET_UPDATE -n {PKG}/com.choicky.app.widget.RingsWidget "
                 "--eia appWidgetIds 4242", check=False)
        log(f"widget update broadcast: {out.strip().splitlines()[-1] if out.strip() else 'no output'}")
        time.sleep(2)

    trace = crashed()
    if trace:
        raise RuntimeError(f"app crashed:\n{trace}")
    log(f"PASS ({ANR_WAITS} first-frame ANR dialog(s) waited out)" if ANR_WAITS else "PASS")


if __name__ == "__main__":
    ok = True
    try:
        run()
    except Exception as e:  # noqa: BLE001 - report every failure the same way
        ok = False
        print(f"SMOKE FAIL [{PKG}]: {e}", flush=True)
        shot("zz_failure")
        anr_report()
    finally:
        (OUT / "logcat.txt").write_text(adb("logcat", "-d", check=False))
        trace = crashed()
        if trace:
            ok = False
            print(trace, flush=True)
    sys.exit(0 if ok else 1)
