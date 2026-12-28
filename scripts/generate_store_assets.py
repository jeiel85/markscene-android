"""스토어와 소개 페이지에 쓸 그림을 화면 시험의 그림에서 만든다.

    gh run download <run> -n screens -D <폴더>
    python scripts/generate_store_assets.py <폴더>

화면 그림은 그대로 쓰고 덧칠하지 않는다. Play 는 실제 앱 화면만 받는다.
"""

import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
STORE = ROOT / "store-assets"
WEB = ROOT / "docs" / "assets"
PHONE = ["day-1", "day-2", "months", "search-2", "viewer", "day-green", "day-dark"]


def feature(day: Image.Image) -> Image.Image:
    """왼쪽은 지면, 오른쪽은 날짜 도장이 찍힌 그날의 사진."""
    paper = day.getpixel((10, day.height // 2 - 60))
    ink = (31, 26, 23)
    out = Image.new("RGB", (1024, 500), paper)
    # 맨 위 사진은 화면 너비의 1.5:1 이다.
    hero = day.crop((0, 0, day.width, round(day.width / 1.5)))
    hero = hero.resize((750, 500), Image.LANCZOS)
    out.paste(hero.crop((114, 0, 750, 500)), (388, 0))
    draw = ImageDraw.Draw(out)

    def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
        f = ImageFont.truetype(str(ROOT / "app/src/main/res/font/pretendard.ttf"), size)
        f.set_variation_by_axes([weight])
        return f

    draw.text((44, 188), "MarkScene", font=font(58, 800), fill=ink)
    draw.text((46, 262), "하루가 한 장, 사진 일기", font=font(27, 600), fill=(87, 77, 71))
    return out


def main() -> None:
    screens = Path(sys.argv[1])
    STORE.mkdir(exist_ok=True)

    def load(name: str) -> Image.Image:
        return Image.open(screens / f"{name}.png").convert("RGB")

    for number, name in enumerate(PHONE, 1):
        image = load(name)
        assert image.height <= image.width * 2, f"{name}: Play 는 세로가 가로의 두 배를 넘으면 받지 않는다"
        image.save(STORE / f"phone-{number}-{name}.jpg", quality=92)
    load("day-tablet").save(STORE / "tablet-1.jpg", quality=92)
    feature(load("day-1")).save(STORE / "MarkScene_feature_graphic_1024x500.png", optimize=True)

    for name, source in {"day": "day-1", "day-green": "day-green", "months": "months"}.items():
        image = load(source)
        image.resize((617, 1230), Image.LANCZOS).save(WEB / f"{name}.jpg", quality=92)
    load("day-tablet").resize((1280, 800), Image.LANCZOS).save(WEB / "tablet.jpg", quality=92)


if __name__ == "__main__":
    main()
