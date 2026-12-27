"""Check the rendered bounds of SVG labels and connector paths in Chrome."""
from pathlib import Path
import sys

CHECK = """() => {
 const svg = document.documentElement, issues = []
 if(svg.localName !== 'svg') return ['invalid SVG']
 const {width,height} = svg.viewBox.baseVal
 const all = selector => [...svg.querySelectorAll(selector)].filter(e=>!e.closest('defs'))
 const bounds = e => {
   const b = e.getBBox(), m = svg.getScreenCTM().inverse().multiply(e.getScreenCTM())
   return {x:m.a*b.x+m.e,y:m.d*b.y+m.f,r:m.a*(b.x+b.width)+m.e,b:m.d*(b.y+b.height)+m.f,
           name:e.textContent.slice(0,26)}
 }
 const labels = all('text').map(bounds), boxes = all('rect').map(bounds)
 for (const [i,t] of labels.entries()) {
   if(t.x<0 || t.r>width || t.y<0 || t.b>height) issues.push('clipped '+t.name)
   for(const u of labels.slice(i+1))
     if(t.r>u.x && t.x<u.r && t.y<u.b-1 && t.b>u.y+1) issues.push(t.name+' overlaps '+u.name)
   for(const b of boxes)
     if(t.r>b.x && t.x<b.r && t.y<b.b && t.b>b.y &&
       (t.x<b.x || t.r>b.r || t.y<b.y || t.b>b.b)) issues.push(t.name+' crosses box '+b.x+','+b.y)
 }
 for(const p of all('path,line,polyline')) {
   const d = p.getAttribute('d') || p.localName
   if(getComputedStyle(p).markerEnd==='none' && !p.matches('.dash,.loop')) continue
   if(/[cqsta]/i.test(d)) issues.push('curved '+d)
   const m=svg.getScreenCTM().inverse().multiply(p.getScreenCTM())
   const length=p.getTotalLength()
   for(let i=0;i<=length;i++) {
     const {x,y}=p.getPointAtLength(i).matrixTransform(m)
     const t=labels.find(t=>x>t.x-2 && x<t.r+2 && y>t.y-2 && y<t.b+2)
     if(t){issues.push(d+' touches '+t.name);break}
   }
 }
 return issues
}"""


def audit_diagrams(page, root):
    errors = []
    paths = sorted(root.rglob("*.svg"))
    if not paths:
        raise AssertionError("Missing diagrams")
    for path in paths:
        page.goto(path.resolve().as_uri())
        for issue in page.evaluate(CHECK):
            errors.append(f"{path.relative_to(root)}: {issue}")
    if errors:
        raise AssertionError("\n".join(errors))
    print(f"Checked {len(paths)} SVG diagrams")


if __name__ == "__main__":
    from playwright.sync_api import sync_playwright
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="chrome")
        root = Path(sys.argv[1]) / "assets/diagrams" if len(sys.argv)>1 else Path("app-docs/diagrams")
        if len(sys.argv)>1:
            for svg in root.glob("*.svg"):
                if not (root / "light" / svg.name).is_file():
                    raise AssertionError(f"Missing light variant for {svg.name}")
        audit_diagrams(browser.new_page(), root)
        browser.close()
