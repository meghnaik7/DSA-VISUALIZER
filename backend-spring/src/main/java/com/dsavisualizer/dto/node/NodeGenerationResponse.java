package com.dsavisualizer.dto.node;

/** Successful response of the Node AI service. */
public record NodeGenerationResponse(

        boolean success,
        String requestId,
        GeneratedArtifact artifact,
        Metadata metadata

) {

    public record Metadata(
            String provider,
            String model,
            String promptVersion,
            String generatedAt) {}
}
