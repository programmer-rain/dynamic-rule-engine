/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.dto;

import java.time.LocalDateTime;

public record ExecutionLog(
        Long id,
        String bizNo,
        String sceneCode,
        boolean hit,
        long costMs,
        EngineResult result,
        LocalDateTime createdAt
) {
}
