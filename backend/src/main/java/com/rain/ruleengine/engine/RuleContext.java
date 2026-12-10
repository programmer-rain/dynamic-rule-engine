/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.rain.ruleengine.dto.EngineResult.TraceEntry;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class RuleContext {
    private final Map<String, Object> facts;
    private final Map<String, TraceEntry> traces = new LinkedHashMap<>();

    public RuleContext(Map<String, Object> facts) {
        this.facts = Collections.unmodifiableMap(new LinkedHashMap<>(facts));
    }

    public Object get(String field) {
        return facts.get(field);
    }

    public Map<String, Object> facts() {
        return facts;
    }

    public void trace(String id, boolean matched, Object actual, Object expected) {
        traces.put(id, new TraceEntry(matched ? "TRUE" : "FALSE", actual, expected));
    }

    public void markSkipped(String id) {
        traces.putIfAbsent(id, TraceEntry.skipped());
    }

    public Map<String, TraceEntry> traces() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(traces));
    }
}
