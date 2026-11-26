"""Audit migrated block assets: every blockstate -> model -> parent chain -> textures exists."""
import json
import pathlib
import re

RES = pathlib.Path(r"D:\Agnet_all\1.21.1 mod\Agnet_5\Voidprint\src\main\resources")
NAMESPACES = ["aurorasanctum", "lilac_sanctum", "ivorycodex", "lilacsanctum", "moonporcelain", "aureate", "ritual"]


def load_json(path: pathlib.Path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return None


def model_path(ref: str) -> pathlib.Path:
    ns, _, path = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
    return RES / "assets" / ns / "models" / (path + ".json")


def texture_path(ref: str) -> pathlib.Path:
    ns, _, path = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
    return RES / "assets" / ns / "textures" / (path + ".png")


def collect_textures(model_ref: str, seen=None):
    """Resolve the parent chain, merging textures child-first; return (textures dict, missing models)."""
    seen = seen or set()
    missing_models = []
    if model_ref in seen:
        return {}, missing_models
    seen.add(model_ref)
    path = model_path(model_ref)
    if not path.is_file():
        # vanilla models are provided by the game; only complain about our own namespaces
        if not model_ref.startswith("minecraft:"):
            missing_models.append(model_ref)
        return {}, missing_models
    data = load_json(path) or {}
    textures = {}
    if data.get("parent"):
        parent_textures, parent_missing = collect_textures(data["parent"], seen)
        textures.update(parent_textures)
        missing_models.extend(parent_missing)
    textures.update(data.get("textures", {}))
    return textures, missing_models


def main():
    problems = []
    for ns in NAMESPACES:
        states_dir = RES / "assets" / ns / "blockstates"
        if not states_dir.is_dir():
            problems.append(f"{ns}: no blockstates dir")
            continue
        for state_file in sorted(states_dir.glob("*.json")):
            block = state_file.stem
            data = load_json(state_file)
            if data is None:
                problems.append(f"{ns}:{block}: unreadable blockstate")
                continue
            models = set()
            for variant in data.get("variants", {}).values():
                entries = variant if isinstance(variant, list) else [variant]
                for entry in entries:
                    if isinstance(entry, dict) and "model" in entry:
                        models.add(entry["model"])
            for part in data.get("multipart", []):
                apply = part.get("apply", {})
                entries = apply if isinstance(apply, list) else [apply]
                for entry in entries:
                    if isinstance(entry, dict) and "model" in entry:
                        models.add(entry["model"])
            if not models:
                problems.append(f"{ns}:{block}: blockstate has no model")
                continue
            for model in models:
                textures, missing_models = collect_textures(model)
                for missing in missing_models:
                    problems.append(f"{ns}:{block}: missing model {missing}")
                seen_aliases = set()
                for key, value in textures.items():
                    if not isinstance(value, str):
                        continue
                    alias = value
                    depth = 0
                    while alias.startswith("#") and depth < 8:
                        alias = textures.get(alias[1:], "")
                        depth += 1
                    if not alias:
                        problems.append(f"{ns}:{block}: texture alias {value} unresolved")
                        continue
                    if alias in seen_aliases:
                        continue
                    seen_aliases.add(alias)
                    expected = texture_path(alias)
                    if not expected.is_file() and not alias.startswith("minecraft:"):
                        problems.append(f"{ns}:{block}: missing texture {alias} -> {expected.relative_to(RES)}")
    print(f"checked {len(NAMESPACES)} namespaces, {len(problems)} problem(s)")
    for p in problems:
        print(" ", p)


if __name__ == "__main__":
    main()
