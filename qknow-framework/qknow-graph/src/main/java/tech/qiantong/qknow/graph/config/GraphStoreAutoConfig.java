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
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.neo4j.core.Neo4jClient;

import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.graph.nebula.NebulaGraphStore;
import tech.qiantong.qknow.graph.nebula.NebulaProperties;
import tech.qiantong.qknow.graph.nebula.NebulaSessionFactory;
import tech.qiantong.qknow.graph.neo4j.Neo4jGraphStore;
import tech.qiantong.qknow.neo4j.repository.DynamicRepository;

/**
 * 按 {@code graph.engine} 装配唯一的 {@link GraphStore} 实现（design D1）。
 *
 * <p>
 * 两套实现通过 {@code @ConditionalOnProperty} 互斥；未知取值在装配阶段直接抛出
 * {@link IllegalStateException}，错误信息包含实际取值与合法取值清单，不会静默回退。
 * </p>
 *
 * @author qknow
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ GraphProperties.class, NebulaProperties.class })
public class GraphStoreAutoConfig {

    /**
     * Neo4j 委托实现。{@code matchIfMissing=true} 保证未配置开关时沿用现有行为。
     */
    @Bean
    @ConditionalOnProperty(name = "graph.engine", havingValue = GraphProperties.ENGINE_NEO4J, matchIfMissing = true)
    public Neo4jGraphStore neo4jGraphStore(DynamicRepository dynamicRepository, Neo4jClient neo4jClient) {
        return new Neo4jGraphStore(dynamicRepository, neo4jClient);
    }

    /**
     * Nebula 连接池。仅在 {@code graph.engine=nebula} 时创建，Neo4j 模式不加载。
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "graph.engine", havingValue = GraphProperties.ENGINE_NEBULA)
    public NebulaSessionFactory nebulaSessionFactory(NebulaProperties nebulaProperties) {
        return new NebulaSessionFactory(nebulaProperties);
    }

    /**
     * Nebula 契约实现。
     */
    @Bean
    @ConditionalOnProperty(name = "graph.engine", havingValue = GraphProperties.ENGINE_NEBULA)
    public NebulaGraphStore nebulaGraphStore(NebulaSessionFactory sessionFactory, NebulaProperties nebulaProperties) {
        return new NebulaGraphStore(sessionFactory, nebulaProperties);
    }

    /**
     * 业务层唯一依赖的契约 Bean。
     */
    @Bean
    public GraphStore graphStore(GraphProperties graphProperties,
            ObjectProvider<Neo4jGraphStore> neo4jGraphStore,
            ObjectProvider<NebulaGraphStore> nebulaGraphStore) {
        String engine = graphProperties.getEngine() == null ? "" : graphProperties.getEngine().trim();
        if (GraphProperties.ENGINE_NEO4J.equalsIgnoreCase(engine)) {
            return requireStore(neo4jGraphStore, engine);
        }
        if (GraphProperties.ENGINE_NEBULA.equalsIgnoreCase(engine)) {
            return requireStore(nebulaGraphStore, engine);
        }
        throw new IllegalStateException("非法的 graph.engine 取值: [" + graphProperties.getEngine()
                + "]，合法取值: " + Arrays.stream(new String[] { GraphProperties.ENGINE_NEO4J,
                        GraphProperties.ENGINE_NEBULA }).collect(Collectors.joining(", ")));
    }

    private static GraphStore requireStore(ObjectProvider<? extends GraphStore> provider, String engine) {
        GraphStore store = provider.getIfAvailable();
        if (store == null) {
            throw new IllegalStateException("graph.engine=" + engine + " 但对应的图存储实现未装配");
        }
        return store;
    }
}
