/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.controller;

import com.rain.ruleengine.domain.Rule;
import com.rain.ruleengine.domain.VersionSnapshot;
import com.rain.ruleengine.dto.EngineResult;
import com.rain.ruleengine.dto.ExecutionLog;
import com.rain.ruleengine.dto.FieldMeta;
import com.rain.ruleengine.dto.Requests.DryRunRequest;
import com.rain.ruleengine.dto.Requests.ExecuteRequest;
import com.rain.ruleengine.dto.Requests.PublishRequest;
import com.rain.ruleengine.dto.Requests.RollbackRequest;
import com.rain.ruleengine.engine.RuleEngine;
import com.rain.ruleengine.repository.RuleRepository;
import com.rain.ruleengine.service.FieldCatalog;
import com.rain.ruleengine.service.RuleService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class RuleController {
    private final RuleService ruleService;
    private final RuleEngine engine;
    private final FieldCatalog fieldCatalog;
    private final RuleRepository repository;

    public RuleController(
            RuleService ruleService,
            RuleEngine engine,
            FieldCatalog fieldCatalog,
            RuleRepository repository
    ) {
        this.ruleService = ruleService;
        this.engine = engine;
        this.fieldCatalog = fieldCatalog;
        this.repository = repository;
    }

    @GetMapping("/meta")
    public List<FieldMeta> meta(@RequestParam(defaultValue = "MARKETING") String scene) {
        return fieldCatalog.all();
    }

    @GetMapping("/rules")
    public List<Rule> list() {
        return ruleService.list();
    }

    @GetMapping("/rules/{id}")
    public Rule get(@PathVariable long id) {
        return ruleService.get(id);
    }

    @PostMapping("/rules")
    public Rule save(@RequestBody Rule rule) {
        return ruleService.save(rule);
    }

    @DeleteMapping("/rules/{id}")
    public void delete(@PathVariable long id) {
        ruleService.delete(id);
    }

    @PostMapping("/rules/{id}/publish")
    public Rule publish(@PathVariable long id, @Valid @RequestBody PublishRequest request) {
        return ruleService.publish(id, request);
    }

    @PostMapping("/rules/{id}/rollback/{version}")
    public Rule rollback(
            @PathVariable long id,
            @PathVariable int version,
            @RequestBody(required = false) RollbackRequest request
    ) {
        return ruleService.rollback(id, version, request == null ? "demo" : request.operator());
    }

    @GetMapping("/rules/{id}/versions")
    public List<VersionSnapshot> versions(@PathVariable long id) {
        return ruleService.versions(id);
    }

    @PostMapping("/rules/dry-run")
    public EngineResult dryRun(@Valid @RequestBody DryRunRequest request) {
        return engine.dryRun(request.root(), request.facts());
    }

    @PostMapping("/rules/execute")
    public EngineResult execute(@Valid @RequestBody ExecuteRequest request) {
        return engine.execute(request.sceneCode(), request.bizNo(), request.userId(), request.facts());
    }

    @GetMapping("/traces")
    public List<ExecutionLog> traces(@RequestParam(defaultValue = "30") int limit) {
        return repository.recentLogs(limit);
    }
}
