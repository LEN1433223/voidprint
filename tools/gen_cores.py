"""Generate the three magic-core textures with the provided image API, then turn them into
32x32 animated strips (8 frames) for Minecraft.

Usage: python tools/gen_cores.py
The API key is read from build/tmp/apikey.txt (never committed).
"""
import base64
import io
import json
import math
import pathlib
import sys
import urllib.request

from PIL import Image

ROOT = pathlib.Path(r"D:\Agnet_all\1.21.1 mod\Agnet_5\Voidprint")
KEY_FILE = ROOT / "build/tmp/apikey.txt"
OUT = ROOT / "build/tmp/cores"
TEX = ROOT / "src/main/resources/assets/voidprint/textures/block"
ENDPOINT = "https://www.codeq.top/v1/images/generations"
MODEL = "gpt-image-2.6-flare"
FRAMES = 12
SIZE = 32
WORK = 128  # high-res working size before downsampling

CORES = {
    "crown_core": (
        "Minecraft block texture: a single square magical core emblem, perfectly centered and symmetrical, "
        "imperial violet and molten gold, a radiant white-hot diamond crystal core in the exact center, "
        "an ornate golden crown-like rune ring circling it, tiny orbiting ember sparks, "
        "deep purple-black polished stone frame around the emblem, pixel art, crisp limited palette, "
        "front view, flat, no text, no letters, no perspective, no drop shadow"
    ),
    "chroma_core": (
        "Minecraft block texture: a single square magical core emblem, perfectly centered and symmetrical, "
        "iridescent cyan and lilac, a faceted teal gem core in the exact center, "
        "a silver astrolabe ring with tiny orbiting crystal shards, "
        "dark blue-grey polished stone frame around the emblem, pixel art, crisp limited palette, "
        "front view, flat, no text, no letters, no perspective, no drop shadow"
    ),
    "codex_core": (
        "Minecraft block texture: a single square magical core emblem, perfectly centered and symmetrical, "
        "warm amber and rose, a burning amber crystal core in the exact center, "
        "a brass grimoire ring engraved with tiny runes and drifting sparks, "
        "dark brown polished stone frame around the emblem, pixel art, crisp limited palette, "
        "front view, flat, no text, no letters, no perspective, no drop shadow"
    ),
}


def generate(block_id: str, prompt: str) -> Image.Image:
    key = KEY_FILE.read_text(encoding="utf-8").strip()
    body = json.dumps({
        "model": MODEL,
        "prompt": prompt,
        "n": 1,
        "size": "1024x1024",
        "response_format": "b64_json",
    }).encode("utf-8")
    request = urllib.request.Request(ENDPOINT, data=body, method="POST", headers={
        "Authorization": "Bearer " + key,
        "Content-Type": "application/json",
    })
    last_error = None
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=900) as response:
                payload = json.loads(response.read().decode("utf-8"))
            break
        except Exception as ex:  # noqa: BLE001 - retry transient gateway timeouts
            last_error = ex
            print(f"{block_id}: attempt {attempt + 1} failed: {ex}")
    else:
        raise SystemExit(f"{block_id}: image generation failed: {last_error}")
    b64 = payload["data"][0]["b64_json"]
    image = Image.open(io.BytesIO(base64.b64decode(b64))).convert("RGBA")
    OUT.mkdir(parents=True, exist_ok=True)
    image.save(OUT / f"{block_id}_raw.png")
    print(f"{block_id}: generated {image.size}")
    return image


def square_crop(image: Image.Image) -> Image.Image:
    bbox = image.getchannel("A").getbbox()
    if bbox:
        image = image.crop(bbox)
    side = max(image.size)
    canvas = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    canvas.paste(image, ((side - image.width) // 2, (side - image.height) // 2))
    return canvas


def compose_on_stone(image: Image.Image) -> Image.Image:
    """Put the emblem on an opaque polished-stone plate and add a beveled frame."""
    base = square_crop(image).resize((WORK, WORK), Image.LANCZOS)
    # background = dark stone sampled from the corners
    corner = base.getpixel((2, 2))
    stone = (max(8, corner[0] // 3), max(8, corner[1] // 3), max(10, corner[2] // 3), 255)
    plate = Image.new("RGBA", (WORK, WORK), stone)
    plate.alpha_composite(base)
    return plate


def rotate_band(src: Image.Image, angle: float, r0: float, r1: float) -> Image.Image:
    size = src.size[0]
    center = size / 2.0
    out = src.copy()
    steps = 24
    for y in range(size):
        for x in range(size):
            dx, dy = x + 0.5 - center, y + 0.5 - center
            radius = math.hypot(dx, dy)
            if r0 <= radius <= r1:
                a = math.atan2(dy, dx) - math.radians(angle)
                sx = int(center + radius * math.cos(a)) % size
                sy = int(center + radius * math.sin(a)) % size
                out.putpixel((x, y), src.getpixel((sx, sy)))
    return out


def boost_center(image: Image.Image, factor: float) -> Image.Image:
    size = image.size[0]
    center = size / 2.0
    out = image.copy()
    for y in range(size):
        for x in range(size):
            dx, dy = x + 0.5 - center, y + 0.5 - center
            if math.hypot(dx, dy) < size * 0.20:
                r, g, b, a = out.getpixel((x, y))
                out.putpixel((x, y), (min(255, int(r * factor)), min(255, int(g * factor)),
                                      min(255, int(b * factor)), a))
    return out


def spark_colour(plate: Image.Image):
    """Brightest pixel near the centre = the core colour used for orbiting sparks."""
    size = plate.size[0]
    center = size // 2
    best = (255, 240, 200, 255)
    best_value = 0
    for y in range(center - 12, center + 12):
        for x in range(center - 12, center + 12):
            r, g, b, _ = plate.getpixel((x, y))
            value = r + g + b
            if value > best_value:
                best_value = value
                best = (r, g, b, 255)
    return best


def add_sparks(image: Image.Image, index: int, colour) -> Image.Image:
    size = image.size[0]
    center = size / 2.0
    out = image.copy()
    for k in range(3):
        phase = 2 * math.pi * (index / FRAMES) + k * (2 * math.pi / 3)
        radius = size * (0.30 + 0.04 * k)
        x = int(center + radius * math.cos(phase))
        y = int(center + radius * math.sin(phase))
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (-1, 0), (0, -1)):
            px, py = (x + dx) % size, (y + dy) % size
            if dx == 0 and dy == 0:
                out.putpixel((px, py), colour)
            else:
                r, g, b, a = out.getpixel((px, py))
                out.putpixel((px, py), ((r + colour[0]) // 2, (g + colour[1]) // 2,
                                        (b + colour[2]) // 2, a))
    return out


def build_strip(block_id: str, plate: Image.Image) -> None:
    palette = plate.convert("RGB").quantize(colors=48, method=Image.MEDIANCUT)
    colour = spark_colour(plate)
    frames = []
    for i in range(FRAMES):
        angle = 360.0 * i / FRAMES
        pulse = 1.0 + 0.22 * math.sin(2 * math.pi * i / FRAMES)
        frame = rotate_band(plate, angle, WORK * 0.24, WORK * 0.46)
        frame = boost_center(frame, pulse)
        frame = add_sparks(frame, i, colour)
        small = frame.resize((SIZE, SIZE), Image.LANCZOS).convert("RGB").quantize(palette=palette)
        frames.append(small.convert("RGBA"))
    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES))
    for i, frame in enumerate(frames):
        strip.alpha_composite(frame, (0, i * SIZE))
    strip.save(TEX / f"{block_id}.png")
    meta = {"animation": {"frametime": 2, "interpolate": True}}
    (TEX / f"{block_id}.png.mcmeta").write_text(
        json.dumps(meta, indent=2) + "\n", encoding="utf-8")
    # preview at 8x
    preview = Image.new("RGBA", (SIZE * FRAMES * 8, SIZE * 8), (24, 20, 30, 255))
    for i, frame in enumerate(frames):
        preview.alpha_composite(frame.resize((SIZE * 8, SIZE * 8), Image.NEAREST), (i * SIZE * 8, 0))
    preview.save(OUT / f"{block_id}_preview.png")
    print(f"{block_id}: wrote {SIZE}x{SIZE * FRAMES} strip + mcmeta")


def main() -> None:
    TEX.mkdir(parents=True, exist_ok=True)
    for block_id, prompt in CORES.items():
        raw_path = OUT / f"{block_id}_raw.png"
        if raw_path.is_file():
            image = Image.open(raw_path).convert("RGBA")
            print(f"{block_id}: reusing cached raw")
        else:
            image = generate(block_id, prompt)
        plate = compose_on_stone(image)
        plate.save(OUT / f"{block_id}_plate.png")
        build_strip(block_id, plate)


if __name__ == "__main__":
    main()
