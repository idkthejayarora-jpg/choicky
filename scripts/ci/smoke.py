#!/usr/bin/env python3
"""Emulator smoke test for a Choicky APK.

    smoke.py <apk> <package> <out-dir>

Acts like a first-time user, without needing a real server:

  1. the welcome screen appears;
  2. with no server built in, the app accepts a server address (one where
     nothing listens) and moves on to "Get started";
  3. the phone step appears, and sending a code reports the unreachable
     server instead of hanging or crashing;
  4. after a force-stop, the saved server address loads;
  5. debug build only: with the nudge on and a 1-minute limit, a minute of
     YouTube makes the background check post the screen-time notification;
  6. nothing crashed along the way.

If the build has a server address baked in, step 3 stops before sending a
code, so the test never texts anyone. Screenshots and logcat go to
<out-dir>. Exits non-zero on any failure.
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
FOREIGN_ANRS = 0


def anr_summaries(limit: int = 3) -> None:
    """Prints the system's "ANR in" summaries from logcat, for any app."""
    lines = adb("logcat", "-d", check=False).splitlines()
    shown = 0
    for i, line in enumerate(lines):
        if "ANR in" in line:
            print("---- ANR summary ----", *lines[i:i + 12], sep="\n", flush=True)
            shown += 1
            if shown >= limit:
                return
    if not shown:
        print("(no 'ANR in' lines in logcat)", flush=True)


def handle_anr_dialog(root: ET.Element) -> bool:
    """
    The CI emulator renders on a software GPU (SwiftShader), where compiling the
    blur shaders for a first frame can miss Android's 5 s input deadline and raise
    "Choicky isn't responding" even though the app then draws normally. Tap "Wait"
    and go on. A real hang still fails: the app never answers, so the next step
    times out, and more than 6 dialogs in one run fail outright.

    On a freshly cold-booted emulator other apps (seen: Pixel Launcher) can stop
    responding too. Their dialogs say nothing about Choicky, so they are logged
    with the system's reason, closed, and not counted against the app; more than
    10 means the emulator is too loaded to test on, and that fails as well.
    """
    global ANR_WAITS, FOREIGN_ANRS
    titles = find(r".*isn.t responding", root)
    if not titles:
        return False
    title = (titles[0].get("text") or titles[0].get("content-desc") or "").strip()
    if not title.lower().startswith("choicky"):
        close = find(r"Close app", root)
        if not close:
            return False
        FOREIGN_ANRS += 1
        log(f"another app's ANR dialog #{FOREIGN_ANRS}: '{title}'; closing it")
        if FOREIGN_ANRS == 1:
            anr_summaries()
        if FOREIGN_ANRS > 10:
            raise RuntimeError("other apps raised more than 10 ANR dialogs; the emulator is too loaded to test on")
        tap(close[-1], settle=2.0)
        return True
    waits = find(r"Wait", root)
    if not waits:
        return False
    ANR_WAITS += 1
    log(f"Choicky ANR dialog #{ANR_WAITS} on the software-rendered emulator; tapping Wait")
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


def wait_text(pattern: str, timeout: float = 25) -> ET.Element:
    """Waits for text on screen and returns its node."""
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump()
        if handle_anr_dialog(root):
            deadline += 5
            continue
        hits = find(pattern, root)
        if hits:
            return hits[-1]
        time.sleep(0.5)
    safe = re.sub(r"\W+", "_", pattern)
    shot(f"missing_{safe}")
    print_texts()
    raise RuntimeError(f"on-screen text not found: {pattern}")


def type_into_field(text: str) -> None:
    """
    Types into the first text field on screen, checks the text landed (a dialog
    that pops up mid-typing can swallow it), then hides the keyboard.
    """
    deadline = time.time() + 40
    while time.time() < deadline:
        root = dump()
        if handle_anr_dialog(root):
            continue
        fields = [n for n in root.iter("node") if n.get("class", "").endswith("EditText")]
        if not fields:
            time.sleep(1)
            continue
        tap(fields[0])
        sh("input keyevent KEYCODE_MOVE_END")
        sh("input keyevent " + " ".join(["KEYCODE_DEL"] * 40))
        sh(f"input text '{text}'")
        time.sleep(1.5)
        root = dump()
        if handle_anr_dialog(root):
            continue
        typed = [n.get("text") or "" for n in root.iter("node") if n.get("class", "").endswith("EditText")]
        if not any(text in t for t in typed):
            log(f"the field shows {typed!r}, not '{text}'; typing again")
            continue
        if ime_shown():
            sh("input keyevent 4")  # hide the keyboard only
            time.sleep(1)
        return
    shot("missing_field")
    print_texts()
    raise RuntimeError(f"could not type '{text}' into a text field")


def launch() -> None:
    sh(f"am start -W -n {MAIN}")
    time.sleep(3)


def nudge_check() -> None:
    """
    Debug build only (run-as needs a debuggable app). Turns the nudge on with a
    1-minute limit, uses YouTube for a little over a minute, runs the background
    check and looks for the notification.
    """
    yt = "com.google.android.youtube"
    if f"package:{yt}" not in sh("pm list packages", check=False).split():
        log("nudge check skipped: YouTube isn't installed on this image")
        return
    log("nudge: turning it on with a 1-minute limit")
    sh(f"am force-stop {PKG}")
    prefs = (
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
        '    <boolean name="enabled" value="true" />\n    <int name="limit" value="1" />\n</map>\n'
    )
    subprocess.run(
        ["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs && cat > shared_prefs/nudge.xml'"],
        input=prefs, text=True, check=True, timeout=60,
    )
    log("nudge: a minute of YouTube")
    # YouTube asks for notifications on first launch, and its foreground time
    # only counts while its own activity is on top, not the system prompt.
    sh(f"pm grant {yt} android.permission.POST_NOTIFICATIONS", check=False)
    sh(f"monkey -p {yt} -c android.intent.category.LAUNCHER 1", check=False)
    time.sleep(10)
    for _ in range(3):
        if "permissioncontroller" not in top_activity():
            break
        log("nudge: declining a permission prompt over YouTube")
        sh("input keyevent 4")
        time.sleep(3)
    if yt not in top_activity():
        log(f"nudge check skipped: YouTube didn't come to the front (top: {top_activity()})")
        sh("input keyevent 3")
        return
    time.sleep(72)
    shot("06_youtube")
    sh("input keyevent 3")  # home
    time.sleep(2)
    # The receiver isn't exported, so only root may send it the alarm's broadcast.
    if "cannot run as root" in adb("root", check=False):
        log("nudge check skipped: adb cannot become root on this image")
        return
    time.sleep(3)
    adb("wait-for-device", check=False)
    out = sh(f"am broadcast -f 0x20 -a com.choicky.app.action.NUDGE_CHECK -n {PKG}/com.choicky.app.service.NudgeReceiver", check=False)
    log(f"check broadcast: {out.strip().splitlines()[-1] if out.strip() else 'no output'}")

    def posted() -> bool:
        return "on social media today" in sh("dumpsys notification --noredact", check=False)

    try:
        wait_for(posted, "the screen-time notification", timeout=25)
    except RuntimeError:
        dump_lines = [l for l in sh("dumpsys notification --noredact", check=False).splitlines() if PKG in l]
        print("---- our notification records ----", *dump_lines[:20], sep="\n", flush=True)
        nudge_log = [l for l in adb("logcat", "-d", check=False).splitlines() if "ChoickyNudge" in l or "NudgeReceiver" in l]
        print("---- the check's log ----", *(nudge_log[-20:] or ["(nothing logged: the receiver never ran)"]), sep="\n", flush=True)
        events = sh(f"dumpsys usagestats | grep -E 'type=(ACTIVITY_RESUMED|ACTIVITY_PAUSED|ACTIVITY_STOPPED)' | grep {yt} | tail -n 12", check=False)
        print("---- YouTube's last activity events ----", events, sep="\n", flush=True)
        raise
    sh("cmd statusbar expand-notifications", check=False)
    time.sleep(2)
    shot("07_nudge")
    sh("cmd statusbar collapse", check=False)
    log("nudge notification posted")
    for l in [l for l in adb("logcat", "-d", check=False).splitlines() if "ChoickyNudge" in l][-3:]:
        log(f"  {l.split('ChoickyNudge', 1)[-1].lstrip(': ').strip()}")


def run() -> None:
    log(f"installing {APK}")
    adb("uninstall", PKG, check=False)
    adb("install", "-r", "-g", APK)
    sh(f"appops set {PKG} GET_USAGE_STATS allow")
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)
    adb("logcat", "-c", check=False)
    adb("logcat", "-b", "crash", "-c", check=False)

    log("launching")
    launch()
    first = wait_text(r"Get started|Connect to a server")
    shot("01_welcome")
    baked = (first.get("text") or first.get("content-desc") or "").lower().startswith("get started")

    if not baked:
        log("no server built in: pointing the app at an address where nothing listens")
        type_into_field("https://10.0.2.2:9")
        tap_text(r"Connect")
        wait_text(r"Get started")
        shot("02_server_set")

    tap_text(r"Get started")
    wait_text(r"Your number")
    shot("03_phone")
    if baked:
        log("server built in: stopping before sending a code, so nobody gets a text")
    else:
        type_into_field("9876543210")
        tap_text(r"Send code")
        wait_text(r"Can.t reach Choicky.*", timeout=40)
        shot("04_unreachable")
    sh("input keyevent 4")  # back to the welcome
    wait_text(r"Get started")

    log("restarting to check the saved server address loads")
    sh(f"am force-stop {PKG}")
    launch()
    wait_text(r"Get started")  # without the saved address this would ask for a server again
    shot("05_relaunch")

    if PKG.endswith(".debug"):
        nudge_check()

    trace = crashed()
    if trace:
        raise RuntimeError(f"app crashed:\n{trace}")
    notes = []
    if ANR_WAITS:
        notes.append(f"{ANR_WAITS} first-frame ANR dialog(s) waited out")
    if FOREIGN_ANRS:
        notes.append(f"{FOREIGN_ANRS} other-app ANR dialog(s) closed")
    log(f"PASS ({'; '.join(notes)})" if notes else "PASS")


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
