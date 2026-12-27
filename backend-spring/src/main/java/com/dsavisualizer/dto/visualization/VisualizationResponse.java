package com.dsavisualizer.dto.visualization;

import com.dsavisualizer.dto.node.GeneratedArtifact;

/** What the frontend receives. */
public record VisualizationResponse(

        // Null only if the generated content could not be stored
        Long artifactId,
        Long learningHistoryId,

        // True when served from the database without calling the AI
        boolean cached,
        GeneratedArtifact artifact

) {}
