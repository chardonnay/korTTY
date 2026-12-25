async function openReplay() {
    const screen = document.querySelector("#screen");
    const viewport = document.querySelector("#viewport");
    const player = document.querySelector("main");
    const fullscreen = document.querySelector("#fullscreen");
    const german = navigator.language.startsWith("de");
    function fitScreen() {
        const scale = Math.min(viewport.clientWidth / screen.offsetWidth, viewport.clientHeight / screen.offsetHeight);
        screen.style.transform = "scale(" + scale + ")";
    }
    const observer = new ResizeObserver(fitScreen);
    observer.observe(viewport);
    observer.observe(screen);
    function updateFullscreen() {
        fullscreen.textContent = document.fullscreenElement
            ? (german ? "Vollbild beenden" : "Exit full screen")
            : (german ? "Vollbild" : "Full screen");
    }
    fullscreen.hidden = !document.fullscreenEnabled;
    fullscreen.onclick = async () => {
        if (document.fullscreenElement) {
            await document.exitFullscreen();
        } else {
            await player.requestFullscreen();
        }
    };
    document.addEventListener("fullscreenchange", updateFullscreen);
    updateFullscreen();
    const payload = document.querySelector("#replay");
    const bytes = Uint8Array.from(atob(payload.textContent.trim()), c => c.charCodeAt(0));
    payload.remove();
    const stream = new Blob([bytes]).stream().pipeThrough(new DecompressionStream("gzip"));
    const frames = await new Response(stream).json();
    const ends = frames.map(frame => frame[0]);

    function render(content) {
        if (typeof content === "string") {
            screen.textContent = content;
            return;
        }
        const fragment = document.createDocumentFragment();
        let line = 0, column = 0;
        for (const [row, col, text, foreground, background, bold] of content) {
            if (row > line) {
                fragment.append("\n".repeat(row - line));
                line = row;
                column = 0;
            }
            if (col > column) fragment.append(" ".repeat(col - column));
            const span = document.createElement("span");
            span.textContent = text;
            if (/^#[0-9a-f]{6}$/i.test(foreground)) span.style.color = foreground;
            if (/^#[0-9a-f]{6}$/i.test(background)) span.style.backgroundColor = background;
            if (bold) span.style.fontWeight = "bold";
            fragment.append(span);
            column = col + Array.from(text).length;
        }
        screen.replaceChildren(fragment);
    }
    const duration = ends.at(-1);
    const skip = document.querySelector("#skip");
    const hold = Number(skip.dataset.hold);
    let holdStart = 0;
    if (navigator.language.startsWith("de")) skip.nextElementSibling.textContent = "Pausen überspringen";
    skip.onchange = () => { holdStart = position; };
    const seek = document.querySelector("#seek");
    const play = document.querySelector("#play");
    const speed = document.querySelector("select");
    const time = document.querySelector("output");
    let position = 0, limit = duration, index = -1, running = false, previous = 0;
    seek.max = duration;
    function clock(seconds) {
        return Math.floor(seconds / 60) + ":" + String(Math.floor(seconds % 60)).padStart(2, "0");
    }
    function show(seconds) {
        position = Math.min(duration, Math.max(0, seconds));
        let low = 0, high = frames.length - 1;
        while (low < high) {
            const mid = Math.floor((low + high) / 2);
            if (ends[mid] <= position) low = mid + 1;
            else high = mid;
        }
        if (index !== low) {
            holdStart = position;
            index = low;
            render(frames[index][1]);
        }
        seek.value = position;
        time.textContent = clock(position) + " / " + clock(duration);
    }
    function pause() {
        running = false;
        play.textContent = "▶";
    }
    function tick(now) {
        if (!running) return;
        let next = position + (now - previous) / 1000 * parseFloat(speed.value);
        if (skip.checked && next - holdStart >= hold) {
            next = Math.max(next, ends[index]);
        }
        previous = now;
        if (next >= limit) {
            show(limit < duration ? Math.max(0, limit - 0.000001) : duration);
            limit = duration;
            pause();
        } else {
            show(next);
            requestAnimationFrame(tick);
        }
    }
    function start() {
        if (position >= duration) {
            show(0);
            holdStart = 0;
        }
        previous = performance.now();
        if (!running) requestAnimationFrame(tick);
        running = true;
        play.textContent = "Ⅱ";
    }
    screen.addEventListener("pointerdown", pause);
    play.onclick = () => running ? pause() : start();
    document.querySelector("#reset").onclick = () => {
        pause();
        limit = duration;
        show(0);
        holdStart = 0;
    };
    seek.oninput = () => {
        limit = duration;
        previous = performance.now();
        show(Number(seek.value));
        holdStart = position;
    };
    for (const button of document.querySelectorAll("nav button")) {
        const begin = Number(button.dataset.start);
        const end = Number(button.dataset.stop);
        button.textContent = clock(begin) + " – " + clock(end) + "  " + button.textContent;
        button.onclick = () => {
            limit = end;
            show(begin);
            holdStart = begin;
            start();
        };
    }
    show(0);
}
openReplay().catch(error => {
    document.querySelector("#screen").textContent = error.message;
});
