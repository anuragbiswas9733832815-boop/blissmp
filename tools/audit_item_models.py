#!/usr/bin/env python3
"""Compare selected updated System/items.sk templates with ItemsFeature.

Usage: python3 tools/audit_item_models.py /path/to/updated
Only direct literal builders and the explicitly recognized Energy Bottle loop
are checked. Other dynamic values, component strings and scripts require manual
review. A mismatch is reported, not automatically rewritten.
"""
import pathlib
import re
import sys


def energy_bottle_loops(source, java):
    """Return (source, java) ranges/material/model, or None if syntax is unrecognized."""
    script_loop = re.search(
        r'loop\s+(\d+)\s+times:\s*\n\s*set\s+\{_idx\}\s+to\s+loop-iteration\s*\n'
        r'\s*subtract\s+1\s+from\s+\{_idx\}\s*\n'
        r'\s*set\s+\{-energyitem::none::%\{_idx\}%\}\s+to\s+'
        r'(?:a\s+|an\s+)?([\w ]+?)\s+with\s+custom\s+model\s+data\s+(\d+)\b',
        source, re.I)
    java_loop = re.search(
        r'for\s*\(\s*int\s+idx\s*=\s*(\d+)\s*;\s*idx\s*<=\s*(\d+)\s*;\s*idx\+\+\s*\)\s*\{'
        r'\s*Vars\.setTemp\("energyitem::none::"\s*\+\s*idx\s*,\s*'
        r'ItemBuilder\.of\(Material\.(\w+)\)\s*\.customModelData\((\d+)\)', java)
    if script_loop is None or java_loop is None:
        return None
    count, material, model = script_loop.groups()
    start, end, java_material, java_model = java_loop.groups()
    count = int(count)
    if count < 1:
        return None
    return ((0, count - 1, material.upper().replace(" ", "_"), int(model)),
            (int(start), int(end), java_material, int(java_model)))


def main(argv):
    if len(argv) != 2:
        raise SystemExit(__doc__)
    root = pathlib.Path(__file__).resolve().parents[1]
    source = (pathlib.Path(argv[1]) / "System/items.sk").read_text(encoding="utf-8")
    java = (root / "src/main/java/com/blissmp/features/ItemsFeature.java").read_text(encoding="utf-8")
    source_models = {}
    for line in source.splitlines():
        match = re.search(r"set \{-(.*?)\} to (?:a |an )?(.+?) (?:named |with custom model data )", line, re.I)
        model = re.search(r"with custom model data (\d+)(?:\D|$)", line, re.I)
        if match and model:
            source_models[match.group(1)] = (match.group(2).upper().replace(" ", "_"), int(model.group(1)))
    java_models = {}
    for match in re.finditer(r'Vars\.setTemp\("([^\"]+)"\s*,\s*ItemBuilder\.of\(Material\.(\w+)\)(.*?)(?=\.build\(\))', java, re.S):
        name, material, body = match.groups()
        model = re.search(r"\.customModelData\((\d+)\)", body)
        if model:
            java_models[name] = (material, int(model.group(1)))
    shared = source_models.keys() & java_models.keys()
    print(f"Literal source templates: {len(source_models)}; directly comparable: {len(shared)}")
    for name in sorted(shared):
        if source_models[name] != java_models[name]:
            print(f"MISMATCH {name}: script={source_models[name]} java={java_models[name]}")
    bottles = energy_bottle_loops(source, java)
    bottle_name = "energyitem::none::%{_idx}%"
    for name in sorted(source_models.keys() - java_models.keys()):
        if name == bottle_name and bottles is not None:
            continue
        print(f"MANUAL {name}: script={source_models[name]} (dynamic or not found by parser)")
    if bottles is None:
        print("UNVERIFIED energy bottle loop: source or Java syntax was not recognized")
    else:
        script_bottles, java_bottles = bottles
        if script_bottles == java_bottles:
            print(f"MATCH energy bottle loop: minutes={script_bottles[0]}..{script_bottles[1]} "
                  f"material={script_bottles[2]} model={script_bottles[3]}")
        else:
            print(f"MISMATCH energy bottle loop: script={script_bottles} java={java_bottles}")
    print("Manual review required for other dynamic values, item strings, colors and other scripts.")


if __name__ == "__main__":
    main(sys.argv)
