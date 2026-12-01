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

package tech.qiantong.qknow.graph.nebula;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.graph.api.GraphStoreContractTest;

/**
 * {@link GraphStoreContractTest} 的 Nebula 实现侧。
 *
 * <p>
 * 只有四个 {@code NEBULA_*} 环境变量齐备时才执行，否则整个类被跳过，
 * 保证 CI 不依赖外部数据库：
 * </p>
 * 
 * <pre>
 * NEBULA_HOSTS=127.0.0.1:9669
 * NEBULA_USER=root
 * NEBULA_PASSWORD=nebula
 * NEBULA_SPACE=qknow_test
 * </pre>
 *
 * <p>
 * 运行前需先用 {@code sql/nebula/01_space.ngql} ~ {@code 03_index.ngql} 建好
 * 该 Space 的表结构与索引，并等索引状态变为 {@code FINISHED}。
 * </p>
 *
 * @author qknow
 */
@EnabledIfEnvironmentVariable(named = "NEBULA_HOSTS", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NEBULA_USER", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NEBULA_PASSWORD", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NEBULA_SPACE", matches = ".+")
class NebulaGraphStoreContractTest extends GraphStoreContractTest {

    private static NebulaSessionFactory sessionFactory;

    private static NebulaGraphStore graphStore;

    @BeforeAll
    static void startUp() {
        NebulaProperties properties = new NebulaProperties();
        properties.setHosts(System.getenv(NebulaProperties.KEY_HOSTS));
        properties.setUser(System.getenv(NebulaProperties.KEY_USER));
        properties.setPassword(System.getenv(NebulaProperties.KEY_PASSWORD));
        properties.setSpace(System.getenv(NebulaProperties.KEY_SPACE));
        properties.validate();

        sessionFactory = new NebulaSessionFactory(properties);
        graphStore = new NebulaGraphStore(sessionFactory, properties);
    }

    @AfterAll
    static void shutDown() {
        if (sessionFactory != null) {
            sessionFactory.close();
        }
    }

    @Override
    protected GraphStore store() {
        return graphStore;
    }
}
