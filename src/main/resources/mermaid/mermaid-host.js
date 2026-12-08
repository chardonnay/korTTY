(function () {
  "use strict";

  const SVG_NS = "http://www.w3.org/2000/svg";
  const MAX_RASTER_PIXELS = 16 * 1024 * 1024;
  const MAX_MERMAID_TEXT_SIZE = 34 * 1024;
  const target = document.getElementById("render-target");

  // JavaFX 21 WebKit exposes CSSStyleSheet as a non-constructable host object. Mermaid 11.16
  // uses a detached sheet only as a small CSS string builder, so provide that subset when the
  // constructable-stylesheet API is absent. Nothing is adopted into the document from this shim.
  try {
    new CSSStyleSheet();
  } catch (error) {
    class DetachedStyleSheet {
      constructor() {
        this.cssRules = [];
      }

      insertRule(rule, index) {
        const offset = Number.isInteger(index) ? index : this.cssRules.length;
        this.cssRules.splice(offset, 0, { cssText: String(rule) });
        return offset;
      }

      replaceSync(css) {
        this.cssRules = [{ cssText: String(css) }];
      }
    }
    globalThis.CSSStyleSheet = DetachedStyleSheet;
  }

  function api() {
    const namespace = globalThis.__esbuild_esm_mermaid_nm;
    const instance = globalThis.mermaid
      || (namespace && namespace.mermaid && namespace.mermaid.default);
    if (!instance) throw new Error("Bundled Mermaid API did not initialize.");
    return instance;
  }

  function config(dark, background) {
    const bg = background || (dark ? "#111827" : "#FFFFFF");
    return {
      startOnLoad: false,
      securityLevel: "strict",
      deterministicIds: true,
      deterministicIDSeed: "kortty-mermaid",
      htmlLabels: false,
      suppressErrorRendering: true,
      // The Java boundary enforces 32 KiB on caller input. The small fixed allowance is for the
      // four trusted semantic class definitions appended to generated korTTY flowcharts.
      maxTextSize: MAX_MERMAID_TEXT_SIZE,
      maxEdges: 300,
      secure: [
        "secure", "securityLevel", "startOnLoad", "maxTextSize", "maxEdges",
        "htmlLabels", "deterministicIds", "deterministicIDSeed", "dompurifyConfig"
      ],
      theme: dark ? "dark" : "base",
      themeVariables: {
        background: bg,
        mainBkg: bg,
        fontFamily: "Arial, Helvetica, sans-serif"
      },
      flowchart: { useMaxWidth: false, htmlLabels: false }
    };
  }

  function usefulError(error) {
    if (!error) return "Mermaid rendering failed.";
    const message = error.str || error.message || String(error);
    return String(message).replace(/\s+/g, " ").trim().slice(0, 1000);
  }

  function sanitizeCssText(css) {
    return String(css || "")
      .replace(/@import[^;{}]*(?:;|$)/gi, "")
      .replace(/url\s*\(([^)]*)\)/gi, function (match, rawValue) {
        const trimmed = String(rawValue || "").trim();
        const unquoted = trimmed.replace(/^(['"])(.*)\1$/, "$2").trim();
        return unquoted.startsWith("#") ? "url(" + trimmed + ")" : "none";
      });
  }

  function removeUnsafeSvgContent(svg) {
    svg.querySelectorAll("script,foreignObject,image,iframe,object,embed,a").forEach(node => node.remove());
    svg.querySelectorAll("style").forEach(node => {
      node.textContent = sanitizeCssText(node.textContent);
    });
    svg.querySelectorAll("[style]").forEach(node => {
      const sanitized = sanitizeCssText(node.getAttribute("style"));
      if (sanitized.trim()) node.setAttribute("style", sanitized);
      else node.removeAttribute("style");
    });
    svg.querySelectorAll("*").forEach(node => {
      Array.from(node.attributes || []).forEach(attribute => {
        const name = attribute.name.toLowerCase();
        const value = attribute.value || "";
        if (name.startsWith("on") || name === "src" || name === "srcset" || name === "poster"
            || ((name === "href" || name === "xlink:href") && !value.trim().startsWith("#"))) {
          node.removeAttribute(attribute.name);
        }
      });
    });
  }

  /**
   * Mermaid caps the root SVG with an inline `max-width` for every diagram family whose
   * `useMaxWidth` option is on - every family except the flowchart, which `config` turns it off
   * for. That inline cap beats the host page's `width: 100%`, so a sequence, class, state or ER
   * diagram would keep its natural size however large the viewport or the chosen zoom is. The
   * viewBox carries the aspect ratio, so sizing is the container's business alone.
   */
  function clearRootSizeStyles(svg) {
    if (svg.style && typeof svg.style.removeProperty === "function") {
      ["max-width", "max-height", "min-width", "min-height", "width", "height"]
        .forEach(property => svg.style.removeProperty(property));
    }
    if (!String(svg.getAttribute("style") || "").trim()) svg.removeAttribute("style");
  }

  function dimensions(svg) {
    const viewBox = svg.viewBox && svg.viewBox.baseVal;
    let x = viewBox && Number.isFinite(viewBox.x) ? viewBox.x : 0;
    let y = viewBox && Number.isFinite(viewBox.y) ? viewBox.y : 0;
    let width = viewBox && viewBox.width > 0 ? viewBox.width : 0;
    let height = viewBox && viewBox.height > 0 ? viewBox.height : 0;
    if (width <= 0 || height <= 0) {
      const box = svg.getBBox();
      x = box.x;
      y = box.y;
      width = Math.max(1, box.width);
      height = Math.max(1, box.height);
      svg.setAttribute("viewBox", [x, y, width, height].join(" "));
    }
    clearRootSizeStyles(svg);
    svg.setAttribute("width", String(width));
    svg.setAttribute("height", String(height));
    svg.setAttribute("xmlns", SVG_NS);
    return { x, y, width, height };
  }

  function insertBackground(svg, box, color) {
    const rect = document.createElementNS(SVG_NS, "rect");
    rect.setAttribute("data-kortty-background", "true");
    rect.setAttribute("x", String(box.x));
    rect.setAttribute("y", String(box.y));
    rect.setAttribute("width", String(box.width));
    rect.setAttribute("height", String(box.height));
    rect.setAttribute("fill", color || "#FFFFFF");
    svg.insertBefore(rect, svg.firstChild);
  }

  function sourceNodeId(node) {
    const dataId = node.getAttribute("data-id");
    if (dataId) return dataId;
    const id = node.getAttribute("id") || "";
    const match = /(?:^|-)flowchart-(.+)-\d+$/.exec(id);
    return match ? match[1] : id;
  }

  function nodeBounds(svg, viewBox) {
    return Array.from(svg.querySelectorAll("g.node")).map(node => {
      const box = node.getBBox();
      let matrix = node.getCTM();
      const rootMatrix = svg.getCTM();
      if (matrix && rootMatrix && typeof rootMatrix.inverse === "function"
          && typeof rootMatrix.multiply === "function") {
        matrix = rootMatrix.inverse().multiply(matrix);
      }
      const corners = [
        [box.x, box.y],
        [box.x + box.width, box.y],
        [box.x, box.y + box.height],
        [box.x + box.width, box.y + box.height]
      ].map(point => matrix ? {
        x: matrix.a * point[0] + matrix.c * point[1] + matrix.e,
        y: matrix.b * point[0] + matrix.d * point[1] + matrix.f
      } : { x: point[0], y: point[1] });
      const minX = Math.min.apply(null, corners.map(point => point.x));
      const maxX = Math.max.apply(null, corners.map(point => point.x));
      const minY = Math.min.apply(null, corners.map(point => point.y));
      const maxY = Math.max.apply(null, corners.map(point => point.y));
      return {
        nodeId: sourceNodeId(node),
        label: String(node.textContent || "").replace(/\s+/g, " ").trim(),
        x: minX - viewBox.x,
        y: minY - viewBox.y,
        width: maxX - minX,
        height: maxY - minY
      };
    }).filter(item => item.nodeId && item.width > 0 && item.height > 0);
  }

  // `rasterScale` is the caller's canvas pixels per SVG unit (2 for print-sharp report exports).
  // The 16-megapixel cap applies to the scaled canvas, so a large diagram at 2x is scaled back
  // exactly as far as it needs to be and no further.
  function rasterize(svgText, width, height, rasterScale) {
    return new Promise((resolve, reject) => {
      const requested = Number.isFinite(rasterScale) && rasterScale > 0 ? rasterScale : 1;
      const pixels = Math.max(1, width * height * requested * requested);
      const scale = requested * (pixels > MAX_RASTER_PIXELS ? Math.sqrt(MAX_RASTER_PIXELS / pixels) : 1);
      const rasterWidth = Math.max(1, Math.round(width * scale));
      const rasterHeight = Math.max(1, Math.round(height * scale));
      const image = new Image();
      image.onload = function () {
        try {
          const canvas = document.createElement("canvas");
          canvas.width = rasterWidth;
          canvas.height = rasterHeight;
          const context = canvas.getContext("2d");
          context.drawImage(image, 0, 0, rasterWidth, rasterHeight);
          resolve(canvas.toDataURL("image/png").replace(/^data:image\/png;base64,/, ""));
        } catch (error) {
          reject(error);
        }
      };
      image.onerror = reject;
      image.src = "data:image/svg+xml;base64," + btoa(unescape(encodeURIComponent(svgText)));
    });
  }

  function parse(callback, source) {
    Promise.resolve().then(() => {
      const renderer = api();
      renderer.initialize(config(false, "#FFFFFF"));
      return renderer.parse(source, { suppressErrors: false });
    }).then(
      parsed => callback.parseSucceeded(parsed && parsed.diagramType ? parsed.diagramType : ""),
      error => callback.requestFailed(usefulError(error)));
  }

  function render(callback, requestId, source, dark, background, includePng, rasterScale) {
    // Keep correlation in Java. The request ID here only names Mermaid's temporary SVG.
    const renderId = "kortty-mermaid-" + requestId;
    Promise.resolve().then(() => {
      const renderer = api();
      renderer.initialize(config(Boolean(dark), background));
      return renderer.parse(source, { suppressErrors: false })
        .then(() => renderer.render(renderId, source));
    }).then(rendered => {
      target.innerHTML = rendered.svg;
      const svg = target.querySelector("svg");
      if (!svg) throw new Error("Mermaid did not produce an SVG document.");
      removeUnsafeSvgContent(svg);
      const box = dimensions(svg);
      insertBackground(svg, box, background || (dark ? "#111827" : "#FFFFFF"));
      const bounds = nodeBounds(svg, box);
      const svgText = new XMLSerializer().serializeToString(svg);
      const png = includePng ? rasterize(svgText, box.width, box.height, rasterScale) : Promise.resolve("");
      return png.then(image => ({ svgText, image, box, bounds }));
    }).finally(() => target.replaceChildren()).then(
      result => callback.renderSucceeded(
        result.svgText, result.image, result.box.width, result.box.height, JSON.stringify(result.bounds)),
      error => callback.requestFailed(usefulError(error)));
  }

  window.korttyMermaid = { parse, render };
}());
