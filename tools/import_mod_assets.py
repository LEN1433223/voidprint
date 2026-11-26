"""Import the six building mods' assets/data into Voidprint and generate material tables.

Read-only on the source jars; writes into src/main/resources only.
"""
import json
import pathlib
import re
import zipfile

MOD_ROOT = pathlib.Path(r"D:\Agnet_all\1.21.1 mod\Agnet_5\二期多方块")
RES = pathlib.Path(r"D:\Agnet_all\1.21.1 mod\Agnet_5\Voidprint\src\main\resources")
MATERIALS = RES / "materials"

# (folder, jar, namespace, profile, material-source-kind)
MODS = [
    ("亡者名册仪式", "Ivory-Codex-NeoForge-1.21.1.jar", "ivorycodex", "IVORY_CODEX", "properties"),
    ("燔祭献火仪式", "lilac-sanctum-1.0.0.jar", "lilacsanctum", "LILACSANCTUM_PYRE", "tsv"),
    ("苦艾浸渍仪式", "moon-porcelain-1.0.0.jar", "moonporcelain", "MOON_PORCELAIN", "space"),
    ("长明守火仪式", "aureate-1.0.0.jar", "aureate", "AUREATE", "tsv"),
]

ORRERY_LIST = [
    ("ivory_ashlar", 0), ("pearl_archivolt", 0), ("lilac_marble", 0), ("champagne_fillet", 0),
    ("fluted_pearl", 0), ("star_inlay", 0), ("votive_lantern", 12), ("sun_thread", 10),
    ("corona_crystal", 13), ("whitefire", 15), ("mother_of_pearl", 0), ("pendant_seal", 7),
]
SANCTUM_EXPLICIT = [
    ("ivory", 0), ("pearl", 0), ("lilac", 0), ("shadow", 0), ("rose", 0), ("blush", 2),
    ("gold", 0), ("plaque", 6), ("boss", 5), ("opal", 10), ("ray", 8), ("spark", 11),
    ("halo", 11), ("ember", 14), ("fire", 15), ("heart", 15),
]
SANCTUM_LOOP_LIGHT = 5  # for (i = 0; i < 8; i++) material(<prefix> + i, 5)


def blockstate_names(zf, namespace):
    pattern = re.compile(rf"^assets/{re.escape(namespace)}/blockstates/([a-z0-9_]+)\.json$")
    return sorted(m.group(1) for n in zf.namelist() if (m := pattern.match(n)))


def read_entry(zf, name):
    try:
        return zf.read(name).decode("utf-8")
    except KeyError:
        return None


def parse_materials(kind, zf, namespace):
    """Return [(name, light)] in registration order."""
    if kind == "hardcoded-orrery":
        return list(ORRERY_LIST)
    if kind == "hardcoded-sanctum":
        names = blockstate_names(zf, namespace)
        explicit = dict(SANCTUM_EXPLICIT)
        unknown = [n for n in names if n not in explicit]
        if len(unknown) != 8:
            raise SystemExit(f"sanctum: expected 8 loop materials, got {unknown}")
        loop = [(n, SANCTUM_LOOP_LIGHT) for n in unknown]
        return list(SANCTUM_EXPLICIT) + loop
    if kind == "properties":
        text = read_entry(zf, "ivorycodex-blocks.properties")
        rows = []
        for line in text.splitlines():
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            name, light = line.split("=", 1)
            rows.append((name.strip(), int(light.strip())))
        rows.sort(key=lambda r: r[0])
        return rows
    if kind == "tsv":
        candidates = [n for n in zf.namelist() if n.endswith(".tsv")]
        if not candidates:
            raise SystemExit(f"no tsv in {zf.filename}")
        rows = []
        for line in zf.read(candidates[0]).decode("utf-8").splitlines():
            if not line.strip():
                continue
            name, light = line.split("\t")
            rows.append((name.strip(), int(light.strip())))
        return rows
    if kind == "space":
        candidates = [n for n in zf.namelist() if n.endswith(".txt")]
        rows = []
        for line in zf.read(candidates[0]).decode("utf-8").splitlines():
            if not line.strip():
                continue
            name, light = line.split()
            rows.append((name.strip(), int(light.strip())))
        return rows
    raise SystemExit("unknown material kind " + kind)


def copy_tree(zf, namespace, report, tag_values):
    copied = 0
    for entry in zf.namelist():
        if entry.endswith("/"):
            continue
        if not (entry.startswith(f"assets/{namespace}/") or entry.startswith(f"data/{namespace}/")
                or entry.startswith("data/minecraft/")):
            continue
        if entry.startswith("data/minecraft/tags/") and entry.endswith(".json"):
            values = tag_values.setdefault(entry, [])
            for value in json.loads(zf.read(entry).decode("utf-8")).get("values", []):
                if value not in values:
                    values.append(value)
            copied += 1
            continue
        target = RES / entry
        data = zf.read(entry)
        if target.is_file() and target.read_bytes() != data:
            report.append(entry)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        copied += 1
    return copied


def loot_table(name):
    return {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1,
            "entries": [{"type": "minecraft:item", "name": name}],
            "conditions": [{"condition": "minecraft:survives_explosion"}],
        }],
    }


def main():
    MATERIALS.mkdir(parents=True, exist_ok=True)
    tables = {}
    conflicts = []
    tag_values = {}
    for folder, jar, namespace, profile, kind in MODS:
        jar_path = MOD_ROOT / folder / jar
        with zipfile.ZipFile(jar_path) as zf:
            states = blockstate_names(zf, namespace)
            rows = parse_materials(kind, zf, namespace)
            names = [r[0] for r in rows]
            if sorted(names) != states:
                missing = sorted(set(states) - set(names))
                extra = sorted(set(names) - set(states))
                print(f"  !! {namespace}: blockstate/table mismatch missing={missing} extra={extra}")
            copied = copy_tree(zf, namespace, conflicts, tag_values)
            print(f"== {folder}: {namespace} -> {len(rows)} materials, {copied} files copied, "
                  f"{len(states)} blockstates")
            tables.setdefault(namespace, []).extend((n, l, profile) for n, l in rows)

            # lang merge for shared namespaces
            for lang in ("en_us", "zh_cn"):
                entry = f"assets/{namespace}/lang/{lang}.json"
                text = read_entry(zf, entry)
                if text is None:
                    continue
                target = RES / entry
                existing = json.loads(target.read_text(encoding="utf-8")) if target.is_file() else {}
                incoming = json.loads(text)
                for key, value in incoming.items():
                    if key in existing and existing[key] != value:
                        print(f"  lang conflict {entry} {key}: {existing[key]!r} -> {value!r}")
                    existing[key] = value
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(json.dumps(existing, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    # write material tables
    for namespace, rows in tables.items():
        seen = set()
        lines = []
        for name, light, profile in rows:
            if name in seen:
                raise SystemExit(f"duplicate material {namespace}:{name}")
            seen.add(name)
            lines.append(f"{name}\t{light}\t{profile}")
        (MATERIALS / f"{namespace}.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8")
        print(f"material table {namespace}.tsv: {len(lines)} rows")

    # also union tags from the two already-migrated mods (aurora / 回响召名 lilac)
    for folder, jar in [("沉釜熬炼仪式群", "AuroraSanctum-NeoForge-1.21.1.jar"),
                        ("回响召名仪式", "lilac-sanctum-1.0.0.jar")]:
        with zipfile.ZipFile(MOD_ROOT / folder / jar) as zf:
            for entry in zf.namelist():
                if entry.startswith("data/minecraft/tags/") and entry.endswith(".json"):
                    values = tag_values.setdefault(entry, [])
                    for value in json.loads(zf.read(entry).decode("utf-8")).get("values", []):
                        if value not in values:
                            values.append(value)
                    print(f"tag union <- {folder}: {entry} now {len(values)} values")

    # merged data/minecraft tags (union across all migrated namespaces)
    for entry, values in tag_values.items():
        target = RES / entry
        payload = {"replace": False, "values": values}
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
        print(f"tag {entry}: {len(values)} values")

    # loot tables for every material that lacks one
    generated = 0
    for namespace, rows in tables.items():
        for name, _light, _profile in rows:
            target = RES / f"data/{namespace}/loot_table/blocks/{name}.json"
            if target.is_file():
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(json.dumps(loot_table(f"{namespace}:{name}"), indent=2) + "\n", encoding="utf-8")
            generated += 1
    print(f"generated {generated} loot tables")

    if conflicts:
        print(f"asset conflicts (later jar overwrote earlier): {len(conflicts)}")
        for c in conflicts[:20]:
            print("  ", c)


if __name__ == "__main__":
    main()
