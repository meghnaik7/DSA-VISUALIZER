import { VisualizationLibrary } from "../../types/visualization";

/**
 * Libraries a generated script may use. Each one must work from a single <script> tag;
 * anything needing a build step (React Flow, for example) cannot run here.
 */
const LIBRARIES: Record<string, VisualizationLibrary> = {
  d3: {
    cdnUrl: "https://cdn.jsdelivr.net/npm/d3@7.9.0/dist/d3.min.js",
    usage: "D3 version 7, available as the global `d3`. Draw with SVG.",
  },
  gsap: {
    cdnUrl: "https://cdn.jsdelivr.net/npm/gsap@3.12.5/dist/gsap.min.js",
    usage: "GSAP version 3, available as the global `gsap`. Animate SVG or HTML elements.",
  },
  vanilla: {
    usage: "No library: plain browser JavaScript with SVG or HTML elements.",
  },
};

export const SUPPORTED_LIBRARIES = Object.keys(LIBRARIES);

export function getLibrary(name: string): VisualizationLibrary | undefined {
  const key = name.toLowerCase();
  return Object.prototype.hasOwnProperty.call(LIBRARIES, key) ? LIBRARIES[key] : undefined;
}
