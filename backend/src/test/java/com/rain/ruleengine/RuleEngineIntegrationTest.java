/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine;

import com.rain.ruleengine.domain.Rule;
import com.rain.ruleengine.dto.EngineResult;
import com.rain.ruleengine.dto.Requests.PublishRequest;
import com.rain.ruleengine.engine.RuleEngine;
import com.rain.ruleengine.engine.RuleSnapshotHolder;
import com.rain.ruleengine.repository.RuleRepository;
import com.rain.ruleengine.service.RuleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RuleEngineIntegrationTest {
    @Autowired
    private RuleEngine engine;
    @Autowired
    private RuleRepository repository;
    @Autowired
    private RuleService ruleService;
    @Autowired
    private RuleSnapshotHolder snapshotHolder;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void dryRunShouldNotWriteLogsAndExecuteShouldReturnSimulatedActions() {
        Rule coupon = repository.findById(2);
        long before = repository.countLogs();
        Map<String, Object> facts = Map.of(
                "user.isVip", true,
                "user.riskScore", 30,
                "order.amount", 8000,
                "order.count30d", 5,
                "user.tags", List.of("active")
        );

        EngineResult dryRun = engine.dryRun(coupon.root(), facts);
        assertThat(dryRun.hit()).isTrue();
        assertThat(repository.countLogs()).isEqualTo(before);

        EngineResult executed = engine.execute("MARKETING", "TEST_BIZ_001", 1001, facts);
        assertThat(executed.hit()).isTrue();
        assertThat(executed.actions()).extracting("type").contains("COUPON", "TAG");
        assertThat(repository.countLogs()).isEqualTo(before + 1);
    }

    @Test
    void publishAndRollbackShouldReplaceActiveSnapshot() throws Exception {
        Rule draft = new Rule(
                null, "APPROVAL_DEMO", "审批教学规则", "APPROVAL", "发布与回滚测试",
                10, true, "DRAFT", 1,
                objectMapper.readTree("{\"id\":\"a-root\",\"type\":\"GROUP\",\"op\":\"AND\",\"children\":[{\"id\":\"a-vip\",\"type\":\"CONDITION\",\"field\":\"user.isVip\",\"op\":\"EQ\",\"value\":true}]}"),
                List.of(new com.rain.ruleengine.domain.ActionDef("PASS", Map.of("simulated", true))),
                100, null, null, "test", null
        );

        Rule saved = ruleService.save(draft);
        Rule published = ruleService.publish(saved.id(), new PublishRequest(saved.version(), 100, "test"));

        assertThat(published.stableVersion()).isEqualTo(saved.version());
        assertThat(snapshotHolder.current().rulesOf("APPROVAL"))
                .extracting("ruleCode").contains("APPROVAL_DEMO");

        Rule rolledBack = ruleService.rollback(saved.id(), published.version(), "test");
        assertThat(rolledBack.grayRatio()).isEqualTo(100);
        assertThat(rolledBack.publishedVersion()).isEqualTo(published.version());

        ruleService.delete(saved.id());
        assertThat(snapshotHolder.current().rulesOf("APPROVAL")).isEmpty();
    }
}
