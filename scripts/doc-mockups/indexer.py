import json
from pathlib import Path

from bs4 import BeautifulSoup

rows = []
pages = []


def on_pre_build(**kwargs):
    rows.clear()
    pages.clear()


def on_page_content(html, page, **kwargs):
    if page.is_homepage:
        return html
    soup = BeautifulSoup(html, "html.parser")
    for link in soup.select(".headerlink"):
        link.decompose()
    # The native retriever scores both whole pages and individual sections.
    pages.append((page.url, page.title, soup.get_text(" ", strip=True)))
    heading, url, chunks = "", page.url, []

    def save():
        if chunks:
            rows.append([page.title, heading, url, " ".join(chunks)])
            chunks.clear()

    for el in soup.children:
        if el.name in ("h1", "h2", "h3", "h4"):
            save()
            heading = el.get_text(" ", strip=True)
            url = page.url + ("#" + el["id"] if el.has_attr("id") else "")
        elif el.name:
            chunks.append(el.get_text(" ", strip=True))
    save()
    return html


def on_post_build(config, **kwargs):
    from html import escape

    target = Path(config.site_dir, "search")
    target.mkdir(exist_ok=True)
    corpus = [
        {"location": url, "title": escape(title), "text": escape(text)}
        for url, title, text in pages
    ]
    corpus += [
        {"location": url, "title": escape(heading or title), "text": escape(body)}
        for title, heading, url, body in rows
    ]
    (target / "search_index.json").write_text(
        json.dumps({"config": {"lang": ["de"]}, "docs": corpus}, ensure_ascii=False),
        encoding="utf8",
    )
    Path(config.site_dir, "index-data.js").write_text(
        "window.guide=" + json.dumps(rows, ensure_ascii=False), encoding="utf8"
    )

    # Derive light counterparts from the bundled SVGs. Keep layout and labels identical.
    import re

    colors = dict(
        pair.split(":")
        for pair in [
            "07111d:f7f9fc",
            "08111f:f7f9fc",
            "0d1a2b:edf2f9",
            "0e1b2c:eaf1fa",
            "0a1626:eaf1fa",
            "0b1a2c:edf2f9",
            "0b1a2b:edf2f9",
            "0c1a2b:edf2f9",
            "13243a:ffffff",
            "14243a:dce8f6",
            "263f5c:afc4db",
            "29445f:b6c7dc",
            "1e3a5f:d5e5fc",
            "2c4258:abbfd6",
            "67e8f9:00657d",
            "b9c8da:3a516c",
            "f8fafc:11233a",
            "38bdf8:0079ad",
            "e6f3ff:132037",
            "f59e0b:ae5a00",
            "34d399:007054",
            "a78bfa:7040bf",
            "60a5fa:2458ab",
            "fb7185:b8284c",
            "7dd3fc:145985",
            "93a8bd:445976",
            "4f9cf0:2458ab",
            "ff9800:995700",
            "cdd9e8:263f5c",
            "8ba6bf:506581",
            "b39ddb:603f94",
            "b7c7d8:3a516c",
            "c4b5fd:583592",
            "22d3ee:00657d",
            "9fb3c8:384d64",
            "f472b6:972660",
            "8fa3b8:384d64",
            "22c55e:007054",
            "ffb300:995700",
        ]
    )
    diagrams = Path(config.site_dir, "assets", "diagrams")
    light = diagrams / "light"
    light.mkdir(exist_ok=True)
    for svg in diagrams.glob("*.svg"):
        data = svg.read_text(encoding="utf8")
        (light / svg.name).write_text(
            re.sub(
                r"#([0-9a-fA-F]{6})",
                lambda m: "#" + colors.get(m[1].lower(), m[1]),
                data,
            ),
            encoding="utf8",
        )
