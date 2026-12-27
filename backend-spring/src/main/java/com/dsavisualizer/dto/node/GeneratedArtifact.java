package com.dsavisualizer.dto.node;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Content produced by the Node AI service. Sections that were not requested are null.
 * Mirrors GeneratedArtifact in backend-node/src/types/ai.ts.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GeneratedArtifact(

        Approach approach,
        String pseudocode,
        SourceCode sourceCode,
        Complexity timeComplexity,
        Complexity spaceComplexity,
        VisualizationScript visualizationScript

) {

    public record Approach(String title, String explanation) {}

    public record SourceCode(String language, String code) {}

    public record Complexity(String value, String explanation) {}

    /** html is a complete page: show it in an iframe with sandbox="allow-scripts". */
    public record VisualizationScript(String library, String language, String code, String html) {}
}
