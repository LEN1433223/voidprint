"""Rewrite the display name inside a Voidprint .bp file (UTF-8 safe).

Usage: python tools/rename_blueprint.py <blueprintId> "<Chinese display name>"
"""
import struct
import sys
import zlib
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent / "src/main/resources/data/voidprint/blueprints"


def read_utf(raw, pos):
    n = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    return raw[pos:pos + n], pos + n


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    ident, name = sys.argv[1], sys.argv[2]
    path = BASE / f"{ident}.bp"
    data = path.read_bytes()
    assert data[:4] == b"VBP1", "bad magic"
    version = struct.unpack_from(">H", data, 4)[0]
    raw = zlib.decompressobj().decompress(data[6:])
    bid, pos = read_utf(raw, 0)
    _old, pos = read_utf(raw, pos)
    rest = raw[pos:]
    encoded = name.encode("utf-8")
    rebuilt = struct.pack(">H", len(bid)) + bid + struct.pack(">H", len(encoded)) + encoded + rest
    path.write_bytes(b"VBP1" + struct.pack(">H", version) + zlib.compress(rebuilt, 6))

    check = zlib.decompressobj().decompress(path.read_bytes()[6:])
    read_id, p = read_utf(check, 0)
    read_name, _ = read_utf(check, p)
    ok = read_name.decode("utf-8") == name
    print(f"{path.name}: id={read_id.decode('utf-8')} name_ok={ok} size={len(path.read_bytes())} bytes")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
