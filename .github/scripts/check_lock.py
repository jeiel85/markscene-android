"""PIN 을 건 에뮬레이터에서 일기 잠그기를 켜고, 나갔다 오면 PIN 없이는 일기가 보이지 않는지 본다.

사용: check_lock.py <그림을 둘 폴더>. 릴리스 빌드가 설치돼 있어야 한다.
"""

import re
import subprocess
import sys
import time
from pathlib import Path

ACTIVITY = "com.markscene.app/.MainActivity"
PIN = "1234"  # 이 에뮬레이터에서만 쓰는 값.
out = Path(sys.argv[1])


def shell(command: str) -> str:
    done = subprocess.run(["adb", "shell", command], capture_output=True, timeout=90)
    return done.stdout.decode("utf-8", "replace")


def shot(name: str) -> None:
    done = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60)
    # 잠근 일기와 PIN 창은 캡처가 막혀 빈 그림이 나온다.
    if done.stdout:
        (out / f"{name}.png").write_bytes(done.stdout)


def nodes() -> list[dict[str, str]]:
    shell("uiautomator dump /sdcard/ui.xml")
    xml = shell("cat /sdcard/ui.xml; rm -f /sdcard/ui.xml")
    return [dict(re.findall(r'([\w-]+)="([^"]*)"', node)) for node in re.findall(r"<node [^>]*>", xml)]


def says(text: str):
    return lambda node: text in (node.get("text"), node.get("content-desc"))


def find(what, name: str, seconds: int = 30) -> dict[str, str]:
    end = time.time() + seconds
    while time.time() < end:
        for node in nodes():
            if what(node):
                return node
        time.sleep(1)
    shot(f"lock-missing-{name}")
    raise SystemExit(f"화면에서 찾지 못함: {name}. 보이는 글: {[n['text'] for n in nodes() if n.get('text')]}")


def tap(node: dict[str, str]) -> None:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(1.5)


def enter_pin(name: str) -> None:
    find(lambda n: n.get("password") == "true", f"{name}-pin")
    shot(f"lock-{name}")
    shell(f"input text {PIN}")
    shell("input keyevent KEYCODE_ENTER")
    time.sleep(2)


def lock_switch(node: dict[str, str]) -> bool:
    return node.get("checkable") == "true"


shell(f"locksettings set-pin {PIN}")
try:
    shell(f"am start -W -n {ACTIVITY}")
    tap(find(says("Calendar"), "calendar"))
    tap(find(says("Settings"), "settings"))
    tap(find(lock_switch, "switch"))
    enter_pin("turning-on")
    if find(lock_switch, "switch-after")["checked"] != "true":
        shot("lock-not-on")
        raise SystemExit("PIN 을 넣었는데 잠금이 켜지지 않음")

    shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    shell(f"am start -W -n {ACTIVITY}")
    find(lambda n: n.get("password") == "true", "ask-again")
    # 확인을 그만두면 일기가 아니라 잠긴 화면이 남아야 한다.
    shell("input keyevent KEYCODE_BACK")
    time.sleep(2)
    if any(n.get("password") == "true" for n in nodes()):
        shell("input keyevent KEYCODE_BACK")
        time.sleep(2)
    open_diary = find(says("Open diary"), "locked-screen")
    shot("lock-screen")
    if any(says("Calendar")(n) or lock_switch(n) for n in nodes()):
        raise SystemExit("잠겼는데 일기 화면이 보임")

    tap(open_diary)
    enter_pin("opening")
    find(lambda n: says("Calendar")(n) or lock_switch(n), "opened")
    shot("lock-opened")
finally:
    shell(f"locksettings clear --old {PIN}")
print("잠그기: PIN 없이는 열리지 않고 PIN 으로 열림")
