#!/usr/bin/env python3
"""Build the korTTY documentation site (MkDocs Material), fully self-contained.

Pipeline per language:
  1. Stage canonical visuals (app-docs/diagrams, app-docs/screenshots) into the
     MkDocs asset tree (docs/<lang>/assets/...). These copies are gitignored.
  2. Run `mkdocs build --strict` with KORTTY_VERSION injected from build.gradle.kts.
  3. Normalize generated text to LF so the committed offline guide is byte-for-byte
     reproducible on Windows, macOS, and Linux.
  4. Post-process: inline the vendored iframe-worker shim so the built site has
     ZERO runtime network dependencies and its offline search works from a
     file://  /  jar:  origin inside korTTY's WebView.
  5. Assert no external resource is actually fetched.

Output: build/guide/<lang>/ (consumed by Gradle staging into resources + GitHub Pages).

Usage:
  scripts/build-docs-site.py                # build every language that has content
  scripts/build-docs-site.py --lang en      # build only English
  scripts/build-docs-site.py --no-strict    # don't pass --strict (debugging)
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
SITE_DIR = REPO_ROOT / "app-docs" / "site"
DIAGRAMS_SRC = REPO_ROOT / "app-docs" / "diagrams"
SCREENSHOTS_SRC = REPO_ROOT / "app-docs" / "screenshots"
BUILD_OUT = REPO_ROOT / "build" / "guide"

# Hosts allowed to appear as canonical/social LINKS (metadata, not fetched).
LANGS = ["en", "de"]
# The tree GuideTranslationGenerator clones when it translates the guide at run time.
SOURCE_LANG = "en"


def gradle_version() -> str:
    text = (REPO_ROOT / "build.gradle.kts").read_text(encoding="utf-8")
    m = re.search(r'(?m)^version\s*=\s*"([^"]+)"', text)
    if not m:
        sys.exit("FATAL: version not found in build.gradle.kts")
    return m.group(1)


def stage_assets(lang: str) -> None:
    docs_assets = SITE_DIR / "docs" / lang / "assets"
    if DIAGRAMS_SRC.is_dir():
        dst = docs_assets / "diagrams"
        dst.mkdir(parents=True, exist_ok=True)
        for svg in DIAGRAMS_SRC.glob("*.svg"):
            shutil.copy2(svg, dst / svg.name)
    if SCREENSHOTS_SRC.is_dir():
        dst = docs_assets / "screenshots"
        if dst.exists():
            shutil.rmtree(dst)
        shutil.copytree(SCREENSHOTS_SRC, dst)
    # Generated languages mirror EN's committed assets (CSS, JS, logo image and
    # video, favicon) so each language tree stays self-contained — this is what
    # GuideTranslationGenerator also relies on when it stages a runtime-generated
    # language locally: every page's asset references resolve inside its own
    # language directory. Stage them from docs/en.
    if lang != "en":
        en_assets = SITE_DIR / "docs" / "en" / "assets"
        for sub in ("stylesheets", "javascripts", "images"):
            src = en_assets / sub
            if src.is_dir():
                dst = docs_assets / sub
                if dst.exists():
                    shutil.rmtree(dst)
                shutil.copytree(src, dst)


def lang_has_content(lang: str) -> bool:
    return (SITE_DIR / "docs" / lang / "index.md").is_file()


def add_english_walkthroughs(out: Path, ui: Path) -> None:
    # Runtime translations clone the English HTML and assets. Keep the dialog
    # text and narration in external scripts, outside translatable page content.
    tools = REPO_ROOT / "scripts/doc-mockups"
    scenes = json.loads((tools / "scenes.json").read_bytes())
    shutil.copytree(ui, out / "assets/ui")
    for name in ("walkthrough.js", "walkthrough.css", "english.css"):
        shutil.copyfile(tools / "theme" / name, out / "assets" / name)
    # Older local translations have no player tags. The viewer uses this map
    # to attach the matching scene without rewriting the user's translated files.
    (out / "assets/walkthroughs.properties").write_text(
        "".join(f"{topic}.html={entry['id']}\n" for topic, entry in scenes.items()), "ascii", newline="\n")
    for topic, entry in scenes.items():
        page = out / (topic + ".html")
        root = "../" * topic.count("/")
        scene = entry["id"] + ".js"
        if not (ui / scene).is_file():
            raise ValueError(f"Missing English walkthrough for {topic}")
        tags = f"""<link rel="stylesheet" href="{root}assets/walkthrough.css">
<link rel="stylesheet" href="{root}assets/english.css">
<script defer src="{root}assets/ui/flows.js"></script>
<script defer src="{root}assets/ui/{scene}"></script>
<script defer src="{root}assets/walkthrough.js" data-topic="{topic}" data-root="{root}"></script>
"""
        html = page.read_text("utf8")
        page.write_text(html.replace("</head>", tags + "</head>", 1), "utf8")


def build_lang(lang: str, strict: bool, version: str, preview: Path | None = None) -> Path:
    cfg = SITE_DIR / f"mkdocs.{lang}.yml"
    if not cfg.is_file():
        sys.exit(f"FATAL: {cfg} not found")
    stage_assets(lang)
    env = dict(os.environ, KORTTY_VERSION=version)
    cmd = [sys.executable, "-m", "mkdocs", "build", "-f", str(cfg)]
    out = preview / "site" if preview else BUILD_OUT / lang
    if preview:
        cmd.extend(["-d", str(out)])
    if strict:
        cmd.append("--strict")
    print(f"\n=== mkdocs build [{lang}] (version {version}) ===", flush=True)
    subprocess.run(cmd, cwd=SITE_DIR, env=env, check=True)
    if lang == "en":
        ui = preview / "generated/ui" if preview else REPO_ROOT / "src/main/resources/guide/en/assets/ui"
        add_english_walkthroughs(out, ui)
    set_html_lang(out, lang)
    share_assets_with_source(out, lang)
    stage_lunr_language_packs(out)
    write_offline_search_index(out)
    normalize_text_line_endings(out)
    assert_offline(out)
    extract_translation_manifests(out, lang)
    return out


def normalize_text_line_endings(out: Path) -> None:
    """Make generated text reproducible before byte-offset manifests are extracted.

    MkDocs and Python's text writers use the host newline convention.  Without this
    pass, a Windows build embeds CRLF in translation-manifest strings while CI on
    Linux embeds LF, leaving the committed guide permanently stale on one platform.
    """
    text_suffixes = {".css", ".html", ".js", ".json", ".svg", ".txt", ".xml"}
    normalized = 0
    for path in out.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in text_suffixes:
            continue
        raw = path.read_bytes()
        canonical = raw.replace(b"\r\n", b"\n").replace(b"\r", b"\n")
        if canonical != raw:
            path.write_bytes(canonical)
            normalized += 1
    print(f"  normalized LF line endings in {normalized} generated text file(s)")


def extract_translation_manifests(out: Path, lang: str) -> None:
    """Emit the runtime translation manifests for the English tree.

    Must run here, as the last step over the built HTML: the manifests record byte
    offsets into these exact pages, and stageGuideIntoResources deletes and re-copies
    src/main/resources/guide wholesale, so manifests generated anywhere else would be
    wiped by the next docs build. Only English is extracted — it is the translation
    source, and the German tree is itself generated.
    """
    if lang != "en":
        return
    script = REPO_ROOT / "scripts" / "extract_guide_segments.py"
    proc = subprocess.run(
        [sys.executable, str(script), "--guide-root", str(out)],
        capture_output=True, text=True)
    if proc.returncode != 0:
        sys.stdout.write(proc.stdout)
        sys.stderr.write(proc.stderr)
        sys.exit(f"FATAL: {script.name} failed with exit code {proc.returncode}")
    summary = [line for line in proc.stdout.splitlines() if line.startswith(("54 ", "after dedup", "note:"))
               or " page(s), " in line]
    for line in summary:
        print(f"  {line}")


def set_html_lang(out: Path, lang: str) -> None:
    """Declare each page's real language on its <html> element.

    Dracula hardcodes `<html lang="en" data-bs-theme="dark">` on line 2 of base.html,
    outside any Jinja block, so a custom_dir template cannot reach it — the only
    template-level fix would be shadowing base.html itself, i.e. forking the theme's
    whole layout and maintaining it against every upgrade. A post-pass is cheaper and
    cannot drift.

    It is not cosmetic. A German page claiming to be English makes a screen reader
    pronounce it with English phonemes, points the browser's hyphenation and
    spellchecking at the wrong dictionary, defeats :lang() selectors, and mislabels
    every page published to GitHub Pages.

    The English tree is deliberately left untouched: GuideTranslationGenerator finds
    `<html lang="en"` and rewrites it to the target code when it clones that tree for a
    runtime translation, so the marker has to stay exactly as MkDocs emitted it.
    """
    if lang == SOURCE_LANG:
        return
    needle = f'<html lang="{SOURCE_LANG}"'
    pages = sorted(out.rglob("*.html"))
    # Replace once per page: the document element, never a lang="en" inside the prose.
    rewritten = [p for p in pages if needle in p.read_text(encoding="utf-8")]
    for page in rewritten:
        text = page.read_text(encoding="utf-8")
        page.write_text(text.replace(needle, f'<html lang="{lang}"', 1), encoding="utf-8")
    # A silent no-op here would ship the whole tree mislabelled, so fail instead: it
    # means the theme changed the markup this pass is looking for.
    if not rewritten:
        sys.exit(f"FATAL: no page in {out} carries {needle!r}; the theme's <html> tag changed")
    stragglers = [p.relative_to(out).as_posix() for p in pages
                  if needle in p.read_text(encoding="utf-8")]
    if stragglers:
        sys.exit(f"FATAL: {len(stragglers)} page(s) still declare lang=\"{SOURCE_LANG}\": {stragglers[:5]}")
    print(f"  declared lang=\"{lang}\" on {len(rewritten)} page(s)")


def share_assets_with_source(out: Path, lang: str) -> None:
    """Point a translated tree at the English copy of every byte-identical asset.

    The screenshots and the logo video are the same files in every language, but each tree
    is built from its own docs directory, so the bundled guide shipped them twice. PNGs and
    MP4s do not deflate, so the second copy cost the jar (and every installer) about 3.5 MiB.
    The duplicates are deleted and the pages reference the sibling English tree instead
    (`../assets/x.png` becomes `../../en/assets/x.png`), which resolves the same way inside
    the jar, from the extracted Pages site and from a plain file tree. The English tree stays
    self-contained: GuideTranslationGenerator clones it for runtime translations.
    """
    if lang == SOURCE_LANG:
        return
    source = BUILD_OUT / SOURCE_LANG
    if not (source / "assets").is_dir():
        return  # a single-language build: nothing to share with
    shared: list[str] = []
    for asset in sorted((out / "assets").rglob("*")):
        if asset.suffix.lower() not in (".png", ".mp4"):
            continue
        rel = asset.relative_to(out).as_posix()
        twin = source / rel
        if twin.is_file() and twin.read_bytes() == asset.read_bytes():
            shared.append(rel)
    if not shared:
        return
    pattern = re.compile(r"((?:\.\./)*)(" + "|".join(re.escape(r) for r in shared) + r")")
    for page in out.rglob("*.html"):
        text = page.read_text(encoding="utf-8")
        page.write_text(pattern.sub(rf"\1../{SOURCE_LANG}/\2", text), encoding="utf-8")
    for rel in shared:
        (out / rel).unlink()
    print(f"  shared {len(shared)} identical asset(s) with the {SOURCE_LANG} tree")


def stage_lunr_language_packs(out: Path) -> None:
    """Ship every lunr stemmer, not just the one this build's language needs.

    MkDocs' search plugin copies only the stemmer for the configured language, but the
    ENGLISH tree is the source korTTY clones when it translates the guide at run time
    (Languages & dynamic translation). Without the packs there, GuideSearchIndexTranslator
    finds no stemmer for the target language and falls back to English rules, and the
    browser's worker.js then fails to load `lunr.<lang>.js` at all. Material shipped the
    full set on every build, which is why this never had to be handled before.

    31 files, ~470 KB, and they are what makes a translated guide searchable in its own
    language.
    """
    try:
        import mkdocs.contrib.search as _search
    except ImportError:  # pragma: no cover - mkdocs is a hard dependency of this script
        sys.exit("FATAL: mkdocs.contrib.search is not importable")
    packs = Path(_search.__file__).parent / "lunr-language"
    if not packs.is_dir():
        sys.exit(f"FATAL: lunr language packs missing at {packs}")
    dst = out / "search"
    copied = 0
    for js in sorted(packs.glob("*.js")):
        target = dst / js.name
        if not target.exists():
            shutil.copy2(js, target)
            copied += 1
    print(f"  staged {copied} lunr stemmer(s) for runtime-translated languages")


def write_offline_search_index(out: Path) -> None:
    """Wrap the search index as a script so the offline search can load it.

    The bundled guide is opened from a jar:/file: origin inside korTTY's WebView,
    where both `new Worker()` and XMLHttpRequest are blocked — so the search plugin's
    stock XHR for search_index.json can never succeed there. A <script> tag is not
    blocked, so overrides/search/worker.js loads this wrapper instead (lazily, on the
    first query: the index is ~1.2 MB and must not ride along on all 57 pages).

    `var __index = ...` is deliberately the same shape GuideSearchIndexTranslator
    already writes for runtime-translated languages, so every language tree — built
    or translated in-app — exposes the index identically.
    """
    index = out / "search" / "search_index.json"
    if not index.is_file():
        sys.exit(f"FATAL: {index} missing — the search plugin did not run")

    # toc.permalink appends a ¶ anchor to every heading, and the plugin indexes the
    # rendered text, so each page-level entry reads "Title ¶ First sentence…" and that
    # pilcrow shows up in the result summaries. Strip it from the JSON too, not just
    # from the wrapper: GuideSearchIndex feeds the same file to the in-app AI docs
    # search as its retrieval corpus, where a stray ¶ is noise as well.
    data = json.loads(index.read_text(encoding="utf-8"))
    cleaned = 0
    for doc in data.get("docs", []):
        for field in ("title", "text"):
            value = doc.get(field)
            if value and "\u00b6" in value:
                doc[field] = re.sub(r"\s*\u00b6\s*", " ", value).strip()
                cleaned += 1
    serialised = json.dumps(data, ensure_ascii=False, separators=(",", ": "))
    index.write_text(serialised, encoding="utf-8")

    wrapper = index.with_suffix(".js")
    wrapper.write_text("var __index = " + serialised, encoding="utf-8")
    print(f"  wrapped search index for offline use "
          f"({wrapper.stat().st_size // 1024} KB, {cleaned} heading anchors stripped)")


def assert_offline(out: Path) -> None:
    """Fail if any HTML still fetches an external resource (<script>/<link>/@import)."""
    offenders: list[str] = []
    fetch_re = re.compile(r'<(?:script|link)[^>]*(?:src|href)="https?://[^"]+"')
    for html in out.rglob("*.html"):
        for m in fetch_re.finditer(html.read_text(encoding="utf-8")):
            tag = m.group(0)
            # canonical SEO links and social links are metadata, not fetches.
            if 'rel="canonical"' in tag or 'rel="alternate"' in tag:
                continue
            offenders.append(f"{html.relative_to(out)}: {tag[:90]}")
    if offenders:
        print("\nFATAL: built site still fetches external resources (not offline):",
              file=sys.stderr)
        print("\n".join(offenders[:20]), file=sys.stderr)
        sys.exit(1)
    print("  offline check passed: no external runtime fetches")


def main() -> int:
    ap = argparse.ArgumentParser(description="Build the korTTY docs site (offline).")
    ap.add_argument("--lang", choices=LANGS, help="build only this language")
    ap.add_argument("--no-strict", action="store_true", help="don't pass --strict")
    ap.add_argument("--bundled", action="store_true", help="use the interactive German guide for the app")
    ap.add_argument("--english-preview", type=Path, help="preview freshly captured English scenes")
    args = ap.parse_args()
    if args.english_preview and args.lang != "en":
        ap.error("--english-preview requires --lang en")

    version = gradle_version()
    langs = [args.lang] if args.lang else [l for l in LANGS if lang_has_content(l)]
    if not langs:
        sys.exit("FATAL: no language has content (missing docs/<lang>/index.md)")

    built = []
    for lang in langs:
        if args.bundled and lang == "de":
            # Use reviewed scenes on headless builders. Pages still uses build_lang.
            out = BUILD_OUT / lang
            ui = REPO_ROOT / "src/main/resources/guide/de/assets/ui"
            subprocess.run([sys.executable, "-B", str(REPO_ROOT / "scripts/doc-mockups/render_site.py"),
                            str(ui), str(out)], check=True)
            normalize_text_line_endings(out)
            assert_offline(out)
            built.append(out)
        else:
            built.append(build_lang(lang, not args.no_strict, version, args.english_preview))
    print("\nDone. Built " + ", ".join(str(p) for p in built))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
