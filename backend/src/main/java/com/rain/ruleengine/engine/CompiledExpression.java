/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import java.util.Set;
import java.util.function.Predicate;

public record CompiledExpression(Predicate<RuleContext> predicate, Set<String> nodeIds) {
}
