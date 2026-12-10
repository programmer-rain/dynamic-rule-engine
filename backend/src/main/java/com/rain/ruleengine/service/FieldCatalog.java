/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.service;

import com.rain.ruleengine.dto.FieldMeta;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class FieldCatalog {
    private static final List<String> NUMBER_OPS = List.of(
            "EQ", "NE", "GT", "GTE", "LT", "LTE", "BETWEEN", "IN", "NOT_IN", "IS_NULL");
    private static final List<String> STRING_OPS = List.of(
            "EQ", "NE", "IN", "NOT_IN", "CONTAINS", "NOT_CONTAINS", "MATCHES", "REGEX", "IS_NULL");
    private static final List<String> BOOL_OPS = List.of("EQ", "NE", "IS_NULL");

    private final Map<String, FieldMeta> fields = List.of(
            new FieldMeta("order.amount", "订单金额", "NUMBER", NUMBER_OPS, "number", null, 1),
            new FieldMeta("order.count30d", "近30日订单数", "NUMBER", NUMBER_OPS, "number", null, 2),
            new FieldMeta("order.channel", "下单渠道", "ENUM", STRING_OPS, "select",
                    options("APP", "WEB", "MINI_PROGRAM"), 1),
            new FieldMeta("user.level", "用户等级", "ENUM", STRING_OPS, "select",
                    options("NEW", "NORMAL", "GOLD", "PLATINUM", "VIP"), 1),
            new FieldMeta("user.riskScore", "风险分", "NUMBER", NUMBER_OPS, "number", null, 2),
            new FieldMeta("user.isVip", "是否VIP", "BOOL", BOOL_OPS, "boolean", null, 1),
            new FieldMeta("user.city", "城市", "STRING", STRING_OPS, "input", null, 1),
            new FieldMeta("user.tags", "用户标签", "STRING", STRING_OPS, "tags", null, 2),
            new FieldMeta("user.lastOrderTime", "最近下单时间", "DATE", STRING_OPS, "date", null, 3),
            new FieldMeta("device.fingerprint", "设备指纹", "STRING", STRING_OPS, "remoteSelect", null, 3)
    ).stream().collect(Collectors.toUnmodifiableMap(FieldMeta::key, Function.identity()));

    private static List<Map<String, Object>> options(String... values) {
        return java.util.Arrays.stream(values)
                .map(value -> Map.<String, Object>of("label", value, "value", value))
                .toList();
    }

    public List<FieldMeta> all() {
        return fields.values().stream().sorted(java.util.Comparator.comparing(FieldMeta::key)).toList();
    }

    public boolean contains(String field) {
        return fields.containsKey(field);
    }

    public boolean supports(String field, String operator) {
        FieldMeta meta = fields.get(field);
        return meta != null && meta.ops().contains(operator);
    }

    public int costOf(String field) {
        FieldMeta meta = fields.get(field);
        return meta == null ? 10 : meta.cost();
    }
}
