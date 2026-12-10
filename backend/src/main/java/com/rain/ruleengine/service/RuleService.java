/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.service;

import com.rain.ruleengine.domain.Rule;
import com.rain.ruleengine.domain.VersionSnapshot;
import com.rain.ruleengine.dto.Requests.PublishRequest;
import com.rain.ruleengine.engine.RuleException;
import com.rain.ruleengine.engine.RuleSnapshotHolder;
import com.rain.ruleengine.engine.RuleValidator;
import com.rain.ruleengine.repository.RuleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;

@Service
public class RuleService {
    private static final Set<String> ACTION_TYPES = Set.of(
            "REWARD", "FILTER", "TAG", "COUPON", "DISCOUNT",
            "BLOCK", "PASS", "REJECT", "MANUAL");

    private final RuleRepository repository;
    private final RuleValidator validator;
    private final RuleSnapshotHolder snapshotHolder;

    public RuleService(
            RuleRepository repository,
            RuleValidator validator,
            RuleSnapshotHolder snapshotHolder
    ) {
        this.repository = repository;
        this.validator = validator;
        this.snapshotHolder = snapshotHolder;
    }

    public List<Rule> list() {
        return repository.findAll();
    }

    public Rule get(long id) {
        return repository.findById(id);
    }

    public Rule save(Rule rule) {
        validate(rule);
        if (rule.id() == null) {
            return repository.insert(rule);
        }
        return repository.updateDraft(rule);
    }

    public void delete(long id) {
        repository.findById(id);
        repository.delete(id);
        snapshotHolder.reload();
    }

    @Transactional
    public Rule publish(long id, PublishRequest request) {
        Rule rule = repository.findById(id);
        if (rule.version() != request.expectedVersion()) {
            throw new RuleException("发布版本已变化，请刷新后重试");
        }
        validate(rule);

        if (rule.publishedVersion() == null || rule.publishedVersion() != rule.version()) {
            repository.insertPublished(rule, operator(request.operator()));
        }

        int grayRatio = rule.stableVersion() == null ? 100 : request.grayRatio();
        int stableVersion = grayRatio == 100 ? rule.version() : rule.stableVersion();
        repository.markPublished(id, rule.version(), grayRatio, stableVersion);
        refreshAfterCommit();
        return repository.findById(id);
    }

    @Transactional
    public Rule rollback(long id, int version, String operator) {
        Rule current = repository.findById(id);
        VersionSnapshot target = repository.findVersion(id, version);
        repository.markRollback(current, target, operator(operator));
        refreshAfterCommit();
        return repository.findById(id);
    }

    public List<VersionSnapshot> versions(long id) {
        repository.findById(id);
        return repository.findVersions(id);
    }

    private void validate(Rule rule) {
        if (rule.ruleCode() == null || !rule.ruleCode().matches("[A-Z][A-Z0-9_]{2,63}")) {
            throw new RuleException("规则编码需为 3~64 位大写字母、数字或下划线，并以字母开头");
        }
        if (rule.ruleName() == null || rule.ruleName().isBlank()) {
            throw new RuleException("规则名称不能为空");
        }
        if (!Set.of("RISK", "MARKETING", "APPROVAL").contains(rule.sceneCode())) {
            throw new RuleException("场景只支持 RISK、MARKETING、APPROVAL");
        }
        validator.validate(rule.root());
        if (rule.actions() == null || rule.actions().isEmpty()) {
            throw new RuleException("至少配置一个命中动作");
        }
        rule.actions().forEach(action -> {
            if (action == null || !ACTION_TYPES.contains(action.type())) {
                throw new RuleException("存在未注册的动作类型");
            }
        });
    }

    private String operator(String operator) {
        return operator == null || operator.isBlank() ? "demo" : operator.trim();
    }

    private void refreshAfterCommit() {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                snapshotHolder.reload();
            }
        });
    }
}
