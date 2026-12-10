/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.dto;

import java.util.List;
import java.util.Map;

public record FieldMeta(
        String key,
        String label,
        String dataType,
        List<String> ops,
        String widget,
        List<Map<String, Object>> options,
        int cost
) {
}
