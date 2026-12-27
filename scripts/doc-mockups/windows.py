"""Windows Installer artwork and layout checked against the native MSI preview."""


def render(ready):
    parts = [
        """<defs><clipPath id="window"><rect x="1" y="1" width="616" height="488" rx="9"/></clipPath><linearGradient id="glass" x2="0" y2="100%"><stop stop-color="#b0e8fa"/><stop offset="1" stop-color="#166486"/></linearGradient><linearGradient id="face" x2="0" y2="100%"><stop stop-color="#fff"/><stop offset="1" stop-color="#fafafa"/></linearGradient></defs>
<rect width="618" height="490" fill="#34312f"/><g clip-path="url(#window)"><rect width="618" height="490" fill="#efefef"/><rect width="618" height="39" fill="#f9f1ef"/>
<rect x="13" y="11" width="17" height="13" rx="1" fill="url(#glass)" stroke="#73a5bd"/><path d="M22 25h8v3h-9z" fill="#888"/><circle cx="16" cy="21" r="5.4" fill="#d2d7d9" stroke="#96999d"/><circle cx="16" cy="21" r="2" fill="#666"/><path d="M16 16l2 3 2-1M12 23l2-1 2 4" fill="white"/>
<text font-family="Segoe UI, sans-serif" font-size="15" x="37" y="25" fill="#191919" textLength="89" lengthAdjust="spacingAndGlyphs">korTTY Setup</text>
<path stroke="#222" d="M464 19.5h12M581.5 14l11 11m0-11l-11 11"/><rect x="522.5" y="14.5" width="11" height="11" rx="1" stroke="#c3bfbe" fill="none"/>"""
    ]
    add = parts.append

    def label(x, y, w, t, size=13.33, bold=400, color="#171717"):
        add(
            f'<text font-family="Tahoma,Arial,sans-serif" font-size="{size}" font-weight="{bold}" fill="{color}" x="{x}" y="{y}" textLength="{w}" lengthAdjust="spacingAndGlyphs">{t}</text>'
        )

    def button(x, w, t, start, tw, on=False):
        disabled = t == "Back" and not ready
        add(
            f'<rect x="{x}" y="446" width="{w}" height="24" rx="4" fill="{"#f9f9f9" if disabled else "url(#face)"}" stroke="{"#0078d4" if on else "#e5e5e5" if disabled else "#c6c6c6"}" stroke-width="{1.4 if on else 1}"/>'
        )
        label(start, 462, tw, t, color="#939393" if disabled else "#151515")

    if not ready:
        add(
            '<image x="1" y="39" width="616" height="390" preserveAspectRatio="none" href="__ui__/Dialog.bmp"/>'
        )
        label(226, 91, 332, "Welcome to the korTTY Setup Wizard", 20)
        label(
            225,
            185,
            356,
            "The Setup Wizard will install korTTY on your computer. Click",
        )
        label(225, 202, 314, "Next to continue or Cancel to exit the Setup Wizard.")
        button(303, 88, "Back", 333, 27)
        button(395, 89, "Next", 424, 29, True)
    else:
        add(
            '<image x="1" y="39" width="616" height="72" preserveAspectRatio="none" href="__ui__/Banner.bmp"/><path d="M1 112h612" stroke="#ababab"/>'
        )
        label(26, 79, 177, "Ready to install korTTY", 15, 700)
        label(
            41,
            169,
            474,
            "Click Install to begin the installation. Click Back to review or change any of your",
        )
        label(41, 185, 307, "installation settings. Click Cancel to exit the wizard.")
        button(263, 89, "Back", 293, 27)
        button(355, 129, "Install", 410, 37, True)
        add(
            '<path fill="#126cbb" d="M400 448l9 3v6q0 5-9 10-9-5-9-10v-6z"/><path fill="#ffcc18" d="M400 448l9 3v6h-9v10q-9-5-9-10h9z"/>'
        )
    button(509, 89, "Cancel", 533, 40)
    add(
        '<path d="M1 429.5h612" stroke="#a2a2a2"/><path d="M1 430.5h612" stroke="white"/></g>'
    )
    return [618, 490, "".join(parts)]
