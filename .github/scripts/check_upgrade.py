"""배포된 2.6.13 에서 만든 기록이 이번 릴리스 빌드로 업데이트한 뒤에도 남는지 에뮬레이터에서 본다.

사용: check_upgrade.py <옛 APK> <새 APK> <그림을 둘 폴더>
두 APK 는 같은 키로 서명돼 있어야 한다.
"""

import re
import subprocess
import sys
import time
from pathlib import Path

PACKAGE = "com.markscene.app"
TITLE = "OldTitle"
PHOTOS = Path("app/src/test/photos")
old_apk, new_apk, out = sys.argv[1], sys.argv[2], Path(sys.argv[3])


def adb(*args: str) -> bytes:
    done = subprocess.run(["adb", *args], capture_output=True, timeout=180)
    if done.returncode != 0:
        raise SystemExit(f"adb {' '.join(args)[:120]}: {done.stdout[-400:]!r} {done.stderr[-400:]!r}")
    return done.stdout


def shot(name: str) -> None:
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def nodes() -> list[tuple[str, str, tuple[int, int]]]:
    for _ in range(5):
        # 화면이 움직이는 동안에는 덤프가 실패할 수 있다.
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True, timeout=60)
        xml = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True, timeout=60).stdout.decode("utf-8", "replace")
        if "<node" in xml:
            break
        time.sleep(1)
    found = []
    for node in re.findall(r"<node [^>]*>", xml):
        def attr(key: str) -> str:
            match = re.search(rf' {key}="([^"]*)"', node)
            return match[1] if match else ""
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", attr("bounds")))
        found.append((attr("text") or attr("content-desc"), attr("class"), ((x1 + x2) // 2, (y1 + y2) // 2)))
    return found


def wait_for(what, name: str, seconds: int = 40) -> tuple[int, int]:
    end = time.time() + seconds
    while time.time() < end:
        for node in nodes():
            if what(node):
                return node[2]
        time.sleep(1)
    shot(f"missing-{name}")
    print([n[0] for n in nodes() if n[0]])
    raise SystemExit(f"화면에서 찾지 못함: {name}")


def tap(at: tuple[int, int]) -> None:
    adb("shell", "input", "tap", str(at[0]), str(at[1]))
    time.sleep(1.5)


def share(name: str) -> None:
    """갤러리에 사진을 넣고 앱에 공유한다."""
    adb("push", str(PHOTOS / name), f"/sdcard/Pictures/{name}")
    adb("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", f"file:///sdcard/Pictures/{name}")
    for _ in range(20):
        rows = adb("shell", f"content query --uri content://media/external/images/media --projection _id --where \"_display_name='{name}'\"").decode()
        found = re.search(r"_id=(\d+)", rows)
        if found:
            break
        time.sleep(1)
    else:
        raise SystemExit(f"갤러리에 {name} 이 없음")
    adb("shell", f"am start -W -a android.intent.action.SEND -t image/jpeg --eu android.intent.extra.STREAM "
                 f"content://media/external/images/media/{found[1]} --grant-read-uri-permission -n {PACKAGE}/.MainActivity")


subprocess.run(["adb", "uninstall", PACKAGE], capture_output=True)
adb("install", old_apk)
adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
tap(wait_for(lambda n: n[0] == "건너뛰기", "onboarding"))
share("p01.jpg")
wait_for(lambda n: n[0] == "저장", "old-editor")
time.sleep(8)  # 옛 앱이 태그를 붙이는 동안 기다린다.
for _ in range(4):
    if any(n[0] == "제목" for n in nodes()):
        break
    adb("shell", "input", "swipe", "500", "1500", "500", "800", "300")
    time.sleep(1)
tap(wait_for(lambda n: n[0] == "제목", "old-title"))
adb("shell", "input", "text", TITLE)
shot("upgrade-1-old-editor")
tap(wait_for(lambda n: n[0] == "저장", "old-save"))
time.sleep(4)
shot("upgrade-2-old-home")

adb("install", "-r", new_apk)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
wait_for(lambda n: TITLE in n[0], "moved-record")
shot("upgrade-3-moved")

share("p09.jpg")
time.sleep(6)
shot("upgrade-4-added")
wait_for(lambda n: TITLE in n[0] or "p09" in n[0] or n[1].endswith("EditText"), "after-adding")

log = adb("logcat", "-d").decode("utf-8", "replace")
(out / "upgrade-logcat.txt").write_text(log, encoding="utf-8")
if "FATAL EXCEPTION" in log:
    print(log[log.index("FATAL EXCEPTION"):][:3000])
    raise SystemExit("업데이트한 앱이 죽음")
print("2.6.13 의 기록이 업데이트 뒤에도 남아 있음")
