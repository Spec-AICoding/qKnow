/*
 * Copyright © 2025-present Jiangsu Qiantong Technology Co., Ltd.
 *
 * This file is part of qKnow Intelligent Agent Building Platform (Open Source Edition).
 *
 * qKnow is licensed under Apache License 2.0 with additional qKnow terms.
 * You may use qKnow for commercial purposes, but you may not remove, hide,
 * modify, or replace the qKnow logo, copyright notices, license notices,
 * or attribution information without a separate commercial license.
 *
 * White-label use, OEM distribution, rebranding, or presenting qKnow as
 * another product requires separate commercial authorization from
 * Jiangsu Qiantong Technology Co., Ltd.
 *
 * Business License: https://community.qknow.ai/business/policy.html
 * See the LICENSE file in the project root for full license information.
 */

package tech.qiantong.qknow.graph.config;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

/**
 * 在 {@code graph.engine=nebula} 时排除 Neo4j 自动配置（design D10），并对非法取值快速失败。
 *
 * <p>
 * {@code spring.autoconfigure.exclude} 是静态配置，无法按属性取值条件化；
 * 静态排除又会破坏当前 Neo4j 模式（现有代码依赖自动配置提供的
 * {@code Neo4jMappingContext}）。因此在环境准备阶段按开关动态追加排除项。
 * </p>
 *
 * <p>
 * 非法取值在此阶段直接抛错，而不是留到 Bean 装配：装配阶段表现不稳定——
 * 若消费者先于 {@code GraphStore} 创建，报错会退化为「缺少 AppGraphService 类型的 Bean」，
 * 错误信息里看不到实际取值与合法取值清单，不符合 spec 的「未知取值导致启动失败」约定。
 * </p>
 *
 * <p>
 * 本处理器必须在配置数据（{@code application-graph-*.yml} 与 {@code .env}）加载完成之后执行，
 * 故取 {@link Ordered#LOWEST_PRECEDENCE}。
 * </p>
 *
 * @author qknow
 */
public class GraphEngineEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String ENGINE_KEY = "graph.engine";

    static final String EXCLUDE_KEY = "spring.autoconfigure.exclude";

    /**
     * nebula 模式下必须排除的 Neo4j 自动配置。
     */
    static final List<String> NEO4J_AUTOCONFIGURATIONS = List.of(
            "org.springframework.boot.autoconfigure.neo4j.Neo4jAutoConfiguration",
            "org.springframework.boot.autoconfigure.data.neo4j.Neo4jDataAutoConfiguration",
            "org.springframework.boot.autoconfigure.data.neo4j.Neo4jRepositoriesAutoConfiguration");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String raw = environment.getProperty(ENGINE_KEY);
        if (raw == null) {
            // 未配置该键：缺省 neo4j，由 GraphProperties 的默认值生效
            return;
        }
        String engine = raw.trim();
        if (GraphProperties.ENGINE_NEO4J.equalsIgnoreCase(engine)) {
            return;
        }
        if (!GraphProperties.ENGINE_NEBULA.equalsIgnoreCase(engine)) {
            // 含显式空值（键存在但值为空）：不静默回退到 Neo4j，与未知取值同处理
            throw new IllegalStateException("非法的 graph.engine 取值: [" + raw
                    + "]，合法取值: " + GraphProperties.ENGINE_NEO4J + ", " + GraphProperties.ENGINE_NEBULA);
        }

        Set<String> excludes = new LinkedHashSet<>();
        String existing = environment.getProperty(EXCLUDE_KEY);
        if (existing != null && !existing.isBlank()) {
            Arrays.stream(existing.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isEmpty())
                    .forEach(excludes::add);
        }
        int before = excludes.size();
        excludes.addAll(NEO4J_AUTOCONFIGURATIONS);
        if (excludes.size() == before) {
            return;
        }

        MutablePropertySources sources = environment.getPropertySources();
        sources.addFirst(new MapPropertySource("qknowGraphEngineExcludes",
                Map.of(EXCLUDE_KEY, String.join(",", excludes))));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
