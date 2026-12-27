"""Render the German offline guide with fresh or reviewed JavaFX scenes."""
import json
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

import yaml
from bs4 import BeautifulSoup

HERE = Path(__file__).resolve().parent
DOCS = HERE.parents[1] / "app-docs"
REGISTRY = json.loads((HERE / "scenes.json").read_text("utf8"))


def render_site(ui: Path, output: Path):
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        stage = Path(tmp)
        for page in (DOCS / "site/docs/de").rglob("*.md"):
            dst = stage / "docs" / page.relative_to(DOCS / "site/docs/de")
            dst.parent.mkdir(parents=True, exist_ok=True)
            content = re.sub(
                r"(?m)^.*!\[.*?\]\(.*?assets/screenshots/.*$",
                "",
                page.read_text("utf8"),
            )
            dst.write_text(content, "utf8")
        (stage / "docs/index.md").write_text("# korTTY Handbuch\n", "utf8")
        shutil.copytree(DOCS / "diagrams", stage / "docs/assets/diagrams")
        shutil.copytree(ui, stage / "docs/assets/ui")
        shutil.copytree(HERE / "theme", stage / "theme")
        shutil.copy(HERE / "indexer.py", stage)
        config = yaml.safe_load((HERE / "mkdocs.yml").read_text("utf8"))
        config["extra"] = {
            "scene_files": {
                k + ".html": "assets/ui/" + v["id"] + ".js" for k, v in REGISTRY.items()
            }
        }
        (stage / "mkdocs.yml").write_text(
            yaml.safe_dump(config, allow_unicode=True, sort_keys=False), "utf8"
        )
        subprocess.run(
            [
                sys.executable,
                "-B",
                "-m",
                "mkdocs",
                "build",
                "--strict",
                "-d",
                str(output),
            ],
            cwd=stage,
            check=True,
        )
    # Every chapter must be reachable from the catalog, including nested groups.
    home = BeautifulSoup((output / "index.html").read_text("utf8"), "html.parser")
    links = {a["href"] for a in home.select(".catalog a[href]")}
    pages = {p.relative_to(output).as_posix() for p in output.rglob("*.html")}
    missing = pages - links - {"index.html", "404.html"}
    if missing:
        raise ValueError(f"Unreachable chapters: {sorted(missing)}")
    for page, entry in REGISTRY.items():
        if not (output / "assets/ui" / (entry["id"] + ".js")).is_file():
            raise ValueError(f"Missing walkthrough for {page}")
        html = (output / (page + ".html")).read_text("utf8")
        if "assets/ui/" + entry["id"] + ".js" not in html:
            raise ValueError(f"Missing scene on {page}")


if __name__ == "__main__":
    render_site(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve())
