"""Serialize the live JavaFX drawing order to scalable SVG, retaining canvas layers."""

import json
import re
import shutil
import struct
from html import escape as esc


def png_size(path):
    with path.open("rb") as stream:
        header = stream.read(24)
    if len(header) != 24 or header[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\x0dIHDR":
        raise ValueError(f"Invalid PNG header: {path}")
    return struct.unpack(">II", header[16:])


def num(x):
    return f"{round(x, 2):g}"


def paint(v):
    return v[:-2] if v.endswith("ff") and len(v) == 9 else v


def render(file, src, data):
    n = json.loads((src / (file + ".json")).read_text("utf8"))
    _, ww, hh = n[0]
    a = []
    W, H = png_size(src / (file + ".png"))
    dx, dy = (
        (18, 14)
        if file.startswith("command-palette")
        else (12, 4)
        if file.startswith("terminal-notifications")
        else (0, 0)
    )
    if dx:
        depth = 4 if dx == 18 else 8
        a.append(
            f'<rect width="{W}" height="{H}" fill="white"/><defs><filter id="shadow" x="-15%" y="-15%" width="130%" height="130%"><feGaussianBlur stdDeviation="{5 if dx == 18 else 4}"/></filter></defs><rect x="{dx}" y="{dy + depth}" width="{ww}" height="{hh}" rx="{8 if dx == 18 else 0}" fill="black" opacity=".38" filter="url(#shadow)"/><g transform="translate({dx} {dy})">'
        )
    if file.startswith("first-launch"):
        a.append(
            '<defs><linearGradient id="track" x1="0%" y1="0%" x2="0%" y2="100%"><stop stop-color="#ededed"/><stop offset=".45" stop-color="#fff"/><stop offset="1" stop-color="#ededed"/></linearGradient></defs>'
        )

    add = a.append
    clip = 0
    for row in n[1:]:
        k, *args = row
        if k in ("c", "id"):
            continue
        if k == "alpha":
            add(f'<g opacity="{num(args[0])}">')
            continue
        if k == "end":
            add("</g>")
            continue
        if k == "path":
            add(
                '<path fill-rule="evenodd" transform="matrix({})" d="{}" fill="{}" stroke="{}" stroke-width="{}" stroke-linecap="round" stroke-linejoin="round"/>'.format(
                    " ".join(map(num, args[:6])),
                    esc(args[6]),
                    paint(args[7]),
                    paint(args[8]),
                    num(args[9]),
                )
            )
            continue
        x, y, w, h, *extra = args
        if k == "clip":
            clip += 1
            add(
                f'<clipPath id="crop{clip}"><rect x="{num(x)}" y="{num(y)}" width="{num(max(w, 0))}" height="{num(max(h, 0))}"/></clipPath><g clip-path="url(#crop{clip})">'
            )
            continue
        if w <= 0 or h <= 0:
            continue
        if k == "i" and extra[0].startswith("paint"):
            if (
                file.startswith(
                    ("terminal-", "session-isolation", "ai-agent-designs", "snippets")
                )
                or file == "terminal"
            ):
                x, y = round(x, 2), round(y, 2)
            w, h = png_size(src / extra[0])
        if k == "b":
            if extra[0].endswith("00"):
                continue
            if extra[2] == "line" and h <= 3:
                add(
                    f'<rect x="{num(x)}" y="{num(y)}" width="{num(w)}" height="2" fill="{paint(extra[0])}"/>'
                )
                continue
            x += 0.5
            y += 0.5
            w = max(0, w - 1)
            h = max(0, h - 1)
        box = 'x="{}" y="{}" width="{}" height="{}"'.format(
            *tuple(map(num, [x, y, w, h]))
        )
        if k == "i":
            asset = extra[0]
            shutil.copy(src / asset, data / asset)
            add("<image " + box + ' href="__ui__/' + asset + '"/>')
        if k in ["r", "b"]:
            fill, rad, style = extra
            if style == "tab-header-background" and fill == "#cfcfcfff":
                if "headerFade" not in "".join(a):
                    add(
                        '<defs><linearGradient id="headerFade" x2="0" y2="100%"><stop stop-color="#cfcfcf"/><stop offset=".16" stop-color="#ddd"/></linearGradient></defs>'
                    )
                fill = "url(#headerFade)"
            if style == "text-input text-field" and fill == "#e8e8e8ff":
                add(
                    '<defs><linearGradient id="fieldLight" x2="0" y2="100%"><stop stop-color="#e8e8e8"/><stop offset=".18" stop-color="#fff"/></linearGradient></defs>'
                    if "fieldLight" not in "".join(a)
                    else ""
                )
                fill = "url(#fieldLight)"
            if file.startswith("ai-memory") and fill == "#2f855aff":
                add(
                    '<defs><linearGradient id="budget"><stop offset=".8" stop-color="#2f855a"/><stop offset=".8" stop-color="#b7791f"/></linearGradient></defs>'
                )
                fill = "url(#budget)"
            if style in ("thumb", "box", "toggle-button") and fill in (
                "#efefefff",
                "#fdfdfdff",
                "#b8b8b8ff",
            ):
                tone = {
                    "#efefefff": "#e0e0e0",
                    "#fdfdfdff": "#e7e7e7",
                    "#b8b8b8ff": "#d6d6d6",
                }[fill]
                gid = "tone" + tone[1:]
                if gid not in "".join(a):
                    add(
                        f'<defs><linearGradient id="{gid}" x2="0" y2="100%"><stop stop-color="{paint(fill)}"/><stop offset="1" stop-color="{tone}"/></linearGradient></defs>'
                    )
                fill = f"url(#{gid})"

            if style == "tab-close-button":
                add(
                    f'<path d="M{x + 4} {y + 5}l7 7m0 -7l-7 7" fill="none" stroke="{paint(fill)}" stroke-width="2"/>'
                )
                continue
            if style == "mark":
                continue
            if "arrow" in style and "button" not in style:
                if style == "increment-arrow":
                    pts = [(x, y + h), (x + w, y + h), (x + w / 2, y)]
                elif w > h:
                    pts = [(x, y), (x + w, y), (x + w / 2, y + h)]
                else:
                    pts = [(x, y + h * 0.2), (x + w, y + h / 2), (x, y + h * 0.8)]
                add(
                    '<polygon fill="'
                    + paint(fill)
                    + '" points="'
                    + " ".join(num(u) + "," + num(v) for u, v in pts)
                    + '"/>'
                )
                continue
            if style in ("radio", "dot"):
                rad = min(w, h) / 2
            if (
                style == "track"
                and file.startswith("first-launch")
                and fill == "#edededff"
            ):
                fill = "url(#track)"

            if style == "bar" and file == "first-launch-1":
                style = "strength"
            else:
                style = ""
            attrs = (
                'fill="' + paint(fill) + '"'
                if k == "r"
                else 'fill="none" stroke="' + paint(fill) + '"'
            )
            add(
                "<rect "
                + box
                + " "
                + attrs
                + ' rx="'
                + num(min(rad, w / 2, h / 2))
                + '"'
                + (' class="k-load"' if style else "")
                + "/>"
            )
        if k == "t":
            color, fs, weight, text, offset, fam, style = extra
            if text.startswith("Anonyme Nutzungsstatistiken"):
                text = text.replace("zu verbessern", "zu\nverbessern")
            if text.startswith("Freiwillig, anonym"):
                text = text.replace("→ Datenschutz", "\n→ Datenschutz")

            if (
                (file.startswith("jump-server") or file == "connections-2")
                and 245 < x < 913
                and 167 < y < 692
                and fs == 13
                and 17 < h < 18
                and w > 1
            ):
                fs *= h / 19
                offset *= h / 19
            lines = text.split("\n")
            for i, line in enumerate(lines):
                if not line:
                    continue
                width = (
                    ""
                    if w < 1 or len(lines) > 1 or w > len(line) * fs * 0.87
                    else f' textLength="{num(w)}" lengthAdjust="spacingAndGlyphs"'
                )
                cl = (
                    ' class="entry"'
                    if (
                        line
                        in (
                            "115200",
                            "df -h /",
                            "https://git.example/ops/team.git",
                            "30",
                            "Webserver und Monitoring",
                            "Web server and monitoring",
                        )
                        and file.endswith("-1")
                    )
                    or (line.startswith("●●") and file == "first-launch-1")
                    or (line == "sftp")
                    else ""
                )
                if fam == "Monospaced":
                    cl += ' font-family="Courier New,monospace"'
                if fam == "Noto Sans Mono":
                    cl += ' font-family="Noto Sans Mono,Consolas,monospace"'
                if "Italic" in weight:
                    cl += ' font-style="italic"'
                if any(v in line for v in ("✋", "⚡", "📌", "⚙", "✓")):
                    line = re.sub("([✋⚡📌⚙✓])", lambda m: m[0] + chr(65038), line)
                x = round(x)
                add(
                    '<text x="{}" y="{}" font-size="{}" font-weight="{}" fill="{}"{}{}>{}</text>'.format(
                        num(x),
                        num(y + offset + i * h / len(lines)),
                        num(fs),
                        700 if "Bold" in weight else 400,
                        paint(color),
                        width,
                        cl,
                        esc(line),
                    )
                )
        if k == "s":
            style = extra[0]
            if style == "mark" and any(
                v[0] == "r"
                and v[-1] == "mark"
                and abs(v[1] - x) < 0.1
                and abs(v[2] - y) < 1.2
                for v in n
            ):
                add(
                    f'<path d="M{x} {y + h * 0.5} l{w * 0.36} {h * 0.4} {w * 0.64} {-h * 0.82}" stroke="{("#303030" if file.startswith("first-launch") else "white")}" fill="none" stroke-width="1.7"/>'
                )
    if file.startswith("terminal-notifications"):
        if file.endswith("-1"):
            add(
                '<path d="M12 184 l4 5 6 -10" stroke="#edf0f5" stroke-width="1.7" fill="none"/>'
            )
        add(
            '<path d="M12 358 l4 5 6 -10" stroke="#575757" stroke-width="1.7" fill="none"/>'
        )
    if dx:
        add("</g>")
    return [W, H, "".join(a)], (dx, dy)
