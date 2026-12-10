/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.dto;

import java.util.List;
import java.util.Map;

public record EngineResult(
        boolean hit,
        String bizNo,
        Long releaseVersion,
        List<ActionResult> actions,
        List<RuleHit> hits,
        Map<String, TraceEntry> traces,
        long costMs,
        String message
) {
    public EngineResult {
        actions = actions == null ? List.of() : actions;
        hits = hits == null ? List.of() : hits;
        traces = traces == null ? Map.of() : traces;
    }

    public record ActionResult(String type, String ruleCode, Map<String, Object> params) {
    }

    public record RuleHit(
            String ruleCode,
            String ruleName,
            int version,
            boolean matched,
            Map<String, TraceEntry> trace,
            long costMs,
            String error
    ) {
    }

    public record TraceEntry(String status, Object actual, Object expected) {
        public static TraceEntry skipped() {
            return new TraceEntry("SKIPPED", null, null);
        }
    }
}
