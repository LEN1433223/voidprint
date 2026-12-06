"""Set the display name of a Voidprint .bp blueprint (v1 payload or v2 clear-text header).

Usage: python tools/rename_blueprint.py <blueprintId> "<display name>"
"""
import struct
import sys
import zlib
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent / "src/main/resources/data/voidprint/blueprints"


def escape(value: str) -> str:
    return value.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r")


def unescape(value: str) -> str:
    out = []
    i = 0
    while i < len(value):
        c = value[i]
        if c == "\\" and i + 1 < len(value):
            nxt = value[i + 1]
            out.append({"n": "\n", "r": "\r", "\\": "\\"}.get(nxt, nxt))
            i += 2
        else:
            out.append(c)
            i += 1
    return "".join(out)


def read_utf(raw: bytes, pos: int):
    n = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    return raw[pos:pos + n], pos + n


def rename_v1(path: Path, name: str) -> str:
    data = path.read_bytes()
    version = struct.unpack_from(">H", data, 4)[0]
    raw = zlib.decompressobj().decompress(data[6:])
    bid, pos = read_utf(raw, 0)
    _old, pos = read_utf(raw, pos)
    rest = raw[pos:]
    encoded = name.encode("utf-8")
    rebuilt = struct.pack(">H", len(bid)) + bid + struct.pack(">H", len(encoded)) + encoded + rest
    path.write_bytes(b"VBP1" + struct.pack(">H", version) + zlib.compress(rebuilt, 6))
    return f"v1 payload rewrite ({version})"


def rename_v2(path: Path, name: str) -> str:
    data = path.read_bytes()
    version = struct.unpack_from(">H", data, 4)[0]
    header_len = struct.unpack_from(">I", data, 6)[0]
    header_start = 10
    header = data[header_start:header_start + header_len].decode("utf-8")
    payload = data[header_start + header_len:]
    lines = []
    replaced = False
    for line in header.split("\n"):
        if line.startswith("name=") and not replaced:
            lines.append("name=" + escape(name))
            replaced = True
        else:
            lines.append(line)
    if not replaced:
        raise SystemExit("header has no name= line")
    new_header = "\n".join(lines).encode("utf-8")
    out = b"VBP2" + struct.pack(">H", version) + struct.pack(">I", len(new_header)) + new_header + payload
    path.write_bytes(out)
    return f"v2 header rewrite ({version})"


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    ident, name = sys.argv[1], sys.argv[2]
    path = BASE / f"{ident}.bp"
    data = path.read_bytes()
    magic = data[:4]
    if magic == b"VBP2":
        how = rename_v2(path, name)
    elif magic == b"VBP1":
        how = rename_v1(path, name)
    else:
        raise SystemExit(f"bad magic {magic!r}")

    # verify: re-read id/name the same way the game does
    data = path.read_bytes()
    if data[:4] == b"VBP2":
        header_len = struct.unpack_from(">I", data, 6)[0]
        header = data[10:10 + header_len].decode("utf-8")
        values = dict(line.split("=", 1) for line in header.split("\n") if "=" in line)
        got_id, got_name = values.get("id", ""), unescape(values.get("name", ""))
    else:
        raw = zlib.decompressobj().decompress(data[6:])
        bid, pos = read_utf(raw, 0)
        nm, _ = read_utf(raw, pos)
        got_id, got_name = bid.decode("utf-8"), nm.decode("utf-8")
    ok = got_name == name
    print(f"{path.name}: {how} | id={got_id} name_ok={ok} size={len(data)} bytes")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
