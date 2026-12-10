/*
 * Copyright (c) 2026 Rain的Java大神之路
 */
package com.rain.ruleengine.engine;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.AviatorEvaluatorInstance;
import com.googlecode.aviator.Expression;
import com.googlecode.aviator.Feature;
import com.googlecode.aviator.Options;
import com.googlecode.aviator.runtime.function.AbstractFunction;
import com.googlecode.aviator.runtime.type.AviatorDouble;
import com.googlecode.aviator.runtime.type.AviatorObject;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ExpressionSandbox {
    private static final Pattern DANGER = Pattern.compile(
            "(?i)(Runtime|ProcessBuilder|Class\\.|forName|getClass|setAccessible|"
                    + "java\\.lang\\.reflect|new\\s+|import\\s+|exec\\(|System\\.)");
    private static final Pattern FUNCTION = Pattern.compile("([A-Za-z_][A-Za-z0-9_.]*)\\s*\\(");
    private static final Set<String> SAFE_FUNCTIONS = Set.of(
            "string.length", "string.contains", "math.max", "math.min", "math.abs",
            "math.round", "math.floor", "math.ceil", "date.now", "now", "sysdate");

    private final AviatorEvaluatorInstance evaluator = AviatorEvaluator.newInstance();
    private final Cache<String, Expression> cache = Caffeine.newBuilder()
            .maximumSize(5000)
            .expireAfterAccess(Duration.ofHours(1))
            .build();

    public ExpressionSandbox() {
        evaluator.setOption(Options.USE_USER_ENV_AS_TOP_ENV_DIRECTLY, false);
        evaluator.setOption(Options.MAX_LOOP_COUNT, 1000);
        evaluator.disableFeature(Feature.Module);
        evaluator.disableFeature(Feature.InternalVars);
        evaluator.disableFeature(Feature.NewInstance);
        evaluator.addFunction(new MathFunction("math.max", true));
        evaluator.addFunction(new MathFunction("math.min", false));
    }

    /** 只暴露两个确定性的数值函数，不开放任意 Java 方法调用。 */
    private static class MathFunction extends AbstractFunction {
        private final String name;
        private final boolean max;

        private MathFunction(String name, boolean max) {
            this.name = name;
            this.max = max;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public AviatorObject call(Map<String, Object> env, AviatorObject arg1, AviatorObject arg2) {
            double left = ((Number) arg1.getValue(env)).doubleValue();
            double right = ((Number) arg2.getValue(env)).doubleValue();
            return new AviatorDouble(max ? Math.max(left, right) : Math.min(left, right));
        }
    }

    public boolean evaluate(String source, Map<String, Object> facts) {
        Expression expression = cache.get(source, this::compile);
        Object result = expression.execute(facts);
        if (!(result instanceof Boolean matched)) {
            throw new RuleException("表达式必须返回布尔值: " + source);
        }
        return matched;
    }

    private Expression compile(String source) {
        if (source == null || source.isBlank() || source.length() > 2000) {
            throw new RuleException("表达式为空或长度超限");
        }
        if (DANGER.matcher(source).find()) {
            throw new RuleException("表达式包含危险调用");
        }
        Matcher matcher = FUNCTION.matcher(source);
        while (matcher.find()) {
            String function = matcher.group(1);
            if (!SAFE_FUNCTIONS.contains(function)) {
                throw new RuleException("函数不在白名单中: " + function);
            }
        }
        try {
            return evaluator.compile(source, true);
        } catch (Exception exception) {
            throw new RuleException("表达式编译失败: " + exception.getMessage(), exception);
        }
    }
}
