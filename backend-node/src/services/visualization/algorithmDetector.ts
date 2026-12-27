import { AlgorithmProfile } from "../../types/algorithm";

const UNSORTED = { array: [5, 3, 8, 1, 9, 2] };
const GRAPH = {
  nodes: ["A", "B", "C", "D", "E"],
  edges: [["A", "B"], ["A", "C"], ["B", "D"], ["C", "D"], ["D", "E"]],
  start: "A",
};
const WEIGHTED_GRAPH = {
  nodes: ["A", "B", "C", "D", "E"],
  edges: [["A", "B", 4], ["A", "C", 1], ["C", "B", 2], ["B", "D", 5], ["C", "D", 8], ["D", "E", 3]],
  start: "A",
};
const TREE = { values: [50, 30, 70, 20, 40, 60, 80] };

// First match wins, so specific names come before general ones
const PROFILES: [RegExp, AlgorithmProfile][] = [
  [/binary\s+search\s+tree|\bbst\b/i, { name: "Binary Search Tree", kind: "tree", defaultInput: TREE }],
  [/binary\s+search/i, { name: "Binary Search", kind: "array", defaultInput: { array: [2, 5, 8, 12, 16, 23, 38, 56], target: 23 } }],
  [/linear\s+search/i, { name: "Linear Search", kind: "array", defaultInput: { array: [5, 3, 8, 1, 9], target: 8 } }],
  [/(heap)\s*sort/i, { name: "Heap Sort", kind: "tree", defaultInput: UNSORTED }],
  [/topological/i, { name: "Topological Sort", kind: "graph", defaultInput: { nodes: GRAPH.nodes, edges: GRAPH.edges } }],
  [/\bsort(ing|ed)?\b|(quick|merge|bubble)sort/i, { name: "Sorting", kind: "array", defaultInput: UNSORTED }],
  [/two\s+pointers?|sliding\s+window|kadane/i, { name: "Array Scan", kind: "array", defaultInput: { array: [2, -1, 3, 4, -5, 6] } }],
  [/dijkstra|bellman|kruskal|\bprim'?s?\b|shortest\s+path/i, { name: "Weighted Graph", kind: "graph", defaultInput: WEIGHTED_GRAPH }],
  [/\bbfs\b|breadth[\s-]+first/i, { name: "Breadth-First Search", kind: "graph", defaultInput: GRAPH }],
  [/\bdfs\b|depth[\s-]+first/i, { name: "Depth-First Search", kind: "graph", defaultInput: GRAPH }],
  [/linked\s*list/i, { name: "Linked List", kind: "linked-list", defaultInput: { values: [1, 2, 3, 4, 5] } }],
  [/\bheap\b|priority\s+queue/i, { name: "Heap", kind: "tree", defaultInput: UNSORTED }],
  [/\btrees?\b|\btrie\b/i, { name: "Tree", kind: "tree", defaultInput: TREE }],
  [/\bstack\b|parenthes[ei]s/i, { name: "Stack", kind: "stack", defaultInput: {} }],
  [/\bqueue\b/i, { name: "Queue", kind: "queue", defaultInput: {} }],
  [/knapsack|n[\s-]?queens|\blcs\b|edit\s+distance|dynamic\s+programming|subsequence/i, { name: "Table", kind: "grid", defaultInput: {} }],
  [/\bgraphs?\b/i, { name: "Graph", kind: "graph", defaultInput: GRAPH }],
  [/\barrays?\b/i, { name: "Array", kind: "array", defaultInput: UNSORTED }],
];

const GENERIC: AlgorithmProfile = { name: "Algorithm", kind: "generic", defaultInput: {} };

/** Recognises common algorithms by name. Unknown ones still work, with less guidance for the AI. */
export function detectAlgorithm(query: string): AlgorithmProfile {
  return PROFILES.find(([pattern]) => pattern.test(query))?.[1] ?? GENERIC;
}
