/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.rain.ruleengine.service.FieldCatalog;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class RuleValidator {
    private final FieldCatalog fieldCatalog;
    private final int maxDepth;

    public RuleValidator(FieldCatalog fieldCatalog, @Value("${app.rule.max-depth:5}") int maxDepth) {
        this.fieldCatalog = fieldCatalog;
        this.maxDepth = maxDepth;
    }

    public void validate(JsonNode root) {
        if (root == null || root.isNull()) {
            throw new RuleException("规则条件不能为空");
        }
        validateNode(root, 0, new HashSet<>());
    }

    private void validateNode(JsonNode node, int depth, Set<String> ids) {
        if (depth > maxDepth) {
            throw new RuleException("规则嵌套深度不能超过 " + maxDepth + " 层");
        }
        String id = text(node, "id", true);
        if (!ids.add(id)) {
            throw new RuleException("节点 id 重复: " + id);
        }
        String type = text(node, "type", true);
        switch (type) {
            case "GROUP" -> validateGroup(node, depth, ids);
            case "CONDITION" -> validateCondition(node);
            case "EXPR" -> {
                if (text(node, "expr", true).length() > 2000) {
                    throw new RuleException("表达式长度不能超过 2000 个字符");
                }
            }
            default -> throw new RuleException("未知节点类型: " + type);
        }
    }

    private void validateGroup(JsonNode node, int depth, Set<String> ids) {
        String op = text(node, "op", true);
        if (!Set.of("AND", "OR", "NOT").contains(op)) {
            throw new RuleException("分组只支持 AND、OR、NOT");
        }
        JsonNode children = node.get("children");
        if (children == null || !children.isArray() || children.isEmpty()) {
            throw new RuleException("分组 " + text(node, "id", true) + " 至少需要一个子节点");
        }
        if ("NOT".equals(op) && children.size() != 1) {
            throw new RuleException("NOT 分组必须且只能有一个子节点");
        }
        children.forEach(child -> validateNode(child, depth + 1, ids));
    }

    private void validateCondition(JsonNode node) {
        String field = text(node, "field", true);
        String op = text(node, "op", true);
        if (!fieldCatalog.contains(field)) {
            throw new RuleException("字段未注册: " + field);
        }
        if (!fieldCatalog.supports(field, op)) {
            throw new RuleException("字段 " + field + " 不支持操作符 " + op);
        }
        JsonNode value = node.get("value");
        if (!"IS_NULL".equals(op) && (value == null || value.isNull())) {
            throw new RuleException("条件 " + field + " 缺少比较值");
        }
        if (Set.of("IN", "NOT_IN").contains(op) && (value == null || !value.isArray())) {
            throw new RuleException(op + " 的比较值必须是数组");
        }
        if ("BETWEEN".equals(op) && (value == null || !value.isArray() || value.size() != 2)) {
            throw new RuleException("BETWEEN 的比较值必须是二元数组");
        }
        if (Set.of("REGEX", "MATCHES").contains(op) && (value == null || !value.isTextual())) {
            throw new RuleException(op + " 的比较值必须是正则字符串");
        }
    }

    private static String text(JsonNode node, String field, boolean required) {
        JsonNode value = node.get(field);
        if (value == null || !value.isValueNode() || value.asText().isBlank()) {
            if (required) {
                throw new RuleException("节点缺少字段: " + field);
            }
            return null;
        }
        return value.asText();
    }
}
