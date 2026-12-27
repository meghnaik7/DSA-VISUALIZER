import { z } from "zod";
import { getLibrary } from "../services/visualization/visualizationRegistry";
import { UNSUPPORTED_LIBRARY_MESSAGE } from "./visualizationSchema";

export const RequirementFlagsSchema = z.object({
  approach: z.boolean(),
  pseudocode: z.boolean(),
  sourceCode: z.boolean(),
  timeComplexity: z.boolean(),
  spaceComplexity: z.boolean(),
  visualizationScript: z.boolean(),
});

export const AIGenerationRequestSchema = z
  .object({
    requestId: z.string().optional(),
    requestType: z.enum(["ALGORITHM", "PROBLEM"]),
    query: z.string().min(3).max(2000),
    // Example input to animate, e.g. { "array": [5, 3, 8] }
    inputData: z
      .record(z.unknown())
      .refine((d) => JSON.stringify(d).length <= 4000, {
        message: "inputData must not exceed 4000 characters of JSON",
      })
      .optional(),
    requirements: RequirementFlagsSchema,
    visualizationLibrary: z.string().min(1).max(100),
    outputLanguage: z.string().min(1).max(50),
  })
  .refine(
    (data) => Object.values(data.requirements).some(Boolean),
    { message: "At least one requirement flag must be true", path: ["requirements"] }
  )
  .refine(
    (data) =>
      !data.requirements.visualizationScript || getLibrary(data.visualizationLibrary) !== undefined,
    { message: UNSUPPORTED_LIBRARY_MESSAGE, path: ["visualizationLibrary"] }
  );

export type ValidatedAIRequest = z.infer<typeof AIGenerationRequestSchema>;
