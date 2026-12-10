/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.dto;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public final class Requests {
    private Requests() {
    }

    public record PublishRequest(
            @NotNull Integer expectedVersion,
            @Min(0) @Max(100) int grayRatio,
            String operator
    ) {
    }

    public record RollbackRequest(String operator) {
    }

    public record DryRunRequest(
            @NotNull JsonNode root,
            @NotNull Map<String, Object> facts
    ) {
    }

    public record ExecuteRequest(
            @NotBlank String sceneCode,
            @NotBlank String bizNo,
            long userId,
            @NotNull Map<String, Object> facts
    ) {
    }
}
