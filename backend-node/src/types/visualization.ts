export interface VisualizationLibrary {
  /** Script tag source; undefined for plain JavaScript. */
  cdnUrl?: string;
  /** Told to the AI. */
  usage: string;
}

export interface VisualizationInput {
  library: string;
  code: string;
  inputData: Record<string, unknown>;
}
