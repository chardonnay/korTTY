"""Build the interactive edition from this checkout's UI, never an installed app."""

import base64
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

import registry
import windows
from render_site import render_site
from pixels import screenshot_error
from render import render

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]
DOCS = REPO / "app-docs"
REGISTRY = json.loads((HERE / "scenes.json").read_text("utf8"))


def dump(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":")).replace(
        "<", r"\u003c"
    )


def resolve(step, rows, shift, size):
    """Anchor a cue to a current control or label, not a stored screen position."""
    if "node" in step:
        matches = [r for r in rows if r[0] == "id" and r[5] == step["node"]]
    elif "control" in step:
        matches = [r for r in rows if r[0] == "c" and r[5] == step["control"]]
    else:
        matches = [
            r
            for r in rows
            if r[0] == "t"
            and (
                r[8] == step["text"]
                if "text" in step
                else r[8].startswith(step["prefix"])
            )
        ]
    if len(matches) != step.get("matches", 1):
        raise ValueError(
            f"Expected {step.get('matches', 1)} anchors, found {len(matches)} for {step}"
        )
    _, x, y, w, h, *_ = matches[step.get("nth", 0)]
    left, top, w, h = step.get("offset", (0, 0, w, h))
    x, y = round(x + left + shift[0]), round(y + top + shift[1])
    if not (
        0 <= x < size[0]
        and 0 <= y < size[1]
        and x + w <= size[0] + 2
        and y + h <= size[1] + 2
    ):
        raise ValueError(f"Focus outside {size}: {x, y, w, h} for {step}")
    return [x, y, round(w), round(h)]


def generate():
    registry.check(REGISTRY)
    ui.mkdir(parents=True, exist_ok=True)
    originals.mkdir(parents=True, exist_ok=True)
    for folder in (ui, originals):
        for p in folder.iterdir():
            if p.is_file():
                p.unlink()
    for p in (HERE / "windows").glob("*.bmp"):
        shutil.copy(p, ui)
    flows = {}
    for page, entry in REGISTRY.items():
        key = entry["id"]
        source = root / "captures" / entry["batch"]
        frames = {}
        sequence = []
        for step in entry["steps"]:
            suffix = step["frame"]
            name = key + suffix
            if suffix in ("welcome", "ready") and key == "installation":
                frames[suffix] = windows.render(suffix == "ready")
                box = step["setupBox"]
                shutil.copy(
                    HERE / "windows" / (suffix + ".jpeg"), originals / (name + ".jpeg")
                )
            else:
                if not re.fullmatch(r"(-\d+)?", suffix):
                    raise ValueError(name)
                rows = json.loads((source / (name + ".json")).read_bytes())
                for row in rows:
                    if row[0] == "t" and re.search(
                        r"(?i)(?:[A-Z]:[\\/]+Users[\\/]|/home/(?!demo\b)|/Users/|profile-\d{5}|PRIVATE KEY-----)",
                        row[8],
                    ):
                        raise ValueError(f"Unexpected private path or key in {name}")
                frame, shift = render(name, source, ui)
                frames[suffix] = frame
                shutil.copy(source / (name + ".png"), originals)
                try:
                    box = resolve(step, rows, shift, frame[:2])
                except ValueError as ex:
                    raise ValueError(name) from ex
            sequence.append([suffix, step["caption"], box])
        flows[page.removeprefix("features/")] = [entry["title"]] + [
            s[1] for s in sequence
        ]
        (ui / (key + ".js")).write_text(
            "window.korScene=" + dump([entry["title"], sequence, frames]) + ";", "utf8"
        )
    (ui / "flows.js").write_text("window.korFlows=" + dump(flows) + ";", "utf8")
    print(f"{len(flows)} animated guides, {len(list(originals.iterdir()))} references")


def uri(path):
    return (
        "data:image/"
        + path.suffix[1:]
        + ";base64,"
        + base64.b64encode(path.read_bytes()).decode()
    )


def compare():
    scenes = {
        p.stem: json.loads(p.read_text("utf8").split("=", 1)[1][:-1])
        for p in ui.glob("*.js")
        if p.name != "flows.js"
    }
    replacements = {
        "COUNT": str(len(scenes)),
        "VERSION": version,
        "REPLICA": (HERE / "theme/walkthrough.js")
        .read_text("utf8")
        .split("const flows=")[0],
        "ASSETS": dump(
            {p.name: uri(p) for p in ui.iterdir() if p.suffix in (".png", ".bmp")}
        ),
        "SCENES": dump(scenes),
        "PHOTOS": dump({p.stem: uri(p) for p in originals.iterdir()}),
    }
    template = (HERE / "comparison.html").read_text("utf8")
    viewer.write_text(
        re.sub(r"__([A-Z]+)__", lambda m: replacements[m[1]], template), "utf8"
    )


def verify():
    from playwright.sync_api import sync_playwright

    registry.check(REGISTRY)
    results = {}
    failures = []
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="chrome")
        p = browser.new_page(
            viewport={"width": 1800, "height": 1200}, reduced_motion="reduce"
        )
        p.on("pageerror", lambda e: failures.append(str(e)))
        p.goto(viewer.as_uri())
        p.locator("#cue").uncheck()
        p.add_style_tag(
            content="#drawing{position:fixed;left:0;top:0;padding:0;border:none;border-radius:0;min-height:0;background:white;z-index:10}#drawing svg{max-height:none}"
        )
        if p.locator("#topic option").count() != len(REGISTRY):
            raise ValueError("Missing comparison topic")
        for entry in REGISTRY.values():
            key = entry["id"]
            for i, step in enumerate(entry["steps"]):
                name = key + step["frame"]
                w, h = p.evaluate(
                    """async ([key,i])=>{
                    $('topic').value=key;update(i)
                    const photo=$('photo')
                    await photo.decode()
                    const w=photo.naturalWidth,h=photo.naturalHeight
                    const el=$('drawing'),svg=el.querySelector('svg')
                    el.style.width=w+'px';el.style.height=h+'px'
                    if(!svg.querySelector('.k-mouse')||!svg.querySelector('.k-focus')||!svg.querySelector('text')) throw Error(key)
                    await $('photo').decode()
                    if($('photo').naturalWidth!==w||$('photo').naturalHeight!==h||svg.viewBox.baseVal.width!==w||svg.viewBox.baseVal.height!==h) throw Error('Size: '+key)
                    await Promise.all([...svg.querySelectorAll('image')].map(e=>{let im=new Image;im.src=e.href.baseVal;return im.decode()}))
                    await document.fonts.ready
                return [w,h]
                }""",
                    [key, i],
                )
                if name in results:
                    continue
                shot = p.screenshot(clip={"x": 0, "y": 0, "width": w, "height": h})
                error = round(screenshot_error(p, shot), 3)
                results[name] = error
                if error > 6:
                    print(f"WARNING: review {name}: RGB MAE {error}")
                if error > 12:
                    failures.append(f"{name}: RGB MAE {error}")
        browser.close()
    report = {
        "version": version,
        "guides": len(REGISTRY),
        "frames": results,
        "failures": failures,
    }
    (root / "verification.json").write_text(json.dumps(report, indent=2), "utf8")
    if failures:
        raise ValueError(failures)
    print(f"Chrome verified {len(results)} distinct frames, {len(REGISTRY) * 3} steps")


def site():
    render_site(ui, root / "site")
    subprocess.run([sys.executable, "-B", str(HERE.parent / "build-docs-site.py"),
                    "--lang", "en", "--english-preview", str(root / "en")], check=True)


if __name__ == "__main__":
    action, folder, version = sys.argv[1:]
    base = Path(folder).resolve()
    for root in ([base] if action == "site" else [base, base / "en"]):
        if root != base:
            REGISTRY = registry.english()
        ui = root / "generated/ui"
        originals = root / "generated/originals"
        viewer = root / "comparison.html"
        {"generate": generate, "compare": compare, "verify": verify, "site": site}[action]()
