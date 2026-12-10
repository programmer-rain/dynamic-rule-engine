/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.domain;

import java.util.Map;

public record ActionDef(String type, Map<String, Object> params) {
    public ActionDef {
        params = params == null ? Map.of() : Map.copyOf(params);
    }
}
