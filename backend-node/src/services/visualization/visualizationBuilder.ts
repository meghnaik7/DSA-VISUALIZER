import { VisualizationInput } from "../../types/visualization";
import { getLibrary } from "./visualizationRegistry";

/** Runs in the browser, after the generated script. Provides the playback controls. */
const PLAYER = `
(function () {
  var $ = function (id) { return document.getElementById(id); };
  var viz, index = 0, timer = null;

  function fail(err) {
    stop();
    $("text").textContent = "Visualization error: " + (err && err.message ? err.message : err);
    $("text").className = "error";
  }
  function stop() {
    clearInterval(timer);
    timer = null;
    $("play").textContent = "Play";
  }
  function show(i) {
    try {
      index = Math.max(0, Math.min(i, viz.steps.length - 1));
      viz.render(index);
      $("text").textContent = viz.steps[index].description;
      $("count").textContent = (index + 1) + " / " + viz.steps.length;
      if (index === viz.steps.length - 1) stop();
    } catch (err) { fail(err); }
  }
  function play() {
    if (index === viz.steps.length - 1) show(0);
    clearInterval(timer);
    timer = setInterval(function () { show(index + 1); }, Number($("speed").value));
    $("play").textContent = "Pause";
  }

  try {
    if (typeof createVisualization !== "function") throw new Error("the script did not load");
    viz = createVisualization({ container: $("stage"), input: INPUT, width: 800, height: 400 });
    if (!viz || typeof viz.render !== "function" || !Array.isArray(viz.steps) || !viz.steps.length) {
      throw new Error("the script returned no steps");
    }
    $("play").onclick = function () { timer ? stop() : play(); };
    $("prev").onclick = function () { stop(); show(index - 1); };
    $("next").onclick = function () { stop(); show(index + 1); };
    $("reset").onclick = function () { stop(); show(0); };
    $("speed").onchange = function () { if (timer) play(); };
    show(0);
  } catch (err) { fail(err); }
})();`;

/**
 * Wraps a generated script into a complete HTML page.
 * Show it with <iframe sandbox="allow-scripts" srcdoc="...">, never directly in the app's page.
 */
export function buildVisualizationHtml({ library, code, inputData }: VisualizationInput): string {
  const cdnUrl = getLibrary(library)?.cdnUrl;
  const csp = [
    "default-src 'none'",
    `script-src 'unsafe-inline'${cdnUrl ? ` ${cdnUrl}` : ""}`,
    "style-src 'unsafe-inline'",
    "img-src data:",
  ].join("; ");

  return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="${csp}">
<title>Visualization</title>
<style>
  body { margin: 0; padding: 12px; font: 15px system-ui, sans-serif; color: #1f2937; background: #fff; }
  #stage { width: 100%; max-width: 800px; min-height: 300px; margin: 0 auto; }
  #stage svg { max-width: 100%; height: auto; }
  #text { min-height: 2.6em; margin: 8px 0; text-align: center; }
  #text.error { color: #b91c1c; }
  #controls { display: flex; flex-wrap: wrap; gap: 8px; justify-content: center; align-items: center; }
  button, select { font: inherit; padding: 6px 12px; }
</style>
</head>
<body>
<div id="stage"></div>
<p id="text" aria-live="polite"></p>
<div id="controls">
  <button id="reset">Reset</button>
  <button id="prev">Previous</button>
  <button id="play">Play</button>
  <button id="next">Next</button>
  <span id="count"></span>
  <select id="speed" aria-label="Speed">
    <option value="2000">Slow</option>
    <option value="1200" selected>Normal</option>
    <option value="500">Fast</option>
  </select>
</div>
${cdnUrl ? `<script src="${cdnUrl}"></script>` : ""}
<script>var INPUT = ${JSON.stringify(inputData).replace(/</g, "\\u003c")};</script>
<script>
${escapeInlineScript(code)}
</script>
<script>${PLAYER}
</script>
</body>
</html>`;
}

/** Stops text inside the script from closing the surrounding <script> tag. */
function escapeInlineScript(code: string): string {
  return code.replace(/<\/(script)/gi, "<\\/$1").replace(/<!--/g, "<\\!--");
}
