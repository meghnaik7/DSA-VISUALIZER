package com.dsavisualizer.client;

import com.dsavisualizer.dto.node.NodeErrorResponse;
import com.dsavisualizer.dto.node.NodeGenerationRequest;
import com.dsavisualizer.dto.node.NodeGenerationResponse;
import com.dsavisualizer.exception.AiServiceException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;

/**
 * The only class that talks to the Node AI service.
 * Does not retry: Node already retries the AI provider.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NodeAiClient {
    private static final String GENERATE_PATH = "/api/v1/ai/generate";

    private final RestClient nodeAiRestClient;

    public NodeGenerationResponse generate(NodeGenerationRequest request) {
        try {
            NodeGenerationResponse response = nodeAiRestClient.post()
                    .uri(GENERATE_PATH)
                    .header("X-Request-Id", request.requestId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(NodeGenerationResponse.class);

            if (response == null || response.artifact() == null || response.metadata() == null) {
                throw invalidResponse(null);
            }
            return response;

        } catch (RestClientResponseException ex) {
            throw translateErrorResponse(ex, request.requestId());

        } catch (ResourceAccessException ex) {
            log.warn("Node AI service unreachable, requestId={}: {}", request.requestId(), ex.getMessage());
            if (isReadTimeout(ex)) {
                throw new AiServiceException(HttpStatus.GATEWAY_TIMEOUT, "AI_SERVICE_TIMEOUT",
                        "The AI service took too long to respond", ex);
            }
            throw new AiServiceException(HttpStatus.SERVICE_UNAVAILABLE, "AI_SERVICE_UNAVAILABLE",
                    "The AI service is not available", ex);

        } catch (RestClientException ex) {
            // 2xx whose body is not the JSON we expect
            log.warn("Unreadable Node AI response, requestId={}: {}", request.requestId(), ex.getMessage());
            throw invalidResponse(ex);
        }
    }

    private AiServiceException translateErrorResponse(RestClientResponseException ex, String requestId) {
        NodeErrorResponse.Error error = readError(ex);
        String code = error != null && error.code() != null ? error.code() : "AI_SERVICE_ERROR";
        String message = error != null ? error.message() : null;
        int status = ex.getStatusCode().value();

        log.warn("Node AI service returned {}, requestId={}, code={}, message={}",
                status, requestId, code, message);

        return switch (status) {
            // The user's input was rejected, so tell them why
            case 400, 413 -> new AiServiceException(HttpStatus.BAD_REQUEST, code,
                    message != null ? message : "The AI service rejected the request", ex);
            case 503 -> new AiServiceException(HttpStatus.SERVICE_UNAVAILABLE, code,
                    "The AI provider is busy, try again shortly", ex);
            case 504 -> new AiServiceException(HttpStatus.GATEWAY_TIMEOUT, "AI_SERVICE_TIMEOUT",
                    "The AI service took too long to respond", ex);
            // Includes 401: a wrong service secret is our misconfiguration, not the user's login
            default -> new AiServiceException(HttpStatus.BAD_GATEWAY, "AI_SERVICE_ERROR",
                    "The AI service could not generate this visualization", ex);
        };
    }

    private NodeErrorResponse.Error readError(RestClientResponseException ex) {
        try {
            NodeErrorResponse body = ex.getResponseBodyAs(NodeErrorResponse.class);
            return body != null ? body.error() : null;
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static boolean isReadTimeout(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpConnectTimeoutException) {
                return false;
            }
            if (cause instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static AiServiceException invalidResponse(Throwable cause) {
        return new AiServiceException(HttpStatus.BAD_GATEWAY, "AI_SERVICE_ERROR",
                "The AI service returned an invalid response", cause);
    }
}
