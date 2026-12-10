/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.rain.ruleengine.service.FieldCatalog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Component
public class RuleCompiler {
    private final RuleValidator validator;
    private final FieldCatalog fieldCatalog;
    private final ExpressionSandbox sandbox;
    private final ObjectMapper objectMapper;

    public RuleCompiler(
            RuleValidator validator,
            FieldCatalog fieldCatalog,
            ExpressionSandbox sandbox,
            ObjectMapper objectMapper
    ) {
        this.validator = validator;
        this.fieldCatalog = fieldCatalog;
        this.sandbox = sandbox;
        this.objectMapper = objectMapper;
    }

    public CompiledExpression compile(JsonNode root) {
        validator.validate(root);
        CompiledNode compiled = compileNode(root);
        return new CompiledExpression(compiled.predicate(), compiled.nodeIds());
    }

    private CompiledNode compileNode(JsonNode node) {
        return switch (node.get("type").asText()) {
            case "GROUP" -> compileGroup(node);
            case "CONDITION" -> compileCondition(node);
            case "EXPR" -> compileExpression(node);
            default -> throw new RuleException("不支持的节点类型");
        };
    }

    private CompiledNode compileGroup(JsonNode node) {
        String id = node.get("id").asText();
        String logic = node.get("op").asText();
        List<CompiledNode> children = new ArrayList<>();
        node.get("children").forEach(child -> children.add(compileNode(child)));

        Set<String> ids = new LinkedHashSet<>();
        ids.add(id);
        children.forEach(child -> ids.addAll(child.nodeIds()));

        // 条件均为纯函数，可以按字段和算子代价重排，减少昂贵计算。
        if (!"NOT".equals(logic)) {
            children.sort(Comparator.comparingInt(CompiledNode::cost));
        }

        Predicate<RuleContext> predicate = switch (logic) {
            case "AND" -> context -> {
                for (CompiledNode child : children) {
                    if (!child.predicate().test(context)) {
                        context.trace(id, false, null, logic);
                        return false;
                    }
                }
                context.trace(id, true, null, logic);
                return true;
            };
            case "OR" -> context -> {
                for (CompiledNode child : children) {
                    if (child.predicate().test(context)) {
                        context.trace(id, true, null, logic);
                        return true;
                    }
                }
                context.trace(id, false, null, logic);
                return false;
            };
            case "NOT" -> context -> {
                boolean matched = !children.get(0).predicate().test(context);
                context.trace(id, matched, null, logic);
                return matched;
            };
            default -> throw new RuleException("未知逻辑操作符: " + logic);
        };

        int cost = children.stream().mapToInt(CompiledNode::cost).sum();
        return new CompiledNode(predicate, cost, ids);
    }

    private CompiledNode compileCondition(JsonNode node) {
        String id = node.get("id").asText();
        String field = node.get("field").asText();
        String operator = node.get("op").asText();
        Object rawExpected = objectMapper.convertValue(node.get("value"), Object.class);
        Object prepared = prepare(operator, rawExpected);

        Predicate<RuleContext> predicate = context -> {
            Object actual = context.get(field);
            boolean matched = test(operator, actual, prepared);
            context.trace(id, matched, actual, rawExpected);
            return matched;
        };
        int operatorCost = Set.of("REGEX", "MATCHES").contains(operator) ? 50 : 1;
        return new CompiledNode(predicate, operatorCost + fieldCatalog.costOf(field), Set.of(id));
    }

    private CompiledNode compileExpression(JsonNode node) {
        String id = node.get("id").asText();
        String source = node.get("expr").asText();
        Predicate<RuleContext> predicate = context -> {
            boolean matched = sandbox.evaluate(source, context.facts());
            context.trace(id, matched, source, null);
            return matched;
        };
        return new CompiledNode(predicate, 20, Set.of(id));
    }

    private Object prepare(String operator, Object expected) {
        return switch (operator) {
            case "IN", "NOT_IN" -> new HashSet<>((Collection<?>) expected);
            case "REGEX", "MATCHES" -> Pattern.compile((String) expected);
            default -> expected;
        };
    }

    private boolean test(String operator, Object actual, Object expected) {
        return switch (operator) {
            case "IS_NULL" -> actual == null;
            case "EQ" -> equalsValue(actual, expected);
            case "NE" -> !equalsValue(actual, expected);
            case "GT" -> actual != null && decimal(actual).compareTo(decimal(expected)) > 0;
            case "GTE" -> actual != null && decimal(actual).compareTo(decimal(expected)) >= 0;
            case "LT" -> actual != null && decimal(actual).compareTo(decimal(expected)) < 0;
            case "LTE" -> actual != null && decimal(actual).compareTo(decimal(expected)) <= 0;
            case "BETWEEN" -> between(actual, (Collection<?>) expected);
            case "IN" -> actual != null && ((Set<?>) expected).contains(actual);
            case "NOT_IN" -> actual != null && !((Set<?>) expected).contains(actual);
            case "CONTAINS" -> contains(actual, expected);
            case "NOT_CONTAINS" -> actual != null && !contains(actual, expected);
            case "REGEX", "MATCHES" -> actual != null
                    && ((Pattern) expected).matcher(actual.toString()).matches();
            default -> throw new RuleException("未知操作符: " + operator);
        };
    }

    private boolean equalsValue(Object actual, Object expected) {
        if (actual == null || expected == null) {
            return Objects.equals(actual, expected);
        }
        if (expected instanceof Number || actual instanceof Number) {
            try {
                return decimal(actual).compareTo(decimal(expected)) == 0;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        return Objects.equals(actual, expected);
    }

    private boolean between(Object actual, Collection<?> expected) {
        if (actual == null || expected.size() != 2) {
            return false;
        }
        List<?> bounds = expected instanceof List<?> list ? list : new ArrayList<>(expected);
        BigDecimal value = decimal(actual);
        return value.compareTo(decimal(bounds.get(0))) >= 0
                && value.compareTo(decimal(bounds.get(1))) <= 0;
    }

    private boolean contains(Object actual, Object expected) {
        if (actual == null) {
            return false;
        }
        if (actual instanceof Collection<?> collection) {
            return collection.contains(expected);
        }
        return actual.toString().contains(String.valueOf(expected));
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            throw new RuleException("数值比较不能为 null");
        }
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException exception) {
            throw new RuleException("无法转换为数值: " + value);
        }
    }

    private record CompiledNode(
            Predicate<RuleContext> predicate,
            int cost,
            Set<String> nodeIds
    ) {
    }
}
