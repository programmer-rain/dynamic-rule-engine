/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.repository;

import com.rain.ruleengine.domain.ActionDef;
import com.rain.ruleengine.domain.Rule;
import com.rain.ruleengine.domain.VersionSnapshot;
import com.rain.ruleengine.dto.EngineResult;
import com.rain.ruleengine.dto.ExecutionLog;
import com.rain.ruleengine.engine.RuleException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public class RuleRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<Rule> ruleMapper = (rs, rowNum) -> new Rule(
            rs.getLong("id"),
            rs.getString("rule_code"),
            rs.getString("rule_name"),
            rs.getString("scene_code"),
            rs.getString("description"),
            rs.getInt("priority"),
            rs.getBoolean("terminate_on_hit"),
            rs.getString("status"),
            rs.getInt("version"),
            readTree(rs.getString("root_json")),
            readActions(rs.getString("actions_json")),
            rs.getInt("gray_ratio"),
            (Integer) rs.getObject("stable_version"),
            (Integer) rs.getObject("published_version"),
            rs.getString("updated_by"),
            rs.getTimestamp("update_time").toLocalDateTime()
    );

    public RuleRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public List<Rule> findAll() {
        return jdbc.query("SELECT * FROM rule_def ORDER BY id", ruleMapper);
    }

    public Rule findById(long id) {
        return jdbc.query("SELECT * FROM rule_def WHERE id = ?", ruleMapper, id)
                .stream().findFirst().orElseThrow(() -> new RuleException("规则不存在: " + id));
    }

    public Rule insert(Rule rule) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO rule_def (
                        rule_code, rule_name, scene_code, description, priority,
                        terminate_on_hit, status, version, root_json, actions_json,
                        gray_ratio, updated_by, update_time
                    ) VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', 1, ?, ?, 100, ?, CURRENT_TIMESTAMP)
                    """, new String[]{"id"});
            statement.setString(1, rule.ruleCode());
            statement.setString(2, rule.ruleName());
            statement.setString(3, rule.sceneCode());
            statement.setString(4, rule.description());
            statement.setInt(5, rule.priority());
            statement.setBoolean(6, rule.terminateOnHit());
            statement.setString(7, write(rule.root()));
            statement.setString(8, write(rule.actions()));
            statement.setString(9, rule.updatedBy());
            return statement;
        }, keys);
        return findById(keys.getKey().longValue());
    }

    public Rule updateDraft(Rule rule) {
        int changed = jdbc.update("""
                UPDATE rule_def SET rule_code = ?, rule_name = ?, scene_code = ?,
                    description = ?, priority = ?, terminate_on_hit = ?, status = 'DRAFT',
                    version = version + 1, root_json = ?, actions_json = ?,
                    updated_by = ?, update_time = CURRENT_TIMESTAMP
                WHERE id = ? AND version = ?
                """,
                rule.ruleCode(), rule.ruleName(), rule.sceneCode(), rule.description(),
                rule.priority(), rule.terminateOnHit(), write(rule.root()), write(rule.actions()),
                rule.updatedBy(), rule.id(), rule.version());
        if (changed == 0) {
            throw new RuleException("规则已被他人修改，请刷新后重试");
        }
        return findById(rule.id());
    }

    public void delete(long id) {
        jdbc.update("DELETE FROM rule_def WHERE id = ?", id);
    }

    public VersionSnapshot insertPublished(Rule rule, String operator) {
        jdbc.update("""
                INSERT INTO rule_published (
                    rule_id, version, root_json, actions_json, published_by, published_time
                ) VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                """, rule.id(), rule.version(), write(rule.root()), write(rule.actions()), operator);
        return findVersion(rule.id(), rule.version());
    }

    public void markPublished(long id, int expectedVersion, int grayRatio, int stableVersion) {
        int changed = jdbc.update("""
                UPDATE rule_def SET status = 'PUBLISHED', gray_ratio = ?,
                    stable_version = ?, published_version = ?, updated_by = ?,
                    update_time = CURRENT_TIMESTAMP
                WHERE id = ? AND version = ?
                """, grayRatio, stableVersion, expectedVersion, "demo", id, expectedVersion);
        if (changed == 0) {
            throw new RuleException("发布版本冲突，请刷新后重试");
        }
    }

    public void markRollback(Rule current, VersionSnapshot target, String operator) {
        jdbc.update("""
                UPDATE rule_def SET root_json = ?, actions_json = ?, status = 'PUBLISHED',
                    version = version + 1, gray_ratio = 100, stable_version = ?,
                    published_version = ?, updated_by = ?, update_time = CURRENT_TIMESTAMP
                WHERE id = ? AND version = ?
                """, write(target.root()), write(target.actions()), target.version(), target.version(),
                operator, current.id(), current.version());
    }

    public List<VersionSnapshot> findVersions(long ruleId) {
        return jdbc.query("""
                SELECT * FROM rule_published WHERE rule_id = ? ORDER BY version DESC
                """, versionMapper(), ruleId);
    }

    public VersionSnapshot findVersion(long ruleId, int version) {
        return jdbc.query("SELECT * FROM rule_published WHERE rule_id = ? AND version = ?",
                        versionMapper(), ruleId, version)
                .stream().findFirst()
                .orElseThrow(() -> new RuleException("发布版本不存在: " + version));
    }

    public void saveLog(String bizNo, String sceneCode, EngineResult result) {
        jdbc.update("""
                INSERT INTO rule_execution_log (
                    biz_no, scene_code, hit, cost_ms, result_json, created_at
                ) VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                """, bizNo, sceneCode, result.hit(), result.costMs(), write(result));
    }

    public List<ExecutionLog> recentLogs(int limit) {
        return jdbc.query("""
                SELECT * FROM rule_execution_log ORDER BY id DESC LIMIT ?
                """, (rs, rowNum) -> new ExecutionLog(
                rs.getLong("id"),
                rs.getString("biz_no"),
                rs.getString("scene_code"),
                rs.getBoolean("hit"),
                rs.getLong("cost_ms"),
                objectMapper.convertValue(readTree(rs.getString("result_json")), EngineResult.class),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), Math.min(Math.max(limit, 1), 100));
    }

    public long countLogs() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM rule_execution_log", Long.class);
        return count == null ? 0 : count;
    }

    private RowMapper<VersionSnapshot> versionMapper() {
        return (rs, rowNum) -> new VersionSnapshot(
                rs.getLong("id"),
                rs.getLong("rule_id"),
                rs.getInt("version"),
                readTree(rs.getString("root_json")),
                readActions(rs.getString("actions_json")),
                rs.getString("published_by"),
                rs.getTimestamp("published_time").toLocalDateTime()
        );
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception exception) {
            throw new RuleException("无法读取规则 JSON", exception);
        }
    }

    private List<ActionDef> readActions(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception exception) {
            throw new RuleException("无法读取动作 JSON", exception);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new RuleException("无法序列化规则 JSON", exception);
        }
    }
}
