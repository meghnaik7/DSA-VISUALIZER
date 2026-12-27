package com.dsavisualizer.dto.node;

import com.dsavisualizer.enums.RequestType;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * Body of POST /api/v1/ai/generate on the Node AI service.
 * Mirrors backend-node/src/schemas/aiRequestSchema.ts.
 * Nulls are omitted because the Zod schema accepts a missing inputData but not null.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NodeGenerationRequest(

        String requestId,
        RequestType requestType,
        String query,
        Map<String, Object> inputData,
        Requirements requirements,
        String visualizationLibrary,
        String outputLanguage

) {

    public record Requirements(
            boolean approach,
            boolean pseudocode,
            boolean sourceCode,
            boolean timeComplexity,
            boolean spaceComplexity,
            boolean visualizationScript) {}
}
