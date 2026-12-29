"""Fast coverage gate for CI. No JavaFX runtime or network required."""

import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
PAGES = HERE.parents[1] / "app-docs/site/docs/en"


def check(registry, pages=PAGES):
    required = {
        p.relative_to(pages).with_suffix("").as_posix()
        for p in (pages / "features").rglob("*.md")
    }
    required.update(
        "getting-started/" + s for s in ("main-window", "first-launch", "installation")
    )
    required.update(
        "reference/" + s
        for s in (
            "keyboard-shortcuts",
            "settings/index",
            "settings/ai",
            "settings/colors",
        )
    )
    missing = required - set(registry)
    if missing:
        raise ValueError(f"Register animations for {sorted(missing)} in scenes.json")
    ids = set()
    for page, entry in registry.items():
        key = entry["id"]
        if key in ids or not re.fullmatch("[a-z0-9-]+", key) or key == "flows":
            raise ValueError(f"Invalid or duplicate ID {key}")
        ids.add(key)
        if not (pages / (page + ".md")).is_file():
            raise ValueError(f"Missing guide page for {key}")
        if entry["batch"] not in {
            "Settings",
            "Assistant",
            "Dialogs",
            "Tools",
            "Terminal",
            "Transfer",
            "Browser",
        }:
            raise ValueError(f"Unknown capture batch for {key}")
        if len(entry["steps"]) != 3:
            raise ValueError(f"{page} needs three steps")
        for step in entry["steps"]:
            setup = page == "getting-started/installation" and step["frame"] in (
                "welcome",
                "ready",
            )
            if setup:
                if len(step["setupBox"]) != 4:
                    raise ValueError(f"Missing setup target for {page}")
            elif (
                len({"node", "control", "text", "prefix"} & step.keys()) != 1
                or not re.fullmatch(r"(-\d+)?", step["frame"])
                or not 0 <= step.get("nth", 0) < step.get("matches", 1)
            ):
                raise ValueError(f"Invalid JavaFX anchor in {page}: {step}")
            if not step["caption"].strip():
                raise ValueError(f"Missing step caption in {page}")


def english():
    entries = json.loads((HERE / "scenes.json").read_bytes())
    translations = json.loads((HERE / "english.json").read_bytes())
    for entry in entries.values():
        text = translations.pop(entry["id"])
        entry["title"] = text["title"]
        for i, (step, caption) in enumerate(zip(entry["steps"], text["captions"], strict=True)):
            step["caption"] = caption
            step.update(text.get("anchors", {}).get(str(i), {}))
    if translations:
        raise ValueError(f"Unknown walkthroughs: {list(translations)}")
    check(entries)
    return entries


if __name__ == "__main__":
    entries = json.loads((HERE / "scenes.json").read_bytes())
    check(entries)
    english()
    print(f"Checked {len(entries)} interactive guide pages")
