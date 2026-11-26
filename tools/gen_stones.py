"""Generate the seven ritual stones (沉炼石 … 刻咒石) with the provided image API and turn each
into a 32x32 animated strip (12 frames) for Minecraft.

Usage: python tools/gen_stones.py
The API key is read from build/tmp/apikey.txt (never committed).
"""
import base64
import io
import json
import math
import pathlib
import urllib.request

from PIL import Image

ROOT = pathlib.Path(r"D:\Agnet_all\1.21.1 mod\Agnet_5\Voidprint")
KEY_FILE = ROOT / "build/tmp/apikey.txt"
OUT = ROOT / "build/tmp/stones"
TEX = ROOT / "src/main/resources/assets/voidprint/textures/block"
ENDPOINT = "https://www.codeq.top/v1/images/generations"
MODEL = "gpt-image-2.6-flare"
FRAMES = 12
SIZE = 32
WORK = 128

STONES = {
    "refine_stone": (
        "Minecraft block texture: a square polished dark basalt stone block, perfectly centered and symmetrical, "
        "deeply engraved alchemical cauldron sigil with molten amber channels glowing in the cracks, "
        "tiny ember sparks rising, iron rim, pixel art, crisp limited palette, flat front view, "
        "no text, no letters, no perspective"
    ),
    "recall_stone": (
        "Minecraft block texture: a square polished violet granite block, perfectly centered and symmetrical, "
        "engraved concentric echo rings around a small bell motif, lilac light pulsing inside the grooves, "
        "silver inlay, pixel art, crisp limited palette, flat front view, no text, no letters, no perspective"
    ),
    "epitaph_stone": (
        "Minecraft block texture: a square pale bone marble block, perfectly centered and symmetrical, "
        "engraved memorial tablet sigil with blank carved lines and a small diamond seal, "
        "cold teal light in the carvings, thin silver border, pixel art, crisp limited palette, "
        "flat front view, no text, no letters, no perspective"
    ),
    "pyre_stone": (
        "Minecraft block texture: a square scorched copper-red stone block, perfectly centered and symmetrical, "
        "engraved altar sigil with a rising flame in the middle, glowing embers and ash cracks, "
        "dark iron rim, pixel art, crisp limited palette, flat front view, no text, no letters, no perspective"
    ),
    "absinthe_stone": (
        "Minecraft block texture: a square mossy jade-green stone block, perfectly centered and symmetrical, "
        "engraved chalice and leaf sigil with absinthe-green glow, thin silver veins and tiny bubbles, "
        "pixel art, crisp limited palette, flat front view, no text, no letters, no perspective"
    ),
    "ward_stone": (
        "Minecraft block texture: a square dark slate stone block, perfectly centered and symmetrical, "
        "engraved lantern sigil with warm gold light pouring out of the lattice, brass corner inlays, "
        "pixel art, crisp limited palette, flat front view, no text, no letters, no perspective"
    ),
    "curse_stone": (
        "Minecraft block texture: a square bone-white stone tablet, perfectly centered and symmetrical, "
        "deeply engraved abstract rune strokes with pale gold light in the grooves and faint violet mist, "
        "polished chamfered edge, pixel art, crisp limited palette, flat front view, "
        "no text, no letters, no perspective"
    ),
}

# unique glow per stone: (glow strength, orbit radius, spark count)
EFFECT = {
    "refine_stone": (0.22, 0.36, 3),
    "recall_stone": (0.18, 0.40, 2),
    "epitaph_stone": (0.14, 0.34, 2),
    "pyre_stone": (0.26, 0.32, 4),
    "absinthe_stone": (0.16, 0.38, 2),
    "ward_stone": (0.20, 0.34, 3),
    "curse_stone": (0.24, 0.30, 3),
}


def generate(stone_id: str, prompt: str) -> Image.Image:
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
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=300) as response:
                payload = json.loads(response.read().decode("utf-8"))
            break
        except Exception as ex:  # noqa: BLE001 - retry transient gateway timeouts
            last_error = ex
            print(f"{stone_id}: attempt {attempt + 1} failed: {ex}")
    else:
        raise SystemExit(f"{stone_id}: image generation failed: {last_error}")
    image = Image.open(io.BytesIO(base64.b64decode(payload["data"][0]["b64_json"]))).convert("RGBA")
    OUT.mkdir(parents=True, exist_ok=True)
    image.save(OUT / f"{stone_id}_raw.png")
    print(f"{stone_id}: generated {image.size}")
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
    base = square_crop(image).resize((WORK, WORK), Image.LANCZOS)
    corner = base.getpixel((2, 2))
    stone = (max(8, corner[0] // 3), max(8, corner[1] // 3), max(10, corner[2] // 3), 255)
    plate = Image.new("RGBA", (WORK, WORK), stone)
    plate.alpha_composite(base)
    return plate


def rotate_band(src: Image.Image, angle: float, r0: float, r1: float) -> Image.Image:
    size = src.size[0]
    center = size / 2.0
    out = src.copy()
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


def pulse_center(image: Image.Image, factor: float) -> Image.Image:
    size = image.size[0]
    center = size / 2.0
    out = image.copy()
    for y in range(size):
        for x in range(size):
            dx, dy = x + 0.5 - center, y + 0.5 - center
            radius = math.hypot(dx, dy)
            if radius < size * 0.30:
                falloff = 1.0 - radius / (size * 0.30)
                scale = 1.0 + (factor - 1.0) * falloff
                r, g, b, a = out.getpixel((x, y))
                out.putpixel((x, y), (min(255, int(r * scale)), min(255, int(g * scale)),
                                      min(255, int(b * scale)), a))
    return out


def spark_colour(plate: Image.Image):
    size = plate.size[0]
    center = size // 2
    best = (255, 240, 200, 255)
    best_value = 0
    for y in range(max(0, center - 14), min(size, center + 14)):
        for x in range(max(0, center - 14), min(size, center + 14)):
            r, g, b, _ = plate.getpixel((x, y))
            value = r + g + b
            if value > best_value:
                best_value = value
                best = (r, g, b, 255)
    return best


def add_sparks(image: Image.Image, index: int, colour, radius_ratio: float, count: int) -> Image.Image:
    size = image.size[0]
    center = size / 2.0
    out = image.copy()
    for k in range(count):
        phase = 2 * math.pi * (index / FRAMES) + k * (2 * math.pi / max(1, count))
        radius = size * radius_ratio * (1.0 + 0.06 * k)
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


def build_strip(stone_id: str, plate: Image.Image) -> None:
    glow, radius_ratio, spark_count = EFFECT[stone_id]
    palette = plate.convert("RGB").quantize(colors=48, method=Image.MEDIANCUT)
    colour = spark_colour(plate)
    frames = []
    for i in range(FRAMES):
        angle = 360.0 * (i / FRAMES) * 0.5  # stones drift slowly, cores spin
        factor = 1.0 + glow * math.sin(2 * math.pi * i / FRAMES)
        frame = rotate_band(plate, angle, WORK * 0.26, WORK * 0.47)
        frame = pulse_center(frame, factor)
        frame = add_sparks(frame, i, colour, radius_ratio, spark_count)
        small = frame.resize((SIZE, SIZE), Image.LANCZOS).convert("RGB").quantize(palette=palette)
        frames.append(small.convert("RGBA"))
    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES))
    for i, frame in enumerate(frames):
        strip.alpha_composite(frame, (0, i * SIZE))
    TEX.mkdir(parents=True, exist_ok=True)
    strip.save(TEX / f"{stone_id}.png")
    meta = {"animation": {"frametime": 3, "interpolate": True}}
    (TEX / f"{stone_id}.png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")
    preview = Image.new("RGBA", (SIZE * FRAMES * 6, SIZE * 6), (20, 18, 24, 255))
    for i, frame in enumerate(frames):
        preview.alpha_composite(frame.resize((SIZE * 6, SIZE * 6), Image.NEAREST), (i * SIZE * 6, 0))
    preview.save(OUT / f"{stone_id}_preview.png")
    print(f"{stone_id}: wrote {SIZE}x{SIZE * FRAMES} strip + mcmeta")


def main() -> None:
    for stone_id, prompt in STONES.items():
        raw = OUT / f"{stone_id}_raw.png"
        if raw.is_file():
            image = Image.open(raw).convert("RGBA")
            print(f"{stone_id}: reusing cached raw")
        else:
            image = generate(stone_id, prompt)
        plate = compose_on_stone(image)
        plate.save(OUT / f"{stone_id}_plate.png")
        build_strip(stone_id, plate)


if __name__ == "__main__":
    main()
