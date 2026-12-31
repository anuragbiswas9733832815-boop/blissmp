#!/usr/bin/env python3
"""Compare literal named templates in updated System/items.sk with ItemsFeature.

Usage: python3 tools/audit_item_models.py /path/to/updated
Dynamic values, generated loops, component strings and other scripts
require manual review. A mismatch is reported, not automatically rewritten.
"""
import pathlib
import re
import sys

if len(sys.argv) != 2:
    raise SystemExit(__doc__)
root = pathlib.Path(__file__).resolve().parents[1]
source = (pathlib.Path(sys.argv[1]) / "System/items.sk").read_text(encoding="utf-8")
java = (root / "src/main/java/com/blissmp/features/ItemsFeature.java").read_text(encoding="utf-8")
source_models = {}
for line in source.splitlines():
    match = re.search(r"set \{-(.*?)\} to (?:a |an )?(.+?) (?:named |with custom model data )", line, re.I)
    model = re.search(r"with custom model data (\d+)(?:\D|$)", line, re.I)
    if match and model:
        source_models[match.group(1)] = (match.group(2).upper().replace(" ", "_"), int(model.group(1)))
java_models = {}
for match in re.finditer(r'Vars\.setTemp\("([^"]+)"\s*,\s*ItemBuilder\.of\(Material\.(\w+)\)(.*?)(?=\.build\(\))', java, re.S):
    name, material, body = match.groups()
    model = re.search(r"\.customModelData\((\d+)\)", body)
    if model:
        java_models[name] = (material, int(model.group(1)))
shared = source_models.keys() & java_models.keys()
print(f"Literal source templates: {len(source_models)}; directly comparable: {len(shared)}")
for name in sorted(shared):
    if source_models[name] != java_models[name]:
        print(f"MISMATCH {name}: script={source_models[name]} java={java_models[name]}")
for name in sorted(source_models.keys() - java_models.keys()):
    print(f"MANUAL {name}: script={source_models[name]} (dynamic or not found by parser)")
print("Manual review required for nonliteral models, item strings, colors and other scripts.")
