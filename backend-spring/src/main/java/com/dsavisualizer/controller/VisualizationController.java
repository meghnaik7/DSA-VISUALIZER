package com.dsavisualizer.controller;

import com.dsavisualizer.dto.visualization.VisualizationRequest;
import com.dsavisualizer.dto.visualization.VisualizationResponse;
import com.dsavisualizer.service.UserService;
import com.dsavisualizer.service.VisualizationService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/visualizations")
@RequiredArgsConstructor
public class VisualizationController {

    private final VisualizationService visualizationService;
    private final UserService userService;

    // Generate (or reuse) an explanation, code and animation script for a query
    @PostMapping("/generate")
    public ResponseEntity<VisualizationResponse> generate(
            @Valid @RequestBody VisualizationRequest request,
            Authentication authentication) {

        Long userId = userService.getUserIdByEmail(authentication.getName());

        return ResponseEntity.ok(visualizationService.generate(userId, request));
    }
}
