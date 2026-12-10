INSERT INTO rule_def (
    id, rule_code, rule_name, scene_code, description, priority, terminate_on_hit,
    status, version, root_json, actions_json, gray_ratio, stable_version,
    published_version, updated_by, update_time
) VALUES
(
    1, 'RISK_LARGE_NEW_USER', '新客大额风控拦截', 'RISK',
    '大额订单且高风险的新客进入人工审核；VIP 不进入该规则。', 10, TRUE,
    'PUBLISHED', 1,
    '{"id":"risk-root","type":"GROUP","op":"AND","children":[{"id":"risk-amount","type":"CONDITION","field":"order.amount","op":"GT","value":5000},{"id":"risk-group","type":"GROUP","op":"OR","children":[{"id":"risk-score","type":"CONDITION","field":"user.riskScore","op":"GTE","value":80},{"id":"risk-count","type":"CONDITION","field":"order.count30d","op":"GTE","value":5}]},{"id":"risk-not-vip","type":"GROUP","op":"NOT","children":[{"id":"risk-vip","type":"CONDITION","field":"user.isVip","op":"EQ","value":true}]}]}',
    '[{"type":"MANUAL","params":{"reason":"大额高风险订单","queue":"RISK_REVIEW"}}]',
    100, 1, 1, 'demo', CURRENT_TIMESTAMP
),
(
    2, 'MARKETING_VIP_COUPON', 'VIP 用户专属发券', 'MARKETING',
    '低风险 VIP，满足消费金额或活跃度门槛时发放 20 元券。', 20, FALSE,
    'PUBLISHED', 1,
    '{"id":"coupon-root","type":"GROUP","op":"AND","children":[{"id":"coupon-vip","type":"CONDITION","field":"user.isVip","op":"EQ","value":true},{"id":"coupon-risk","type":"CONDITION","field":"user.riskScore","op":"LT","value":60},{"id":"coupon-any","type":"GROUP","op":"OR","children":[{"id":"coupon-amount","type":"CONDITION","field":"order.amount","op":"GTE","value":200},{"id":"coupon-count","type":"CONDITION","field":"order.count30d","op":"GTE","value":3}]}]}',
    '[{"type":"COUPON","params":{"templateId":"T20","amount":20,"simulated":true}}]',
    100, 1, 1, 'demo', CURRENT_TIMESTAMP
),
(
    3, 'MARKETING_ACTIVE_TAG', '高活跃客户打标', 'MARKETING',
    '近 30 日下单不少于 3 次且带有 active 标签时，标记为高活跃客户。', 30, FALSE,
    'PUBLISHED', 1,
    '{"id":"active-root","type":"GROUP","op":"AND","children":[{"id":"active-count","type":"CONDITION","field":"order.count30d","op":"GTE","value":3},{"id":"active-tag","type":"CONDITION","field":"user.tags","op":"CONTAINS","value":"active"}]}',
    '[{"type":"TAG","params":{"tag":"HIGH_ACTIVE","simulated":true}}]',
    100, 1, 1, 'demo', CURRENT_TIMESTAMP
);

INSERT INTO rule_published (
    rule_id, version, root_json, actions_json, published_by, published_time
)
SELECT id, version, root_json, actions_json, 'demo', CURRENT_TIMESTAMP FROM rule_def;
