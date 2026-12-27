export type VisualKind = "array" | "graph" | "tree" | "linked-list" | "stack" | "queue" | "grid" | "generic";

/** What we know about an algorithm before asking the AI. */
export interface AlgorithmProfile {
  name: string;
  kind: VisualKind;
  /** Example to animate when the user did not give one. Empty: the script picks its own. */
  defaultInput: Record<string, unknown>;
}
