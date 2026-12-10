/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.rain.ruleengine.domain.ActionDef;
import com.rain.ruleengine.dto.EngineResult;
import com.rain.ruleengine.dto.EngineResult.ActionResult;
import com.rain.ruleengine.dto.EngineResult.RuleHit;
import com.rain.ruleengine.dto.EngineResult.TraceEntry;
import com.rain.ruleengine.engine.RuleSnapshotHolder.RuntimeRule;
import com.rain.ruleengine.engine.RuleSnapshotHolder.Snapshot;
import com.rain.ruleengine.engine.RuleSnapshotHolder.VersionData;
import com.rain.ruleengine.repository.RuleRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

@Service
public class RuleEngine {
    private final RuleSnapshotHolder snapshotHolder;
    private final RuleCompiler compiler;
    private final RuleRepository repository;
    private final ExecutorService executor;
    private final long timeoutMs;
    private final Cache<String, CompiledExpression> cache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterAccess(Duration.ofHours(2))
            .recordStats()
            .build();

    public RuleEngine(
            RuleSnapshotHolder snapshotHolder,
            RuleCompiler compiler,
            RuleRepository repository,
            ExecutorService ruleExecutor,
            @Value("${app.rule.execute-timeout-ms:200}") long timeoutMs
    ) {
        this.snapshotHolder = snapshotHolder;
        this.compiler = compiler;
        this.repository = repository;
        this.executor = ruleExecutor;
        this.timeoutMs = timeoutMs;
    }

    public EngineResult dryRun(com.fasterxml.jackson.databind.JsonNode root, Map<String, Object> facts) {
        CompiledExpression compiled = cache.get("DRAFT:" + root, key -> compiler.compile(root));
        return withTimeout(() -> {
            long start = System.nanoTime();
            RuleContext context = new RuleContext(facts);
            boolean matched;
            try {
                matched = compiled.predicate().test(context);
            } finally {
                fillSkipped(context, compiled.nodeIds());
            }
            long cost = elapsedMs(start);
            RuleHit hit = new RuleHit("DRY_RUN", "只读试算", 0, matched,
                    context.traces(), cost, null);
            List<ActionResult> actions = matched
                    ? List.of(new ActionResult("SIMULATED", "DRY_RUN", Map.of("message", "试算不执行真实动作")))
                    : List.of();
            return new EngineResult(matched, "DRY_RUN", null, actions, List.of(hit),
                    context.traces(), cost, "试算完成，未写入执行日志");
        }, "DRY_RUN", null, false);
    }

    public EngineResult execute(String sceneCode, String bizNo, long userId, Map<String, Object> facts) {
        Snapshot snapshot = snapshotHolder.current();
        EngineResult result = withTimeout(
                () -> executeSnapshot(snapshot, sceneCode, bizNo, userId, facts),
                bizNo,
                snapshot.releaseVersion(),
                true
        );
        repository.saveLog(bizNo, sceneCode, result);
        return result;
    }

    private EngineResult executeSnapshot(
            Snapshot snapshot,
            String sceneCode,
            String bizNo,
            long userId,
            Map<String, Object> facts
    ) {
        long globalStart = System.nanoTime();
        List<RuleHit> hits = new ArrayList<>();
        List<ActionResult> actions = new ArrayList<>();
        Map<String, TraceEntry> allTraces = new LinkedHashMap<>();
        boolean anyHit = false;

        List<RuntimeRule> rules = snapshot.rulesOf(sceneCode).stream()
                .sorted(Comparator.comparingInt(RuntimeRule::priority)
                        .thenComparing(RuntimeRule::ruleCode))
                .toList();

        for (RuntimeRule rule : rules) {
            long start = System.nanoTime();
            int version = selectVersion(rule, userId);
            VersionData data = rule.versions().get(version);
            RuleContext context = new RuleContext(facts);
            boolean matched = false;
            String error = null;

            try {
                CompiledExpression compiled = cache.get(rule.ruleCode() + ":" + version,
                        key -> compiler.compile(data.root()));
                try {
                    matched = compiled.predicate().test(context);
                } finally {
                    fillSkipped(context, compiled.nodeIds());
                }
            } catch (Exception exception) {
                error = exception.getMessage();
            }

            long cost = elapsedMs(start);
            hits.add(new RuleHit(rule.ruleCode(), rule.ruleName(), version,
                    matched, context.traces(), cost, error));
            allTraces.putAll(context.traces());

            if (matched) {
                anyHit = true;
                for (ActionDef action : data.actions()) {
                    actions.add(new ActionResult(action.type(), rule.ruleCode(), action.params()));
                }
                if (rule.terminateOnHit()) {
                    break;
                }
            }
        }

        return new EngineResult(anyHit, bizNo, snapshot.releaseVersion(), actions, hits,
                allTraces, elapsedMs(globalStart),
                rules.isEmpty() ? "当前场景没有已发布规则" : "执行完成，动作均为模拟结果");
    }

    private int selectVersion(RuntimeRule rule, long userId) {
        if (rule.grayRatio() >= 100 || rule.stableVersion() == rule.publishedVersion()) {
            return rule.publishedVersion();
        }
        int bucket = Math.floorMod(Long.hashCode(userId), 100);
        return bucket < rule.grayRatio() ? rule.publishedVersion() : rule.stableVersion();
    }

    private void fillSkipped(RuleContext context, java.util.Set<String> nodeIds) {
        nodeIds.forEach(context::markSkipped);
    }

    private EngineResult withTimeout(
            Supplier<EngineResult> supplier,
            String bizNo,
            Long releaseVersion,
            boolean catchRuleError
    ) {
        Future<EngineResult> future = executor.submit(supplier::get);
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            future.cancel(true);
            return new EngineResult(false, bizNo, releaseVersion, List.of(), List.of(), Map.of(),
                    timeoutMs, "规则执行超时，已按未命中降级");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RuleException("规则执行被中断", exception);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof RuleException ruleException && !catchRuleError) {
                throw ruleException;
            }
            Throwable cause = exception.getCause();
            return new EngineResult(false, bizNo, releaseVersion, List.of(), List.of(), Map.of(), 0,
                    "规则执行失败: " + (cause == null ? exception.getMessage() : cause.getMessage()));
        }
    }

    private long elapsedMs(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
