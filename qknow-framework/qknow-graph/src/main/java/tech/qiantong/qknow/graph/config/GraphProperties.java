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

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * 图存储开关配置。
 *
 * <p>
 * 引擎是「实现选择」，与环境无关，因此不复用 Spring Profile（design D1）。
 * </p>
 *
 * @author qknow
 */
@Data
@ConfigurationProperties(prefix = "graph")
public class GraphProperties {

    /** 合法取值：{@code neo4j}、{@code nebula}；缺省为 {@code neo4j}。 */
    public static final String ENGINE_NEO4J = "neo4j";

    /** 合法取值：{@code neo4j}、{@code nebula}；缺省为 {@code neo4j}。 */
    public static final String ENGINE_NEBULA = "nebula";

    /**
     * 图存储引擎，缺省 {@code neo4j}。未知取值会导致启动失败，不会静默回退。
     */
    private String engine = ENGINE_NEO4J;

    /**
     * 是否使用 Nebula 实现，忽略大小写与首尾空白。
     */
    public boolean isNebula() {
        return engine != null && ENGINE_NEBULA.equalsIgnoreCase(engine.trim());
    }
}
