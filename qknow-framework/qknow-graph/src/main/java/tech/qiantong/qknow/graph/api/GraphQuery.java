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

package tech.qiantong.qknow.graph.api;

import java.util.LinkedHashMap;
import java.util.Map;

import tech.qiantong.qknow.graph.nebula.NebulaSchema;

/**
 * 引擎无关的顶点查询条件。
 *
 * <p>
 * {@code label} 为业务标签（{@code ExtStruck} / {@code ExtUnStruck} /
 * {@code GraphEntity}），
 * 为空或等于 {@code DynamicEntity} 时表示只按父类型 {@code DynamicEntity} 查询，对应
 * Neo4j 的 {@code MATCH (n:DynamicEntity)} 与 Nebula 的
 * {@code MATCH (v:DynamicEntity)}。
 * </p>
 *
 * @author qknow
 */
public class GraphQuery {

    private String label;

    /**
     * 等值过滤条件，键为逻辑属性名（snake_case，不带任何前缀）。
     */
    private final Map<String, Object> equals = new LinkedHashMap<>();

    /**
     * name 模糊匹配（Neo4j CONTAINS / Nebula CONTAINS），仅在全扫描路径使用。
     */
    private String likeProperty;

    private Object likeValue;

    private int pageNum = 1;

    private int pageSize;

    public static GraphQuery create() {
        return new GraphQuery();
    }

    public static GraphQuery of(String label) {
        GraphQuery query = new GraphQuery();
        query.label = label;
        return query;
    }

    public GraphQuery eq(String property, Object value) {
        if (value != null) {
            this.equals.put(property, value);
        }
        return this;
    }

    public GraphQuery like(String property, Object value) {
        if (value != null) {
            this.likeProperty = property;
            this.likeValue = value;
        }
        return this;
    }

    public GraphQuery page(int pageNum, int pageSize) {
        this.pageNum = pageNum <= 0 ? 1 : pageNum;
        this.pageSize = pageSize;
        return this;
    }

    public String getLabel() {
        return label;
    }

    public Map<String, Object> getEquals() {
        return equals;
    }

    public String getLikeProperty() {
        return likeProperty;
    }

    public Object getLikeValue() {
        return likeValue;
    }

    public int getPageNum() {
        return pageNum;
    }

    public int getPageSize() {
        return pageSize;
    }

    /**
     * 是否只按父类型 DynamicEntity 查询。
     */
    public boolean isParentOnly() {
        return label == null || label.isBlank() || NebulaSchema.TAG_DYNAMIC_ENTITY.equals(label);
    }

    /**
     * 分页偏移量（第 1 页为 0）。
     */
    public int getOffset() {
        if (pageSize <= 0) {
            return 0;
        }
        return (pageNum - 1) * pageSize;
    }
}
