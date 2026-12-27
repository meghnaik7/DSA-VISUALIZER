import vm from "vm";

const FORBIDDEN: [RegExp, string][] = [
  [/\b(fetch|XMLHttpRequest|WebSocket|EventSource|sendBeacon)\b/, "network access"],
  [/\b(localStorage|sessionStorage|indexedDB)\b|document\s*\.\s*cookie/, "browser storage"],
  [/\beval\s*\(|\bnew\s+Function\b/, "dynamic code"],
  [/\bimport\s*\(|^\s*(import|export)\s/m, "import/export"],
];

/**
 * Returns why a script cannot be used, or null when it is fine.
 * This catches broken output early. It is not the security boundary: that is the
 * sandboxed iframe plus the Content-Security-Policy in visualizationBuilder.
 */
export function findScriptProblem(code: string): string | null {
  for (const [pattern, reason] of FORBIDDEN) {
    if (pattern.test(code)) return `script uses ${reason}`;
  }
  if (!/\bcreateVisualization\b/.test(code)) {
    return "script does not define createVisualization";
  }
  try {
    new vm.Script(code); // compiles only, never runs it
  } catch (err) {
    return `script has a syntax error: ${(err as Error).message}`;
  }
  return null;
}
