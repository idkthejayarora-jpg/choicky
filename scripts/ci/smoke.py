#!/usr/bin/env python3
"""Emulator smoke test for a Choicky APK.

    smoke.py <apk> <package> <out-dir>

Smoke build (the release, optimised the same way, that takes a test server's
address), with SMOKE_SERVER set (the CI job runs the real server and Postgres on
the host; the emulator reaches it as 10.0.2.2), acts out the whole first day of a
new user:

  1. pointed at an address where nothing listens, signing up says it can't
     reach Choicky instead of hanging or crashing;
  2. pointed at the real server, creates an account with email and password;
  3. signs up in six steps (name, birthday, gender, Mumbai, the area she's
     around, and five hobbies) and lands on Plans, where a hobby
     three people here share could happen, and says "I'm in"; Discover
     asks to be set up, which takes who to meet, looking for,
     religion, four photos through the system photo picker (falling back
     to the API if the picker can't be driven on this image) and three
     prompts, after which the deck shows;
  4. another person, made through the API, likes them first; their card
     comes up in Discover, a drag to the right matches, and the match
     screen appears;
  5. "Send a message" opens the chat; a message goes out, the other
     person sees it through the API, and their reply shows up in the app;
     she then asks him to a plan from the chat, and he joins from its card;
  6. the Plans and Profile tabs open; hosting a plan, she sets the clock by tapping an hour and
     by turning it; on the city's map she finds an area by name
     and posts one of its ideas as it stands; Chores introduces itself once, she asks to come
     to one and is let in, which shows the place; then puts one up and lets someone in; she says which train she takes, and sees two others on it;
  7. a plan shared as a link: its page leaves the venue out, the link opens
     it in the app, and joining shows the venue, Directions, and sets two
     reminders; the people on it talk in its group chat; with the app in the background, a message from the match
     becomes a notification; after a force-stop the app comes back signed in;
  8. nothing crashed along the way.

Debug build: the welcome screen, then with the nudge on and a 1-minute limit, a
minute of YouTube makes the background check post the screen-time notification.

Release build: the welcome screen appears (saying the build has no server,
if none is baked in), survives a restart, and nothing crashes. A release
build never talks to a server here, so the test never creates real accounts.

Screenshots and logcat go to <out-dir>. Exits non-zero on any failure.
"""
from __future__ import annotations

import io
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

APK, PKG, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
OUT.mkdir(parents=True, exist_ok=True)
MAIN = f"{PKG}/com.choicky.app.MainActivity"


def log(msg: str) -> None:
    print(f"[smoke {PKG}] {msg}", flush=True)


def adb(*args: str, check: bool = True) -> str:
    # The system log holds whatever any app wrote to it, and that isn't always valid text.
    r = subprocess.run(["adb", *args], capture_output=True, encoding="utf-8", errors="replace", timeout=180)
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


def tap_text(pattern: str, timeout: float = 25, settle: float = 1.2) -> None:
    deadline = time.time() + timeout
    while time.time() < deadline:
        root = dump()
        if handle_anr_dialog(root):
            deadline += 5
            continue
        hits = find(pattern, root)
        if hits:
            log(f"tap '{pattern}'")
            tap(hits[-1], settle=settle)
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


def emulator_gone() -> bool:
    """Whether the emulator itself has died, which is a different fault from the app crashing in it."""
    try:
        return subprocess.run(["adb", "get-state"], capture_output=True, text=True, timeout=20).stdout.strip() != "device"
    except subprocess.TimeoutExpired:
        return True


def host_report() -> None:
    """The machine's own account of a dead emulator: a crash or running out of memory shows here."""
    print("---- the emulator died; the machine says ----")
    for cmd in ("free -m", "pgrep -a qemu", "sudo dmesg | grep -i -E 'qemu|emulator|segfault|oom|killed' | tail -n 15"):
        r = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=30)
        print(f"$ {cmd}\n{(r.stdout + r.stderr).strip() or '(nothing)'}", flush=True)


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


def scroll_to(pattern: str, swipes: int = 14) -> None:
    """
    Scrolls down until the text is clear of the bottom edge. Compose lists a node as soon as a
    sliver of it is laid out, which can be under the gesture bar, where a tap goes to Android.
    """
    height = int(re.findall(r"\d+x(\d+)", sh("wm size"))[-1])
    last = None
    for _ in range(swipes):
        hits = find(pattern)
        if hits:
            bottom = int(re.findall(r"\d+", hits[-1].get("bounds", ""))[3])
            # Clear of the gesture bar, or at the end of the page, where it won't come any higher.
            if bottom < height - 48 or bottom == last:
                return
            last = bottom
        sh(f"input swipe 360 {height * 3 // 4} 360 {height // 3} 250")
        time.sleep(0.8)
    shot("missing_scroll")
    print_texts()
    raise RuntimeError(f"scrolled to the end without reaching: {pattern}")


def adb_text(text: str) -> str:
    """`input text` takes %s for a space; keep typed text to letters, digits, spaces, @ . and -."""
    assert re.fullmatch(r"[A-Za-z0-9 @.\-]+", text), text
    return text.replace(" ", "%s")


def fields(root: ET.Element) -> list[ET.Element]:
    return [n for n in root.iter("node") if n.get("class", "").endswith("EditText")]


def type_into(text: str, index: int = 0, secret: bool = False) -> None:
    """
    Types into the index-th text field on screen and checks the text landed (a
    dialog that pops up mid-typing can swallow it), then hides the keyboard.
    A secret field shows dots, so it is only checked for length.
    """
    deadline = time.time() + 40
    while time.time() < deadline:
        root = dump()
        if handle_anr_dialog(root):
            continue
        fs = fields(root)
        if len(fs) <= index:
            time.sleep(1)
            continue
        tap(fs[index])
        sh("input keyevent KEYCODE_MOVE_END")
        sh("input keyevent " + " ".join(["KEYCODE_DEL"] * 40))
        sh(f"input text '{adb_text(text)}'")
        time.sleep(1.5)
        root = dump()
        if handle_anr_dialog(root):
            continue
        fs = fields(root)
        typed = (fs[index].get("text") or "") if len(fs) > index else ""
        if (len(typed) != len(text)) if secret else (text not in typed):
            log(f"field {index} shows {typed!r}, not {'a secret' if secret else repr(text)}; typing again")
            continue
        if ime_shown():
            sh("input keyevent 4")  # hide the keyboard only
            time.sleep(1)
        return
    shot("missing_field")
    print_texts()
    raise RuntimeError(f"could not type into text field {index}")


def gone(pattern: str, timeout: float = 20) -> None:
    deadline = time.time() + timeout
    while time.time() < deadline:
        if not find(pattern):
            return
        time.sleep(0.7)
    raise RuntimeError(f"still on screen after {timeout}s: {pattern}")


def launch(server: str | None = None) -> None:
    extra = f" --es server {server}" if server else ""
    sh(f"am start -W -n {MAIN}{extra}")
    time.sleep(3)


# ---------------------------------------------------------------- server side

SERVER = os.environ.get("SMOKE_SERVER", "").rstrip("/")
APP_SERVER = os.environ.get("SMOKE_APP_SERVER", "http://10.0.2.2:8080")
STAMP = str(int(time.time()))
ME = {"name": "Sami", "email": f"sami.{STAMP}@example.com", "password": "kilnfire2026"}
HER = {"name": "Riya", "email": f"riya.{STAMP}@example.com", "password": "glazeday2026"}


def api(method: str, path: str, token: str | None = None, body=None, jpeg: bytes | None = None):
    data, headers = None, {}
    if body is not None:
        data, headers["Content-Type"] = json.dumps(body).encode(), "application/json"
    if jpeg is not None:
        data, headers["Content-Type"] = jpeg, "image/jpeg"
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(SERVER + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw = r.read()
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"{method} {path} -> {e.code}: {e.read().decode(errors='replace')}") from None
    return json.loads(raw) if raw else None


def jpeg(seed: int) -> bytes:
    """A plain 900x1200 photo-sized image, a different colour per seed."""
    from PIL import Image, ImageDraw

    img = Image.new("RGB", (900, 1200), ((60 + seed * 47) % 256, (110 + seed * 29) % 256, (170 + seed * 61) % 256))
    d = ImageDraw.Draw(img)
    d.ellipse((300, 300, 600, 600), fill=(240, 220, 200))
    d.rectangle((220, 700, 680, 1200), fill=(240, 220, 200))
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=85)
    return buf.getvalue()


def make_partner() -> str:
    """Riya: a complete profile in Mumbai who wants to meet men. Returns her token."""
    token = api("POST", "/api/auth/signup", body={"email": HER["email"], "password": HER["password"]})["token"]
    for i in range(4):
        api("POST", "/api/me/photos", token, jpeg=jpeg(10 + i))
    me = api("PUT", "/api/me/profile", token, body={
        "name": HER["name"], "birthDate": "1997-06-02", "gender": "WOMAN", "lookingFor": "RELATIONSHIP",
        "city": "mumbai", "haunts": ["dadar"], "hobbies": ["chess", "books", "running", "pottery", "cooking"],
        "answers": [
            {"prompt": "host", "text": "Sunday chess at Shivaji Park, then dosa."},
            {"prompt": "swap", "text": "I will teach you to throw a bowl if you teach me openings."},
            {"prompt": "offline", "text": "A slow 5k on Carter Road before the city wakes up."},
        ],
    })
    api("PUT", "/api/me/filters", token, body={**me["filters"], "genders": ["MAN"]})
    return token


def make_third() -> str:
    """Kabir: a short profile, for Plans. With him, three people in Mumbai share chess, books and running."""
    token = api("POST", "/api/auth/signup", body={"email": f"kabir.{STAMP}@example.com", "password": "gambit2026dadar"})["token"]
    api("PUT", "/api/me/profile", token, body={
        "name": "Kabir", "birthDate": "1996-01-15", "gender": "MAN", "city": "mumbai",
        "hobbies": ["chess", "books", "running"], "answers": [],
    })
    api("PUT", "/api/sparks/chess", token, body={"on": True})
    return token


def app_token() -> str:
    """A session of the app's own account, for what the test does on its behalf."""
    return api("POST", "/api/auth/signin", body={"email": ME["email"], "password": ME["password"]})["token"]


# ---------------------------------------------------------------- app flow

def on_clock(degrees: float, radius: float) -> tuple[int, int]:
    """A point on the clock that's on screen, in the units it's drawn in: 300 across, hours at 122, minutes at 79."""
    from math import cos, radians, sin

    n = find(r"Time")[-1]
    x1, _, x2, _ = map(int, re.findall(r"\d+", n.get("bounds", "")))
    x, y = center(n)
    u = (x2 - x1) / 300
    return round(x + sin(radians(degrees)) * radius * u), round(y - cos(radians(degrees)) * radius * u)


def tap_clock(degrees: float) -> None:
    x, y = on_clock(degrees, 122)
    sh(f"input tap {x} {y}")
    time.sleep(1.2)


def turn_clock(start: float, end: float, radius: float = 122) -> None:
    (x1, y1), (x2, y2) = on_clock(start, radius), on_clock(end, radius)
    sh(f"input swipe {x1} {y1} {x2} {y2} 900")
    time.sleep(1.2)


def next_step(title: str) -> None:
    tap_text(r"Continue")
    wait_text(title)


def signup_profile() -> None:
    """Sign-up's six steps (name, birthday, gender, city, areas, hobbies), ending on Plans."""
    wait_text(r"What.s your first name\?")
    shot("03_name")
    type_into(ME["name"])
    next_step(r"When.s your birthday\?")
    type_into("14", 0)
    type_into("03", 1)
    type_into("1997", 2)
    wait_text(r"You.re \d+\.")
    next_step(r"Which best describes you\?")
    tap_text(r"Man")
    next_step(r"Which city\?")
    tap_text(r"Mumbai")
    shot("04_city")
    next_step(r"Where are you usually around\?")
    type_into("juhu")
    tap_text(r"Juhu")
    shot("04b_areas")
    next_step(r"What do you love doing\?")
    # Hobbies come in six kinds, one kind on screen at a time: tap the kind, then its hobbies.
    for kind, names in (("Mind", ("Chess", "Coding")), ("Learning", ("Books",)), ("Active", ("Running", "Bouldering"))):
        tap_text(kind, timeout=10)
        for h in names:
            tap_text(h, timeout=10)
    wait_text(r"5 picked")
    shot("05_hobbies")
    tap_text(r"Finish")
    # In the app straight away, on Plans: nothing is open yet, but Kabir is in for chess.
    wait_text(r"Open the map", timeout=40)
    shot("06a_plans_city")
    scroll_to(r"1 in\. 2 more make a group\.")
    shot("06_plans_first")
    tap(find(r"I.m in")[0])  # the first card: the one Kabir is in for
    wait_text(r"2 in\. One more makes a group\.")
    shot("06b_spark_in")
    log("spark: in for chess with Kabir")


def discover_until_photos() -> None:
    """From wherever the app opens to the photos step: who to meet, what you're looking for, religion."""
    tap_text(r"Discover")
    wait_text(r"Set up Discover", timeout=20)
    shot("06c_setup")
    tap_text(r"Set up Discover")
    wait_text(r"Who would you like to meet\?")
    tap_text(r"Women")
    next_step(r"What are you looking for\?")
    tap_text(r"A relationship")
    next_step(r"Religion")
    scroll_to(r"Prefer not to say")
    tap_text(r"Prefer not to say")
    next_step(r"Add your photos")


def pick_photos() -> bool:
    """Four photos through the system photo picker. False if the picker can't be driven here."""
    for i in range(4):
        path = OUT / f"pick{i}.jpg"
        path.write_bytes(jpeg(i))
        adb("push", str(path), f"/sdcard/Pictures/choicky_smoke_{i}.jpg")
        sh(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/choicky_smoke_{i}.jpg", check=False)
    time.sleep(3)
    tap_text(r"Add photo")
    deadline = time.time() + 25
    items: list[ET.Element] = []
    while time.time() < deadline:
        root = dump()
        items = find(r"Photo taken.*|Photo.*\d{4}.*", root)
        if len(items) >= 4:
            break
        time.sleep(1)
    if len(items) < 4:
        log(f"photo picker: found {len(items)} photos to pick; falling back to the API")
        shot("05_picker_missing")
        print_texts()
        sh("input keyevent 4")
        time.sleep(2)
        return False
    shot("05_picker")
    for n in items[:4]:
        tap(n, settle=0.8)
    try:
        tap_text(r"Add.*|Done|Select", timeout=10)
    except RuntimeError:
        log("photo picker: no button to confirm the selection; falling back to the API")
        sh("input keyevent 4")
        time.sleep(1)
        if not find(r"Add your photos"):
            sh("input keyevent 4")
        time.sleep(2)
        return False
    return True


def build_profile() -> None:
    signup_profile()
    discover_until_photos()
    if not pick_photos():
        token = app_token()
        for i in range(4):
            api("POST", "/api/me/photos", token, jpeg=jpeg(i))
        log("photos uploaded through the API; restarting so the app loads them")
        sh(f"am force-stop {PKG}")
        launch()
        wait_text(r"Could happen", timeout=40)
        discover_until_photos()
    wait_text(r"4 added", timeout=90)
    shot("07_photos")
    next_step(r"Three prompts")
    answers = [
        ("A plan I.d host this weekend", "Bouldering in Powai then breakfast"),
        ("I.ll teach you this if you teach me that", "Chess openings for pottery lessons"),
        ("My best phone-free hour looks like", "A long run on Marine Drive"),
    ]
    for prompt, answer in answers:
        tap_text(r"Choose a prompt")
        tap_text(prompt)
        type_into(answer)
        tap_text(r"Done")
        wait_text(answer)
    shot("08_prompts")
    tap_text(r"Finish")
    wait_text(r"Discover", timeout=40)
    time.sleep(1.5)
    if find(r"Set up Discover"):
        shot("missing_discover_ready")
        print_texts()
        raise RuntimeError("Discover is still asking to be set up after finishing it")
    shot("09_discover")


def match_and_chat(partner: str) -> None:
    me = api("GET", "/api/discover", partner)
    card = next((c for c in me["cards"] if c["name"] == ME["name"]), None)
    if card is None:
        raise RuntimeError(f"{HER['name']} can't see {ME['name']} in her deck: {[c['name'] for c in me['cards']]}")
    api("POST", "/api/swipes", partner, body={"to": card["id"], "like": True})
    log(f"{HER['name']} liked {ME['name']}; bringing the app back so the deck refreshes")
    sh("input keyevent 3")
    time.sleep(2)
    launch()
    name = wait_text(HER["name"], timeout=40)
    shot("10_card")
    x, y = center(name)
    w = int(re.search(r"(\d+)x\d+", sh("wm size")).group(1))
    log("dragging the card to the right")
    sh(f"input swipe {w // 2} {y - 300} {w - 20} {y - 280} 180")
    wait_text(r"It.s a match", timeout=20)
    time.sleep(1.2)  # let the faces settle for the screenshot
    shot("11_match")
    tap_text(r"Send a message")
    wait_text(rf"You matched with {HER['name']}")
    type_into("Hi Riya chess on Sunday")
    tap_text(r"Send")
    wait_text(r"Hi Riya chess on Sunday")

    matches = api("GET", "/api/matches", partner)
    if not matches:
        raise RuntimeError("the server has no match for the partner")
    mid = matches[0]["id"]
    got = [m["body"] for m in api("GET", f"/api/matches/{mid}/messages", partner)]
    if "Hi Riya chess on Sunday" not in got:
        raise RuntimeError(f"the message didn't reach the server: {got}")
    api("POST", f"/api/matches/{mid}/messages", partner, body={"body": "Sunday works. Vaishali at 10?"})
    wait_text(r"Sunday works\. Vaishali at 10\?", timeout=30)
    shot("12_thread")
    log("chat: sent and received")


def invite(partner: str) -> None:
    """From the chat: Riya asks Sami to a plan she hosts; he joins from the card and sees the venue."""
    from datetime import datetime, timedelta, timezone

    starts = (datetime.now(timezone.utc) + timedelta(days=4)).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    venue = "Boulder Box, by the front desk"
    made = api("POST", "/api/plans", partner, body={
        "hobby": "bouldering", "title": "Bouldering after work", "startsAt": starts, "area": "Powai",
        "venue": venue, "capacity": 6, "note": "",
    })
    mid = api("GET", "/api/matches", partner)[0]["id"]
    api("POST", f"/api/matches/{mid}/messages", partner, body={"body": "", "planId": made["plan"]["id"]})
    wait_text(r"Bouldering after work", timeout=30)
    shot("12b_invite")
    tap_text(r"Join")
    wait_text(r"View plan", timeout=20)
    tap_text(r"View plan")
    wait_text(venue, timeout=20)
    shot("12c_invited_plan")
    log("invite: joined a plan from the chat")
    sh("input keyevent 4")  # back to the chat
    wait_text(r"Bouldering after work", timeout=15)


def reminder_alarms() -> int:
    return sh("dumpsys alarm", check=False).count("com.choicky.app.action.PLAN_REMINDER")


def shared_plan(partner: str) -> None:
    """
    A plan shared as a link: its public page shows the plan but not the venue; the link opens
    it in the app; joining shows the venue and what to do with it, and sets its reminders.
    """
    from datetime import datetime, timedelta, timezone

    starts = (datetime.now(timezone.utc) + timedelta(days=3)).replace(microsecond=0).isoformat().replace("+00:00", "Z")
    venue = "Gate 2, by the chess tables"
    made = api("POST", "/api/plans", partner, body={
        "hobby": "chess", "title": "Sunday chess in the park", "startsAt": starts, "area": "Dadar",
        "venue": venue, "capacity": 6, "note": "",
    })
    pid = made["plan"]["id"]
    with urllib.request.urlopen(f"{SERVER}/p/{pid}", timeout=30) as r:
        page = r.read().decode()
    if "Sunday chess in the park" not in page or venue in page:
        raise RuntimeError("the shared plan page should show the plan and never its venue")
    log("shared page: shows the plan, not the venue")

    sh(f"am start -W -a android.intent.action.VIEW -d choicky://plan/{pid} {PKG}")
    wait_text(r"Sunday chess in the park", timeout=30)
    shot("16_shared_plan")
    before = reminder_alarms()
    tap_text(r"Join")
    wait_text(venue, timeout=20)
    wait_text(r"Directions")
    shot("17_plan_actions")
    deadline = time.time() + 15
    count = before
    while time.time() < deadline:
        count = reminder_alarms()
        if count >= before + 2:
            break
        time.sleep(1)
    if count < before + 2:
        raise RuntimeError(f"joining a plan three days out should set two more reminders; {before} before, {count} after")
    log(f"reminders: two more set for the plan ({count} in all)")
    group_chat(partner, pid)
    sh("input keyevent 4")  # back to Plans


def group_chat(partner: str, pid: str) -> None:
    """The plan's group chat: he writes, she reads it and answers, and her answer shows up."""
    tap_text(r"Group chat")
    wait_text(r"Only people on this plan can read this\..*|Say hello, or how to find you\.")
    type_into("I will bring a clock")
    tap_text(r"Send")
    wait_text(r"I will bring a clock")
    deadline = time.time() + 15
    got: list[str] = []
    while time.time() < deadline and "I will bring a clock" not in got:
        got = [m["body"] for m in api("GET", f"/api/plans/{pid}/chat", partner)]
        time.sleep(1)
    if "I will bring a clock" not in got:
        raise RuntimeError(f"the group chat line didn't reach the server: {got}")
    api("POST", f"/api/plans/{pid}/chat", partner, body={"body": "Look for the green umbrella"})
    wait_text(r"Look for the green umbrella", timeout=30)
    shot("18_group_chat")
    log("group chat: sent and received")
    sh("input keyevent 4")  # back to the plan


def report_sheet() -> None:
    """From the chat's profile: reporting asks what it's about before anything is sent. Backs out again."""
    tap_text(r"Profile")
    scroll_to(rf"Report or block {HER['name']}")
    tap_text(rf"Report or block {HER['name']}")
    tap_text(r"Report")
    wait_text(r"Harassment or threats")
    shot("12d_report")
    tap_text(r"Harassment or threats")
    wait_text(r"Send our conversation")
    shot("12e_report_details")
    tap_text(r"Close")
    gone(r"Send our conversation")


def alerts(partner: str) -> None:
    """With the app in the background, a message from a match turns into a notification."""
    mid = api("GET", "/api/matches", partner)[0]["id"]
    # Test builds take --ei check_updates <seconds>: one background check that long from now.
    sh(f"am start -n {MAIN} --ei check_updates 12")
    time.sleep(2)
    sh("input keyevent 3")  # home: from here the app is in the background
    time.sleep(5)  # leaves room for the emulator's clock being a little off the server's
    text = "Bring the travel chess set"
    api("POST", f"/api/matches/{mid}/messages", partner, body={"body": text})
    deadline = time.time() + 90
    while time.time() < deadline:
        if text in sh("dumpsys notification --noredact", check=False):
            log("alerts: a message sent while the app was closed arrived as a notification")
            return
        time.sleep(2)
    raise RuntimeError("a message sent while the app was in the background didn't become a notification")


def a_busy_week(partner: str) -> None:
    """Four more plans, enough for a few to be picked out. The list stays in date order below them."""
    from datetime import datetime, timedelta, timezone

    for days, hobby, title, area in (
        (1, "running", "Slow 5k and chai", "Worli"), (2, "pottery", "First bowl at the wheel", "Sion"),
        (5, "books", "Swap a book you finished", "Fort"), (9, "cooking", "Misal, from scratch", "Thane"),
    ):
        starts = (datetime.now(timezone.utc) + timedelta(days=days)).replace(microsecond=0).isoformat().replace("+00:00", "Z")
        api("POST", "/api/plans", partner, body={
            "hobby": hobby, "title": title, "startsAt": starts, "area": area, "venue": "Ask for Riya", "capacity": 6, "note": "",
        })


def tabs(partner: str) -> None:
    a_busy_week(partner)
    sh("input keyevent 4")  # back from the chat to Matches
    wait_text(r"Matches")
    tap_text(r"Plans")
    wait_text(r"For you")
    wait_text(r"One of your matches is going")
    time.sleep(1.5)
    shot("13_plans")
    sh("input swipe 360 1200 360 500 300")
    time.sleep(1)
    shot("13a_plans_week")
    sh("input swipe 360 500 360 1300 200")
    time.sleep(1)
    tap_text(r"Host a plan")
    wait_text(r"Post for tomorrow, 6:30 pm")
    # By tapping an hour, then by taking the knob and turning it.
    tap_clock(90)
    wait_text(r"Post for tomorrow, 3:00 pm")
    turn_clock(90, 210)
    wait_text(r"Post for tomorrow, 7:00 pm")
    shot("13b_host")
    log("clock: tapped to three, turned to seven")
    # Turning the phone rebuilds the screen: what's been filled in has to still be there.
    type_into("Evening chess and chai")
    title = lambda: next((n.get("text") or "" for n in fields(dump())), "")
    before = title()
    if len(before) < 8:
        raise RuntimeError(f"the title isn't in its field: {before!r}")
    sh("settings put system accelerometer_rotation 0")
    for turn in (1, 0):
        sh(f"settings put system user_rotation {turn}")
        time.sleep(4)
    wait_text(r"Post for tomorrow, 7:00 pm")
    if title() != before:
        raise RuntimeError(f"turning the phone lost the title: {before!r} became {title()!r}")
    log("hosting: the form survives turning the phone")
    sh("input keyevent 4")
    wait_text(r"Yours")
    tap_text(r"Profile")
    wait_text(r"Edit profile")
    shot("14_profile")


def atlas(partner: str) -> None:
    """The city's map: an area found by name, and one of its ideas posted as it stands."""
    tap_text(r"Plans")
    tap_text(r"Open the map")
    wait_text(r"Back to Plans")
    time.sleep(1.5)
    shot("19_map")
    # Dragged about and opened again: every one of these draws the coast afresh.
    for _ in range(3):
        for x1, y1, x2, y2 in ((500, 420, 200, 560), (200, 560, 520, 400), (360, 380, 360, 600), (360, 600, 360, 420)):
            sh(f"input swipe {x1} {y1} {x2} {y2} 350")
        wait_text(r"Back to Plans")
        sh("input keyevent 4")
        tap_text(r"Open the map")
        wait_text(r"Back to Plans")
    log("map: dragged about and reopened three times")
    type_into("prithvi")
    tap_text(r"Juhu")
    wait_text(r"Host here")
    time.sleep(1.5)
    shot("19a_area")
    scroll_to(r"Host")
    tap_text(r"Host")
    wait_text(r"Post for .*")
    shot("19b_idea")
    tap_text(r"Post for .*")
    wait_text(r"Group chat", timeout=30)
    hosted = [p for p in api("GET", "/api/plans", partner) if p.get("place") == "juhu"]
    if len(hosted) != 1 or hosted[0].get("km") is None:
        raise RuntimeError(f"the idea should be a plan in Juhu, with how far it is: {hosted}")
    log(f"map: posted {hosted[0]['title']!r}, {hosted[0]['km']} km from Riya")
    sh("input keyevent 4")
    sh("input keyevent 4")
    wait_text(r"Open the map")


def chores(partner: str, third: str) -> None:
    """Chores: the introduction, asking to come to one and being let in, then putting one up and letting someone in."""
    from datetime import datetime, timedelta, timezone

    # Tomorrow at ten, UTC: the daytime both for the emulator and for a server on Indian time, whenever this runs.
    ten = (datetime.now(timezone.utc) + timedelta(days=1)).replace(hour=10, minute=0, second=0, microsecond=0).isoformat().replace("+00:00", "Z")
    place = "Vaishali, the table by the door"
    cid = api("POST", "/api/chores", partner, body={
        "kind": "CAFE", "startsAt": ten, "minutes": 15, "area": "Bandra West", "place": "bandra", "venue": place, "note": "Waiting for the bank to open",
    })["chore"]["id"]
    tap_text(r"Chores", settle=0.8)
    shot("20_chores_intro_story")
    wait_text(r"Only a yes shows the place", timeout=30)
    time.sleep(1.5)
    shot("21_chores_intro")
    tap_text(r"See what.s up")
    wait_text(r"What are you doing anyway\?")
    wait_text(r"Café wait")
    time.sleep(1.5)
    shot("22_chores")
    tap_text(r"Waiting for the bank to open|.*Waiting for the bank to open.*")
    wait_text(r"Ask to come")
    if find(rf".*{place}.*"):
        raise RuntimeError("the place showed before she was let in")
    type_into("I am at the bank too")
    shot("23_chore")
    tap_text(r"Ask to come")
    wait_text(r"Take it back")
    me = api("GET", f"/api/chores/{cid}", partner)["requests"][0]["who"]["id"]
    api("POST", f"/api/chores/{cid}/answer", partner, body={"user": me, "yes": True})
    # Her screen finds out by itself.
    wait_text(re.escape(place), timeout=30)
    time.sleep(1.5)
    shot("24_chore_in")
    sh("input keyevent 4")
    wait_text(r"What are you doing anyway\?")

    tap_text(r"Post a chore")
    wait_text(r"Put it up for .*")
    tap_text(r"Market run")
    if find(r"Today"):  # late in the evening, tomorrow is all it offers
        tap_text(r"Tomorrow")
    # Ten on the clock; at night it isn't offered, so it's the morning. Then the quarter of an hour pulled out to a half.
    tap_clock(300)
    wait_text(r"Put it up for tomorrow, 10:00 to 10:15 am")
    turn_clock(90, 180, radius=79)
    wait_text(r"Put it up for tomorrow, 10:00 to 10:30 am")
    shot("25a_chore_clock")
    log("clock: ten to half past, tomorrow")
    scroll_to(r"Only people you say yes to see the place\.")
    type_into("shivaji park", 0)  # by another of its names
    tap_text(r"Dadar")
    type_into("The gate by the flower stalls", 0)
    shot("25_post_chore")
    tap_text(r"Put it up for .*")
    wait_text(r"Nobody.s asked yet\..*", timeout=30)
    mine = next(c for c in api("GET", "/api/chores", partner)["open"] if c["place"] == "dadar")
    api("POST", f"/api/chores/{mine['id']}/ask", partner, body={"note": "I need tomatoes anyway"})
    wait_text(r"1 asking", timeout=30)  # her screen finds out by itself
    scroll_to(r"Yes, come")
    shot("26_chore_asking")
    tap_text(r"Yes, come")
    wait_text(r"Coming", timeout=30)
    got = api("GET", f"/api/chores/{mine['id']}", partner)["chore"]
    if got["status"] != "IN" or got.get("venue") != "The gate by the flower stalls":
        raise RuntimeError(f"saying yes in the app didn't let her in: {got}")
    log("chores: asked and let in; put one up and let someone in")
    sh("input keyevent 4")
    wait_text(r"What are you doing anyway\?")
    shot("27_chores_yours")

    scroll_to(r"Same train")
    tap_text(r"Same train")
    wait_text(r"Say which train you take.*")
    tap_text(r"Train")
    tap_text(r"Western line")
    scroll_to(r"Add the 8:30 am")
    tap_text(r"Add the 8:30 am")
    wait_text(r"Just you so far", timeout=20)
    for token in (partner, third):
        api("PUT", "/api/commutes", token, body={"line": "wr", "towards": 0, "slot": 17, "on": True})
    sh("input keyevent 4")
    scroll_to(r"Same train")
    tap_text(r"Same train")
    wait_text(r"2 others take it", timeout=20)
    shot("28_same_train")
    log("trains: three on the 8:30")
    sh("input keyevent 4")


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


def full_run() -> None:
    """Smoke build against the real server."""
    # Signed out, the app makes no call until you act, so the welcome looks the
    # same either way; signing up is what has to fail cleanly.
    log("an address where nothing listens")
    launch(server="http://10.0.2.2:9")
    tap_text(r"Create account", timeout=40)
    wait_text(r"Create your account")
    type_into(ME["email"], 0)
    type_into(ME["password"], 1, secret=True)
    tap_text(r"Create account", settle=0.2)
    wait_text(r"Can.t reach Choicky.*", timeout=20)
    shot("01_unreachable")
    sh("input keyevent 4")  # back to the welcome
    wait_text(r"I have an account")

    # The way back in for someone who forgot their password. This server can't send email, and says so.
    tap_text(r"I have an account")
    wait_text(r"Welcome back")
    tap_text(r"Forgot your password\?")
    wait_text(r"Email me a code")
    shot("01b_forgot")
    sh("input keyevent 4")
    sh("input keyevent 4")
    wait_text(r"I have an account")

    partner = make_partner()
    third = make_third()
    log(f"the real server at {APP_SERVER}")
    launch(server=APP_SERVER)
    tap_text(r"Create account", timeout=40)
    wait_text(r"Create your account")
    type_into(ME["email"], 0)
    type_into(ME["password"], 1, secret=True)
    shot("02_account")
    tap_text(r"Create account")
    build_profile()
    match_and_chat(partner)
    invite(partner)
    report_sheet()
    tabs(partner)
    atlas(partner)
    chores(partner, third)
    shared_plan(partner)
    alerts(partner)

    log("restarting: the session should survive")
    sh(f"am force-stop {PKG}")
    launch()
    wait_text(r"Discover", timeout=40)
    shot("15_relaunch")


# A release build may have a server baked in (then it offers an account, or says
# it can't reach it), or none (then it says so).
WELCOME = r"Create account|This build isn.t connected to a Choicky server\.|Can.t reach Choicky.*"


def welcome_only() -> None:
    """Debug and release builds: the welcome screen and a restart."""
    launch()
    first = wait_text(WELCOME, timeout=40)
    shot("01_welcome")
    log(f"welcome shows: {(first.get('text') or first.get('content-desc') or '').strip()!r}")
    sh(f"am force-stop {PKG}")
    launch()
    wait_text(WELCOME, timeout=40)
    shot("02_relaunch")


def run() -> None:
    log(f"installing {APK}")
    adb("uninstall", PKG, check=False)
    adb("install", "-r", "-g", APK)
    sh(f"appops set {PKG} GET_USAGE_STATS allow")
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS", check=False)
    adb("logcat", "-c", check=False)
    adb("logcat", "-b", "crash", "-c", check=False)

    if PKG.endswith(".smoke") and SERVER:
        full_run()
    else:
        if PKG.endswith(".smoke"):
            log("SMOKE_SERVER isn't set: only checking the welcome screen")
        welcome_only()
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
        if emulator_gone():
            host_report()
            sys.exit(1)
        shot("zz_failure")
        anr_report()
    finally:
        if not emulator_gone():
            (OUT / "logcat.txt").write_text(adb("logcat", "-d", check=False))
            trace = crashed()
            if trace:
                ok = False
                print(trace, flush=True)
    sys.exit(0 if ok else 1)
