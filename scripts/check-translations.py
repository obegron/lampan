#!/usr/bin/env python3
"""Check all shipped Android translations for complete keys and format parity."""
import collections
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
ROOT = pathlib.Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
FORMAT = re.compile(r"%(?:(\d+)\$)?(?:[-#+ 0,(<]*)(?:\d+)?(?:\.\d+)?([tT][a-zA-Z]|[a-zA-Z%])")

def resource_items(directory):
    items = {}
    for path in directory.glob("*.xml"):
        for node in ET.parse(path).getroot():
            if node.tag not in ("string", "plurals", "string-array") or node.get("translatable") == "false":
                continue
            key = (node.tag, node.attrib["name"])
            if key in items:
                raise ValueError(f"{directory.name}: duplicate {key}")
            items[key] = node
    return items

def spec(node):
    if node.get("formatted") == "false":
        return collections.Counter()
    result = collections.Counter()
    for pos, kind in FORMAT.findall("".join(node.itertext())):
        if kind not in ("%","n"):
            result[(pos, kind)] += 1
    return result

def variants(node):
    if node.tag == "string":
        return [node]
    return list(node)

base = resource_items(RES / "values")
errors = []
# Match the advertised languages to both actual app resources and store metadata.
expected = {
    "de": ("values-de", "de-DE"),
    "es": ("values-es", "es-ES"),
    "fr": ("values-fr", "fr-FR"),
    "hi": ("values-hi", "hi-IN"),
    "id": (("values-in", "values-id", "values-b+id"), "id-ID"),
    "ja": ("values-ja", "ja-JP"),
    "pt-BR": ("values-pt-rBR", "pt-BR"),
    "ru": ("values-ru", "ru-RU"),
    "sv": ("values-sv", "sv-SE"),
    "zh-Hans": (("values-b+zh+Hans", "values-zh-rCN"), "zh-CN"),
}
config = ET.parse(RES / "xml/locales_config.xml").getroot()
configured = [node.get(ANDROID + "name") for node in config]
if "en" not in configured or len(configured) != len(set(configured)):
    errors.append("Invalid locale config: missing English or duplicated locales")
for tag in configured:
    if tag == "en":
        continue
    if tag not in expected:
        errors.append(f"{tag}: add resource/metadata mapping to checker")
        continue
    folders, store = expected[tag]
    if isinstance(folders, str):
        folders = (folders,)
    if sum(bool(resource_items(RES / folder)) for folder in folders) != 1:
        errors.append(f"{tag}: missing or duplicated locale resources")
    for filename, maximum in (("title.txt", 50), ("short_description.txt", 80), ("full_description.txt", 4000)):
        path = ROOT / "fastlane/metadata/android" / store / filename
        if not path.is_file() or not (0 < len(path.read_text().strip()) <= maximum):
            errors.append(f"{tag}: missing, empty, or too-long store metadata {filename}")
for directory in sorted(RES.glob("values-*")):
    if not directory.is_dir():
        continue
    local = resource_items(directory)
    if not local:  # unrelated resource qualifiers
        continue
    for key in sorted(base.keys() - local.keys()):
        errors.append(f"{directory.name}: missing {key}")
    for key in sorted(local.keys() - base.keys()):
        errors.append(f"{directory.name}: unexpected {key}")
    for key in sorted(base.keys() & local.keys()):
        ref, loc = base[key], local[key]
        refs = {item.attrib.get("quantity"): spec(item) for item in variants(ref)}
        for item in variants(loc):
            if not "".join(item.itertext()).strip():
                errors.append(f"{directory.name}: empty {key}")
            if spec(item) != refs.get(item.attrib.get("quantity"), refs.get("other")):
                errors.append(f"{directory.name}: mismatched placeholders {key}: {spec(item)} vs {refs}")
        if loc.tag == "plurals" and not any(i.get("quantity") == "other" for i in loc):
            errors.append(f"{directory.name}: missing other plural {key}")
    print(f"{directory.name}: {len(local)} / {len(base)} keys")
if errors:
    print("\n".join(errors), file=sys.stderr)
    sys.exit(1)
print("Translations validated.")
