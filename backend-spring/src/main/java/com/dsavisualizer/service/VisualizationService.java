package com.dsavisualizer.service;

import com.dsavisualizer.client.NodeAiClient;
import com.dsavisualizer.dto.history.LearningHistoryCreateRequest;
import com.dsavisualizer.dto.node.GeneratedArtifact;
import com.dsavisualizer.dto.node.NodeGenerationRequest;
import com.dsavisualizer.dto.node.NodeGenerationResponse;
import com.dsavisualizer.dto.visualization.VisualizationRequest;
import com.dsavisualizer.dto.visualization.VisualizationResponse;
import com.dsavisualizer.entity.AlgorithmArtifact;
import com.dsavisualizer.enums.ArtifactStatus;
import com.dsavisualizer.enums.ArtifactType;
import com.dsavisualizer.enums.RequestType;
import com.dsavisualizer.repository.AlgorithmArtifactRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Orchestrates a generation: cache lookup, Node call on a miss, storage, learning history.
 *
 * Deliberately not @Transactional: the AI call can take over a minute and must not hold
 * a database connection. Each repository/service call runs in its own short transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VisualizationService {

    private static final String DEFAULT_LIBRARY = "d3";
    private static final String DEFAULT_LANGUAGE = "java";
    private static final int COMPLEXITY_COLUMN_LENGTH = 50;

    private final NodeAiClient nodeAiClient;
    private final AlgorithmArtifactRepository artifactRepository;
    private final LearningHistoryService learningHistoryService;
    private final ObjectMapper objectMapper;

    public VisualizationResponse generate(Long userId, VisualizationRequest request) {

        // 1. Apply defaults and build the request for Node
        NodeGenerationRequest nodeRequest = toNodeRequest(request);
        String cacheKey = cacheKey(nodeRequest);

        // 2. Reuse an existing artifact when there is one
        Optional<AlgorithmArtifact> existing = findReady(cacheKey);
        if (existing.isPresent()) {
            return respond(userId, nodeRequest, existing.get().getId(), true, readArtifact(existing.get()));
        }

        // 3. Otherwise ask the Node AI service
        NodeGenerationResponse generated = nodeAiClient.generate(nodeRequest);

        // 4. Store it for the next request, then answer
        Long artifactId = store(cacheKey, nodeRequest, generated);
        return respond(userId, nodeRequest, artifactId, false, generated.artifact());
    }

    private NodeGenerationRequest toNodeRequest(VisualizationRequest request) {
        boolean explanation = !Boolean.FALSE.equals(request.includeExplanation());
        boolean pseudocode = !Boolean.FALSE.equals(request.includePseudocode());

        return new NodeGenerationRequest(
                UUID.randomUUID().toString(),
                request.requestType() != null ? request.requestType() : RequestType.ALGORITHM,
                request.query().trim(),
                request.inputData() == null || request.inputData().isEmpty() ? null : request.inputData(),
                new NodeGenerationRequest.Requirements(
                        explanation, pseudocode, true, explanation, explanation, true),
                request.preferredLibrary() != null ? request.preferredLibrary() : DEFAULT_LIBRARY,
                request.outputLanguage() != null ? request.outputLanguage() : DEFAULT_LANGUAGE);
    }

    /** SHA-256 of everything that changes the output. The random requestId is left out. */
    private String cacheKey(NodeGenerationRequest request) {
        String json = objectMapper.writeValueAsString(Arrays.asList(
                request.requestType(),
                request.query().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "),
                sortKeys(request.inputData()),
                request.requirements(),
                request.visualizationLibrary().toLowerCase(Locale.ROOT),
                request.outputLanguage().toLowerCase(Locale.ROOT)));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(json.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** {"a":1,"b":2} and {"b":2,"a":1} must give the same cache key. */
    private static Object sortKeys(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((key, item) -> sorted.put(String.valueOf(key), sortKeys(item)));
            return sorted;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(VisualizationService::sortKeys).toList();
        }
        return value;
    }

    private Long store(String cacheKey, NodeGenerationRequest request, NodeGenerationResponse generated) {
        GeneratedArtifact content = generated.artifact();

        AlgorithmArtifact artifact = AlgorithmArtifact.builder()
                .artifactType(request.requestType() == RequestType.PROBLEM
                        ? ArtifactType.PROBLEM_SOLUTION
                        : ArtifactType.ALGORITHM)
                .cacheKey(cacheKey)
                .approach(content.approach() != null ? content.approach().explanation() : null)
                .pseudocode(content.pseudocode())
                .timeComplexity(complexityColumn(content.timeComplexity()))
                .spaceComplexity(complexityColumn(content.spaceComplexity()))
                .sourceCode(content.sourceCode() != null ? content.sourceCode().code() : null)
                // The complete artifact, so that a cache hit returns exactly what Node produced
                .visualizationSpec(objectMapper.convertValue(
                        content, new TypeReference<Map<String, Object>>() {}))
                .visualizationLibrary(request.visualizationLibrary())
                .promptVersion(generated.metadata().promptVersion())
                .modelName(generated.metadata().model())
                .generationStatus(ArtifactStatus.READY)
                .build();

        try {
            return artifactRepository.saveAndFlush(artifact).getId();
        } catch (DataIntegrityViolationException ex) {
            // Usually an identical request that finished first and owns the unique cache key.
            // Otherwise still return the content the user waited for, just without caching it.
            Optional<AlgorithmArtifact> winner = findReady(cacheKey);
            if (winner.isEmpty()) {
                log.error("Generated artifact could not be stored, requestId={}", request.requestId(), ex);
            }
            return winner.map(AlgorithmArtifact::getId).orElse(null);
        }
    }

    private VisualizationResponse respond(
            Long userId, NodeGenerationRequest request, Long artifactId,
            boolean cached, GeneratedArtifact artifact) {

        Long historyId = learningHistoryService.startLearning(
                userId,
                artifactId,
                new LearningHistoryCreateRequest(
                        request.query(),
                        request.requestType(),
                        request.inputData() != null ? objectMapper.valueToTree(request.inputData()) : null))
                .id();

        return new VisualizationResponse(artifactId, historyId, cached, artifact);
    }

    private Optional<AlgorithmArtifact> findReady(String cacheKey) {
        return artifactRepository.findByCacheKeyAndGenerationStatus(cacheKey, ArtifactStatus.READY);
    }

    private GeneratedArtifact readArtifact(AlgorithmArtifact artifact) {
        return objectMapper.convertValue(artifact.getVisualizationSpec(), GeneratedArtifact.class);
    }

    /** The column is short; the full text is kept in visualizationSpec. */
    private static String complexityColumn(GeneratedArtifact.Complexity complexity) {
        if (complexity == null) {
            return null;
        }
        String value = complexity.value();
        return value.length() <= COMPLEXITY_COLUMN_LENGTH
                ? value
                : value.substring(0, COMPLEXITY_COLUMN_LENGTH);
    }
}
