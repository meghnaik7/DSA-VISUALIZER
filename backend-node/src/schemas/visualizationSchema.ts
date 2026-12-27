import { z } from "zod";
import { getLibrary, SUPPORTED_LIBRARIES } from "../services/visualization/visualizationRegistry";

export const UNSUPPORTED_LIBRARY_MESSAGE = `must be one of: ${SUPPORTED_LIBRARIES.join(", ")}`;

export const BuildVisualizationSchema = z.object({
  library: z
    .string()
    .refine((name) => getLibrary(name) !== undefined, { message: UNSUPPORTED_LIBRARY_MESSAGE }),
  code: z.string().min(1).max(50_000),
  inputData: z.record(z.unknown()).default({}),
});
