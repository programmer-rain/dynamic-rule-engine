/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.domain;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;

public record Rule(
        Long id,
        String ruleCode,
        String ruleName,
        String sceneCode,
        String description,
        int priority,
        boolean terminateOnHit,
        String status,
        int version,
        JsonNode root,
        List<ActionDef> actions,
        int grayRatio,
        Integer stableVersion,
        Integer publishedVersion,
        String updatedBy,
        LocalDateTime updateTime
) {
    public Rule {
        actions = actions == null ? List.of() : List.copyOf(actions);
    }
}
