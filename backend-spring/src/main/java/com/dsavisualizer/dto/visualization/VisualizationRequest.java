package com.dsavisualizer.dto.visualization;

import com.dsavisualizer.enums.RequestType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

/** What the frontend sends. Everything except the query is optional. */
public record VisualizationRequest(

        @NotBlank(message = "Query is required")
        @Size(min = 3, max = 2000, message = "Query must contain between 3 and 2000 characters")
        String query,

        // Defaults to ALGORITHM
        RequestType requestType,

        // Example input to animate, e.g. {"array": [5, 3, 8]}
        Map<String, Object> inputData,

        @Size(max = 50)
        @Pattern(regexp = "^[A-Za-z0-9+#. _-]+$", message = "Invalid visualization library")
        String preferredLibrary,

        @Size(max = 50)
        @Pattern(regexp = "^[A-Za-z0-9+#. _-]+$", message = "Invalid output language")
        String outputLanguage,

        // Approach and complexity analysis; defaults to true
        Boolean includeExplanation,

        // Defaults to true
        Boolean includePseudocode

) {}
