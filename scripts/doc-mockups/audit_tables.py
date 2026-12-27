"""Check every generated handbook table in Chrome, including narrow windows."""
import json
from pathlib import Path
import sys

from playwright.sync_api import sync_playwright


def audit(site):
    script = Path(__file__).with_name("audit_tables.js").read_text("utf8")
    pages = sorted(site.rglob("*.html"))
    failures = []
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="chrome")
        page = browser.new_page()
        page.on("pageerror", lambda error: failures.append((page.url, str(error))))
        for width in (1600, 1100, 390, 320):
            page.set_viewport_size({"width": width, "height": 870})
            count = 0
            for path in pages:
                page.goto(path.as_uri())
                result = json.loads(page.evaluate(script))
                count += result["tables"]
                if result["issues"]:
                    failures.append((width, str(path.relative_to(site)), result["issues"]))
            print(f"{width}px: {len(pages)} pages, {count} tables", flush=True)
            if not count:
                raise RuntimeError("No tables found")
        browser.close()
    if failures:
        raise AssertionError(failures)


if __name__ == "__main__":
    audit(Path(sys.argv[1]).resolve())
