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

package tech.qiantong.qknow.graph.neo4j;

import org.junit.jupiter.api.Disabled;

import tech.qiantong.qknow.graph.api.GraphStore;
import tech.qiantong.qknow.graph.api.GraphStoreContractTest;

/**
 * {@link GraphStoreContractTest} 的 Neo4j 实现侧。
 *
 * <p>
 * 默认禁用：{@link Neo4jGraphStore} 的两项依赖（{@code DynamicRepository} 与
 * {@code Neo4jClient}）都是 Spring Data 代理对象，无法在纯 JUnit 环境里手工构造，
 * 需要真实的 Spring 上下文与可写的 Neo4j 实例。
 * </p>
 *
 * <p>
 * 启用方式（在具备 Neo4j 实例的环境中）：
 * </p>
 * <ol>
 * <li>为本类加 {@code @SpringBootTest(classes = QKnowApplication.class)} 与
 * {@code @ActiveProfiles("dev")}；</li>
 * <li>用 {@code @Autowired GraphStore} 注入（{@code graph.engine} 缺省即为 Neo4j）；</li>
 * <li>删除类上的 {@code @Disabled}。</li>
 * </ol>
 * <p>
 * 之所以先留成骨架而不是直接拼装上下文：{@code qknow-graph} 是框架层模块，
 * 引入 {@code spring-boot-starter-test} 会把整个应用上下文拖进框架层的测试类路径，
 * 与「框架层不反向依赖业务模块」的分层约定冲突。
 * </p>
 *
 * @author qknow
 */
@Disabled("需要 Spring 上下文与可写的 Neo4j 实例，按类注释启用")
class Neo4jGraphStoreContractTest extends GraphStoreContractTest {

    @Override
    protected GraphStore store() {
        throw new UnsupportedOperationException("启用时改为注入 Spring 上下文中的 GraphStore");
    }
}
