/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.domain;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;

public record VersionSnapshot(
        Long id,
        Long ruleId,
        int version,
        JsonNode root,
        List<ActionDef> actions,
        String publishedBy,
        LocalDateTime publishedTime
) {
}
