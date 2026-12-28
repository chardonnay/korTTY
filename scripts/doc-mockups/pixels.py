"""Compare screenshots using the same browser that renders the guide."""

import base64


def screenshot_error(page, screenshot):
    """Mean absolute RGB error against the current reference."""
    return evaluate_pixels(page, screenshot, """
        const photo = document.getElementById('photo')
        const {naturalWidth: w, naturalHeight: h} = photo
        if (image.naturalWidth !== w || image.naturalHeight !== h)
            throw new Error('Screenshot dimensions differ from reference')
        const a = pixels(photo, w, h), b = pixels(image, w, h)
        let sum = 0
        for (let i = 0; i < a.length; i += 4)
            sum += Math.abs(a[i]-b[i]) + Math.abs(a[i+1]-b[i+1]) + Math.abs(a[i+2]-b[i+2])
        return sum / (w*h*3)
    """)


def is_blank(page, screenshot):
    return evaluate_pixels(page, screenshot, """
        const data = pixels(image, 128, 96)
        const counts = new Map()
        for (const color of new Uint32Array(data.buffer)) {
            const count = (counts.get(color) || 0) + 1
            if (count > 128 * 96 * 0.98) return true
            counts.set(color, count)
        }
        return false
    """)


def evaluate_pixels(page, screenshot, operation):
    return page.evaluate(
        """async source => {
            const image = new Image()
            image.src = source
            await image.decode()
            function pixels(source, w, h) {
                const ctx = new OffscreenCanvas(w, h).getContext('2d')
                ctx.imageSmoothingQuality = 'high'
                ctx.drawImage(source, 0, 0, w, h)
                return ctx.getImageData(0, 0, w, h).data
            }
        """ + operation + "}",
        "data:image/png;base64," + base64.b64encode(screenshot).decode("ascii"),
    )
