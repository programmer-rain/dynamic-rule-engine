/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.rain.ruleengine.domain.ActionDef;
import com.rain.ruleengine.domain.Rule;
import com.rain.ruleengine.domain.VersionSnapshot;
import com.rain.ruleengine.repository.RuleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class RuleSnapshotHolder {
    private final RuleRepository repository;
    private final AtomicReference<Snapshot> current = new AtomicReference<>(Snapshot.empty());

    public RuleSnapshotHolder(RuleRepository repository) {
        this.repository = repository;
    }

    @PostConstruct
    public synchronized void reload() {
        Map<String, List<RuntimeRule>> scenes = new HashMap<>();
        long newestVersion = 0;

        for (Rule rule : repository.findAll()) {
            if (rule.publishedVersion() == null || "OFFLINE".equals(rule.status())) {
                continue;
            }
            Map<Integer, VersionData> versions = new HashMap<>();
            addVersion(rule, versions, rule.stableVersion());
            if (rule.grayRatio() < 100) {
                addVersion(rule, versions, rule.publishedVersion());
            }
            RuntimeRule runtime = new RuntimeRule(
                    rule.ruleCode(), rule.ruleName(), rule.sceneCode(), rule.priority(),
                    rule.terminateOnHit(), rule.grayRatio(), rule.stableVersion(),
                    rule.publishedVersion(), Map.copyOf(versions));
            scenes.computeIfAbsent(rule.sceneCode(), key -> new ArrayList<>()).add(runtime);
            newestVersion = Math.max(newestVersion, rule.publishedVersion());
        }

        Map<String, List<RuntimeRule>> immutableScenes = new HashMap<>();
        scenes.forEach((scene, rules) -> immutableScenes.put(scene, List.copyOf(rules)));
        current.set(new Snapshot(newestVersion, Map.copyOf(immutableScenes)));
    }

    private void addVersion(Rule rule, Map<Integer, VersionData> versions, Integer version) {
        if (version == null) {
            return;
        }
        VersionSnapshot snapshot = repository.findVersion(rule.id(), version);
        versions.put(version, new VersionData(version, snapshot.root(), snapshot.actions()));
    }

    public Snapshot current() {
        return current.get();
    }

    public record Snapshot(long releaseVersion, Map<String, List<RuntimeRule>> scenes) {
        static Snapshot empty() {
            return new Snapshot(0, Map.of());
        }

        public List<RuntimeRule> rulesOf(String scene) {
            return scenes.getOrDefault(scene, List.of());
        }
    }

    public record RuntimeRule(
            String ruleCode,
            String ruleName,
            String sceneCode,
            int priority,
            boolean terminateOnHit,
            int grayRatio,
            int stableVersion,
            int publishedVersion,
            Map<Integer, VersionData> versions
    ) {
    }

    public record VersionData(int version, JsonNode root, List<ActionDef> actions) {
    }
}
