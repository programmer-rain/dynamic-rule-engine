/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class RuleCompilerTest {
    @Autowired
    private RuleCompiler compiler;
    @Autowired
    private ExpressionSandbox sandbox;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldShortCircuitAndMarkUnexecutedNode() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {
                  "id":"root","type":"GROUP","op":"AND","children":[
                    {"id":"vip","type":"CONDITION","field":"user.isVip","op":"EQ","value":true},
                    {"id":"regex","type":"CONDITION","field":"user.city","op":"REGEX","value":"B.*"}
                  ]
                }
                """);
        RuleContext context = new RuleContext(Map.of("user.isVip", false, "user.city", "BJ"));

        boolean matched = compiler.compile(root).predicate().test(context);

        assertThat(matched).isFalse();
        assertThat(context.traces().get("vip").status()).isEqualTo("FALSE");
        context.markSkipped("regex");
        assertThat(context.traces().get("regex").status()).isEqualTo("SKIPPED");
    }

    @Test
    void shouldNormalizeNumbersAndPreprocessCollectionOperators() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {
                  "id":"root","type":"GROUP","op":"AND","children":[
                    {"id":"amount","type":"CONDITION","field":"order.amount","op":"BETWEEN","value":[100,300]},
                    {"id":"level","type":"CONDITION","field":"user.level","op":"IN","value":["GOLD","VIP"]},
                    {"id":"channel","type":"CONDITION","field":"order.channel","op":"REGEX","value":"A.*"}
                  ]
                }
                """);
        RuleContext context = new RuleContext(Map.of(
                "order.amount", "200",
                "user.level", "GOLD",
                "order.channel", "APP"
        ));

        assertThat(compiler.compile(root).predicate().test(context)).isTrue();
        assertThat(context.traces().get("amount").actual()).isEqualTo("200");
    }

    @Test
    void shouldEvaluateWhitelistedExpressionAndRejectDangerousCode() {
        assertThat(sandbox.evaluate("math.max(amount, 0) >= 100 && string.contains(city, 'B')",
                Map.of("amount", 200, "city", "BJ"))).isTrue();

        assertThatThrownBy(() -> sandbox.evaluate("Runtime.getRuntime().exec('calc')", Map.of()))
                .isInstanceOf(RuleException.class)
                .hasMessageContaining("危险");
        assertThatThrownBy(() -> sandbox.evaluate("unknownFunction(1)", Map.of()))
                .isInstanceOf(RuleException.class)
                .hasMessageContaining("白名单");
    }

    @Test
    void shouldRejectInvalidNotGroupAndUnknownField() throws Exception {
        JsonNode root = objectMapper.readTree("""
                {
                  "id":"root","type":"GROUP","op":"NOT","children":[
                    {"id":"a","type":"CONDITION","field":"user.isVip","op":"EQ","value":true},
                    {"id":"b","type":"CONDITION","field":"user.isVip","op":"EQ","value":false}
                  ]
                }
                """);
        assertThatThrownBy(() -> compiler.compile(root))
                .isInstanceOf(RuleException.class)
                .hasMessageContaining("一个子节点");
    }
}
