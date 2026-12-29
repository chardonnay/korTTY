"""Exercise the same large SVG and window changes as in the embedded viewer."""
import json
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright


def audit_players(page, site, language="de"):
    """Check pixels as well as controls. A cursor alone is not a rendered scene."""
    from pixels import is_blank

    scenes = json.loads(Path(__file__).with_name("scenes.json").read_text("utf8"))
    page.emulate_media(reduced_motion="reduce")
    page.set_viewport_size({"width": 5120, "height": 2160})
    if language == "en":
        import registry
        scenes = registry.english()
    for name in scenes:
        page.goto((site / (name + ".html")).as_uri())
        for idx, step in enumerate(scenes[name]["steps"], 1):
            story = page.locator("#demo .story")
            if story.text_content().split(None, 1) != [f"{idx}/3", step["caption"]]:
                raise AssertionError(f"Incorrect caption in {name}, step {idx}")
            page.locator("#demo .forward").click()
        page.locator("#demo .full").click()
        modal = page.locator("dialog.bigmock[open]")
        modal.wait_for()
        if name == "features/sftp":
            modal.locator(".back").click()
        canvas = modal.locator(".canvas")
        bounds = modal.bounding_box()
        if bounds["width"] > 1351 or bounds["height"] > 1051:
            raise AssertionError(f"Oversized mockup on {name}: {bounds}")
        if is_blank(page, canvas.screenshot()):
            raise AssertionError(f"Blank mockup on {name}")
        initial = canvas.locator("svg").first.get_attribute("viewBox")
        modal.locator(".mockPlus").click()
        if canvas.locator("svg").first.get_attribute("viewBox") == initial:
            raise AssertionError(f"Zoom failed on {name}")
        if name == "features/sftp":
            page.set_viewport_size({"width": 760, "height": 520})
            modal.locator(".mockPlus").click()
            modal.locator(".mockMinus").click()
        modal.locator(".mockFit").click()
        if canvas.locator("svg").first.get_attribute("viewBox") != initial:
            raise AssertionError(f"Fit failed on {name}")
        modal.locator(".forward").click()
        modal.locator(".mockClose").click()
        page.wait_for_selector("html:not(.diagramOpen) #demo .full", state="visible")
        if name == "features/sftp":
            page.locator("#demo .full").click()
            page.keyboard.press("Escape")
            modal.wait_for(state="hidden")
            page.set_viewport_size({"width": 5120, "height": 2160})
    print(f"Verified zoom and rendering for {len(scenes)} mockups")


def audit(site):
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="chrome")
        page = browser.new_page()
        page.set_default_timeout(5000)
        errors = []
        page.on("pageerror", lambda error: errors.append(str(error)))
        page.goto((site / "features/sftp.html").as_uri())
        diagram = page.locator('article img[src$="sftp-sudo-edit-flow.svg"]').first
        viewer = page.locator("dialog.viewer[open]")
        buttons = viewer.locator(".tools button")
        for mode in ("dark", "light"):
            page.evaluate("mode => document.documentElement.dataset.mode=mode", mode)
            page.set_viewport_size({"width": 1280, "height": 800})
            diagram.click()
            viewer.wait_for()
            page.wait_for_function("document.querySelector('.viewer img').naturalWidth > 0")
            for width, height in ((5120, 2160), (850, 530), (320, 420)):
                buttons.nth(2).click()
                buttons.nth(2).click()
                page.set_viewport_size({"width": width, "height": height})
                page.wait_for_function("w => innerWidth === w", arg=width)
                if not viewer.evaluate("""layer => {
                    const paper = layer.querySelector('.paper')
                    const style = el => getComputedStyle(el).overflowY
                    return layer.offsetWidth <= 2450 && layer.offsetHeight <= 1380 &&
                        [layer,paper,document.documentElement, ...document.querySelectorAll('aside,.toc')]
                        .every(el => style(el) === 'hidden') &&
                        getComputedStyle(paper).backgroundColor === getComputedStyle(document.body).backgroundColor
                }"""):
                    raise AssertionError(f"Unexpected dialog size, scrollbars or theme at {width}px")
                before = buttons.nth(1).inner_text()
                buttons.first.click()
                if before == buttons.nth(1).inner_text():
                    raise AssertionError(f"Cannot zoom out at {width}px")
                buttons.nth(1).click()
                if not buttons.nth(1).inner_text().startswith("100 %"):
                    raise AssertionError("Fit failed")
            buttons.last.click()
            viewer.wait_for(state="hidden")
            diagram.click()
            buttons.nth(2).click()
            page.keyboard.press("Escape")
            viewer.wait_for(state="hidden")
            if page.locator("html.diagramOpen").count():
                raise AssertionError("Document remained locked")
        audit_players(page, site)
        audit_players(page, site.parent / "en/site", "en")
        browser.close()
        if errors:
            raise AssertionError(errors)
        print("Diagram zoom, resize, fit and close verified in both themes")


if __name__ == "__main__":
    audit(Path(sys.argv[1]).resolve())
