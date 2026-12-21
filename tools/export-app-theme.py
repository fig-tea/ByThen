#!/usr/bin/env python3
"""Export Android color resources from the App's standalone web palette."""
import re
import sys
from pathlib import Path
from xml.etree.ElementTree import Element, SubElement, indent, tostring

ROOT = Path(__file__).resolve().parents[1]
ROLES = set("bg ink muted line blue add-fill add-edge add-ink check-edge track stage-fill stage-outline stage-percent".split())


def main(output):
    source = (ROOT / "app/src/main/assets/index.html").read_text(encoding="utf-8")
    section = re.search(r"/\* shared-app-palette:begin \*/(.*?)/\* shared-app-palette:end \*/", source, re.S).group(1)
    resources = Element("resources")
    sheets = re.findall(r"\[data-skin=(mint|blue)\]\s*\{([^{}]+)\}", section)
    if sorted(skin for skin, _ in sheets) != ["blue", "mint"]:
        raise ValueError("Expected one palette per supported theme")
    for skin, css in sheets:
        pairs = re.findall(r"--([\w-]+):\s*(#[0-9a-fA-F]{6})\s*;", css)
        if len(pairs) != len(ROLES) or {role for role, _ in pairs} != ROLES:
            raise ValueError("Invalid or incomplete App palette: " + skin)
        colors = dict(pairs)
        # Preserve the widget's lighter checkbox stroke by blending App roles.
        edge, bg = colors["check-edge"], colors["bg"]
        soft_edge = "#" + "".join(
            f"{round(.82 * int(edge[i:i+2], 16) + .18 * int(bg[i:i+2], 16)):02X}"
            for i in (1, 3, 5)
        )
        for role, value in pairs + [("check-edge-soft", soft_edge)]:
            node = SubElement(resources, "color", name="app_" + skin + "_" + role.replace("-", "_"))
            node.text = value.upper()
    indent(resources, space="    ")
    output = Path(output) / "values/app_palette.xml"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("<!-- Generated from App theme palettes. Do not edit. -->\n" + tostring(resources, encoding="unicode") + "\n", encoding="utf-8")


if __name__ == "__main__":
    main(sys.argv[1])
