package com.dsavisualizer.dto.node;

/** Error envelope of the Node AI service (see backend-node errorHandler.ts). */
public record NodeErrorResponse(boolean success, String requestId, Error error) {

    public record Error(String code, String message) {}
}
