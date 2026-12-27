import { Request, Response, NextFunction } from "express";
import { BuildVisualizationSchema } from "../schemas/visualizationSchema";
import { SUPPORTED_LIBRARIES } from "../services/visualization/visualizationRegistry";
import { createVisualizationPage } from "../services/visualization/visualizationService";

/** GET /api/v1/visualizations/libraries */
export function listLibraries(_req: Request, res: Response): void {
  res.json({ success: true, libraries: SUPPORTED_LIBRARIES });
}

/**
 * POST /api/v1/visualizations/build
 * Builds a page from an existing script without calling the AI,
 * for example to replay the same algorithm with different input.
 */
export function buildVisualization(req: Request, res: Response, next: NextFunction): void {
  try {
    const visualization = BuildVisualizationSchema.parse(req.body);
    res.json({ success: true, html: createVisualizationPage(visualization) });
  } catch (err) {
    next(err); // errorHandler turns validation errors into a 400
  }
}
